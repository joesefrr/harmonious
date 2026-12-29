/**
 * The three ways of playing an album that W0 compares:
 *
 * - simple:   one <audio> element, given the next song when one ends. Nothing touches the sound, so
 *             there is no visualizer, levelling or gapless, but phones trust it most.
 * - handover: two <audio> elements that take turns, the next one already loaded.
 * - exact:    songs are fully decoded and joined to the sample. Uses much more memory.
 */
import type { Track } from "./api";
import { GapMeter } from "./gapMeter";
import { normalizedVolume } from "./loudness";

export type Method = "simple" | "handover" | "exact";

export interface Options {
  method: Method;
  levelling: boolean;
  analyse: boolean;
  /** Handover only: how long before the end to start the next song, in milliseconds. */
  lead: number;
}

export interface Status {
  /** Which song is playing, or -1. */
  song: number;
  paused: boolean;
}

/** Decoding a song this long would take over 200 MB. */
const LONGEST_EXACT = 600;

export abstract class Player {
  /** For the visualizer; null when the method can't offer one or it is off. */
  analyser: AnalyserNode | null = null;
  protected song = -1;
  protected paused = false;
  protected stopped = false;

  constructor(
    protected tracks: Track[],
    protected options: Options,
    protected log: (text: string) => void,
    protected changed: (status: Status) => void,
  ) {}

  /** Call from a tap or click, or browsers refuse to play. */
  abstract start(): void;
  abstract position(): number;
  abstract seek(seconds: number): void;
  abstract next(): void;
  protected abstract hold(pause: boolean): void;

  pause(pause: boolean) {
    this.paused = pause;
    this.hold(pause);
    this.tell();
  }

  /** So that the change to the next song can be tried without waiting. */
  nearEnd() {
    const track = this.tracks[this.song];
    if (track) this.seek(Math.max(0, track.seconds - 6));
  }

  stop() {
    this.stopped = true;
    this.song = -1;
    this.tell();
  }

  protected volume(track: Track) {
    // The test always plays a whole album in order.
    return this.options.levelling ? normalizedVolume(track.trackGain, track.albumGain, true) : 1;
  }

  protected tell() {
    this.changed({ song: this.song, paused: this.paused });
  }

  protected finished() {
    this.log("The album finished.");
    this.stop();
  }
}

class SimplePlayer extends Player {
  #audio = new Audio();

  start() {
    this.#audio.onended = () => this.#play(this.song + 1);
    this.#audio.onerror = () => {
      if (!this.stopped) this.log(`Couldn't play song ${this.song + 1}: ${this.#audio.error?.message || "unknown error"}`);
    };
    this.#play(0);
  }

  #play(song: number) {
    const track = this.tracks[song];
    if (!track) return this.finished();
    this.song = song;
    this.#audio.src = track.url;
    // iPhones ignore this, so levelling does nothing there with this method.
    this.#audio.volume = this.volume(track);
    this.#audio.play().catch(e => { if (!this.stopped) this.log(`Song ${song + 1} was not allowed to start: ${e.message}`); });
    this.tell();
  }

  position() { return this.#audio.currentTime; }
  seek(seconds: number) { this.#audio.currentTime = seconds; }
  next() { this.#play(this.song + 1); }
  protected hold(pause: boolean) { if (pause) this.#audio.pause(); else void this.#audio.play(); }

  override stop() {
    super.stop();
    this.#audio.pause();
    this.#audio.removeAttribute("src");
    this.#audio.load();
  }
}

/** What handover and exact share: the sound goes through Web Audio, where it can be measured. */
abstract class ProcessedPlayer extends Player {
  protected context = new AudioContext();
  protected out = this.context.createGain();
  #meter = new GapMeter();
  // Old-fashioned, but the newer AudioWorklet needs HTTPS. Used here for measuring only.
  #tap = this.context.createScriptProcessor(4096, 1, 1);

  constructor(...rest: ConstructorParameters<typeof Player>) {
    super(...rest);
    this.out.connect(this.context.destination);
    this.out.connect(this.#tap);
    this.#tap.connect(this.context.destination);
    this.#tap.onaudioprocess = e => this.#meter.feed(e.inputBuffer.getChannelData(0));
    if (this.options.analyse) {
      this.analyser = this.context.createAnalyser();
      this.analyser.fftSize = 2048;
      this.out.connect(this.analyser);
    }
    this.context.onstatechange = () => {
      if (!this.stopped) this.log(`The browser's sound engine is now ${this.context.state}.`);
    };
  }

  /** Logs the silence around a change of song, once enough of the new one has played. */
  protected reportGap(song: number) {
    setTimeout(() => {
      if (this.stopped) return;
      // Looks back a little past the change itself, but not as far as a jump within the song.
      const rate = this.context.sampleRate, gap = (1000 * this.#meter.longest(2.5 * rate)) / rate;
      this.log(`Silence before song ${song + 1}: ${gap.toFixed(1)} ms`);
    }, 1500);
  }

  protected hold(pause: boolean) {
    if (pause) void this.context.suspend(); else void this.context.resume();
  }

  override stop() {
    super.stop();
    this.#tap.onaudioprocess = null;
    void this.context.close();
  }
}

interface Deck {
  audio: HTMLAudioElement;
  level: GainNode;
  /** The song it holds, or -1. */
  song: number;
}

class HandoverPlayer extends ProcessedPlayer {
  #decks = [0, 1].map((): Deck => {
    const audio = new Audio();
    audio.preload = "auto";
    const level = this.context.createGain();
    this.context.createMediaElementSource(audio).connect(level).connect(this.out);
    return { audio, level, song: -1 };
  });
  #current = 0;
  #timer = 0;

  start() {
    void this.context.resume();
    for (const deck of this.#decks) {
      deck.audio.onerror = () => {
        if (!this.stopped && deck.song >= 0) this.log(`Couldn't play song ${deck.song + 1}: ${deck.audio.error?.message || "unknown error"}`);
      };
      deck.audio.ontimeupdate = () => this.#watch(deck);
      deck.audio.onended = () => {
        if (this.stopped) return;
        // The timer did its work, unless the browser held it back.
        if (deck === this.#decks[this.#current]) this.#change();
        this.#load(deck, this.song + 1);
      };
    }
    // Both are loaded within the tap, which is what lets a phone start the second one later.
    this.#load(this.#decks[0]!, 0);
    this.#load(this.#decks[1]!, 1);
    this.#play(this.#decks[0]!);
  }

  #load(deck: Deck, song: number) {
    const track = this.tracks[song];
    deck.song = track ? song : -1;
    if (!track) return;
    deck.audio.src = track.url;
    deck.audio.load();
    deck.level.gain.value = this.volume(track);
  }

  #play(deck: Deck) {
    this.song = deck.song;
    deck.audio.play().catch(e => { if (!this.stopped) this.log(`Song ${deck.song + 1} was not allowed to start: ${e.message}`); });
    this.tell();
  }

  /** Near the end, waits for the exact moment to start the other deck. */
  #watch(deck: Deck) {
    const left = deck.audio.duration - deck.audio.currentTime;
    if (deck !== this.#decks[this.#current] || this.#timer || !(left < 0.8) || deck.audio.paused) return;
    this.#timer = window.setTimeout(() => {
      this.#timer = 0;
      if (!this.paused && deck === this.#decks[this.#current]) this.#change();
    }, Math.max(0, left * 1000 - this.options.lead));
  }

  #change() {
    clearTimeout(this.#timer);
    this.#timer = 0;
    const other = this.#decks[1 - this.#current]!;
    if (other.song < 0) {
      // Let the last song play right to its end.
      if (this.#decks[this.#current]!.audio.ended) this.finished();
      return;
    }
    this.#current = 1 - this.#current;
    this.#play(other);
    this.reportGap(other.song);
  }

  position() { return this.#decks[this.#current]!.audio.currentTime; }
  seek(seconds: number) {
    clearTimeout(this.#timer);
    this.#timer = 0;
    this.#decks[this.#current]!.audio.currentTime = seconds;
  }

  next() {
    const old = this.#decks[this.#current]!, other = this.#decks[1 - this.#current]!;
    if (other.song < 0) return this.finished();
    old.audio.pause();
    clearTimeout(this.#timer);
    this.#timer = 0;
    this.#current = 1 - this.#current;
    this.#play(other);
    this.#load(old, other.song + 1);
  }

  protected override hold(pause: boolean) {
    const { audio } = this.#decks[this.#current]!;
    if (pause) audio.pause();
    else {
      void this.context.resume();
      void audio.play();
    }
  }

  override stop() {
    clearTimeout(this.#timer);
    super.stop();
    for (const { audio } of this.#decks) {
      audio.pause();
      audio.removeAttribute("src");
      audio.load();
    }
  }
}

class ExactPlayer extends ProcessedPlayer {
  /** The songs held in memory: the one playing and the one after it. */
  #held: { song: number; buffer: AudioBuffer; source: AudioBufferSourceNode; startsAt: number }[] = [];

  start() {
    void this.context.resume();
    void this.#begin(0);
  }

  async #begin(song: number) {
    this.#drop();
    this.song = song;
    this.tell();
    const buffer = await this.#decode(song);
    if (!buffer || this.stopped || this.song !== song) return;
    this.#schedule(song, buffer, this.context.currentTime + 0.05);
    void this.#prepare(song + 1);
  }

  async #decode(song: number): Promise<AudioBuffer | null> {
    const track = this.tracks[song];
    if (!track) return null;
    if (track.seconds > LONGEST_EXACT) {
      this.log(`Song ${song + 1} is over 10 minutes, too long to decode whole. Use handover for it.`);
      return null;
    }
    try {
      const answer = await fetch(track.url);
      if (!answer.ok) throw new Error(`the server answered with ${answer.status}`);
      const buffer = await this.context.decodeAudioData(await answer.arrayBuffer());
      const size = (buffer.length * buffer.numberOfChannels * 4) / 1_000_000;
      if (!this.stopped) this.log(`Song ${song + 1} decoded: ${size.toFixed(0)} MB`);
      return buffer;
    } catch (e) {
      if (!this.stopped) this.log(`Couldn't decode song ${song + 1}: ${(e as Error).message}`);
      return null;
    }
  }

  async #prepare(song: number) {
    const buffer = await this.#decode(song);
    const last = this.#held.at(-1);
    if (!buffer || this.stopped || last?.song !== song - 1) return;
    // If decoding took longer than the song before it, start now rather than in the past.
    this.#schedule(song, buffer, Math.max(last.startsAt + last.buffer.duration, this.context.currentTime));
  }

  /** `from` is where in the song to start; `startsAt` stays when its first sample would have played. */
  #schedule(song: number, buffer: AudioBuffer, when: number, from = 0) {
    const source = this.context.createBufferSource(), level = this.context.createGain();
    source.buffer = buffer;
    level.gain.value = this.volume(this.tracks[song]!);
    source.connect(level).connect(this.out);
    source.start(when, from);
    const entry = { song, buffer, source, startsAt: when - from };
    this.#held.push(entry);
    source.onended = () => {
      if (this.stopped || this.#held[0] !== entry) return;
      this.#held.shift();
      const next = this.#held[0];
      if (next) {
        this.song = next.song;
        this.tell();
        this.reportGap(next.song);
        void this.#prepare(next.song + 1);
      } else if (song + 1 < this.tracks.length) void this.#begin(song + 1);
      else this.finished();
    };
  }

  #drop() {
    for (const { source } of this.#held) {
      source.onended = null;
      source.stop();
    }
    this.#held = [];
  }

  position() {
    const now = this.#held[0];
    return now ? Math.max(0, this.context.currentTime - now.startsAt) : 0;
  }

  seek(seconds: number) {
    const held = this.#held;
    if (!held[0]) return;
    this.#drop();
    let when = this.context.currentTime + 0.02;
    held.forEach(({ song, buffer }, n) => {
      const from = n ? 0 : Math.min(seconds, buffer.duration);
      this.#schedule(song, buffer, when, from);
      when += buffer.duration - from;
    });
  }

  next() {
    if (this.song + 1 >= this.tracks.length) return this.finished();
    const ready = this.#held[1];
    if (!ready) return void this.#begin(this.song + 1);
    this.#drop();
    this.song = ready.song;
    this.tell();
    this.#schedule(ready.song, ready.buffer, this.context.currentTime + 0.02);
    void this.#prepare(ready.song + 1);
  }

  override stop() {
    super.stop();
    this.#drop();
  }
}

export function createPlayer(...rest: ConstructorParameters<typeof Player>): Player {
  const kinds = { simple: SimplePlayer, handover: HandoverPlayer, exact: ExactPlayer };
  return new kinds[rest[1].method](...rest);
}
