/** The player as the pages see it. There is one, and it goes on playing whatever page is shown. */
import { report } from "./api";
import { Engine } from "./engine";
import { playable } from "./formats";
import { normalizedVolume } from "./loudness";
import { connectMediaKeys, showSong, showState } from "./mediaKeys";
import { Queue, type Entry, type Repeat } from "./queue";
import { Reporter } from "./reporter";
import type { Song } from "./types";

/** Pressing "previous" later than this goes to the start of the song instead. */
const RESTART_SECONDS = 3;

const isIPhone = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);

/** Settings are kept in this browser, until W5 keeps them for each person. */
function remembered(name: string, otherwise: boolean): boolean {
  try {
    const value = localStorage.getItem(`harmonious.${name}`);
    return value === null ? otherwise : value === "on";
  } catch {
    return otherwise;
  }
}

function remember(name: string, on: boolean) {
  try {
    localStorage.setItem(`harmonious.${name}`, on ? "on" : "off");
  } catch {
    // Private windows may refuse; then it lasts as long as the page.
  }
}

class Playback {
  /** Exact gapless needs two songs at once, which iPhones don't allow when locked. */
  readonly canExact = !isIPhone && "AudioContext" in window;
  /** What this browser can play, for the server. */
  readonly can = playable(type => new Audio().canPlayType(type));

  entries = $state.raw<Entry[]>([]);
  current = $state.raw<Entry | null>(null);
  /** Whether it plays or would like to; `waiting` says that nothing is heard yet. */
  playing = $state(false);
  waiting = $state(false);
  position = $state(0);
  converted = $state(false);
  shuffled = $state(false);
  repeat = $state<Repeat>("off");
  trouble = $state<string | null>(null);
  levelling = $state(remembered("levelling", true));
  exact = $state(remembered("exact", false));

  #queue = new Queue();
  /** The queue played to its end, so there is nothing to resume. */
  #finished = false;
  #reporter = new Reporter(report);
  #engine = new Engine(
    {
      following: () => this.#queue.following(),
      partOfAlbum: entry => this.#queue.partOfAlbum(entry),
      volume: entry => this.#volume(entry),
      moved: entry => this.#moved(entry),
      changed: () => this.#look(),
      trouble: message => (this.trouble = message),
    },
    this.canExact,
  );

  constructor() {
    connectMediaKeys(this);
    if (this.exact) this.#engine.setExact(true);
    addEventListener("pagehide", () => this.#reporter.leave());
  }

  /** Call from a tap or click when the songs to play still have to be asked for. */
  unlock() { this.#engine.unlock(); }

  /** Plays `songs` instead of what is queued. `shuffle` turns it on or off; without, it stays. */
  play(songs: readonly Song[], startAt = 0, shuffle = this.shuffled) {
    if (!songs.length) return;
    this.#queue.set(songs, startAt, shuffle);
    this.#go(this.#queue.index);
  }

  playNext(songs: readonly Song[]) {
    if (!this.#queue.current) return this.play(songs);
    this.#queue.playNext(songs);
    this.#edited();
  }

  add(songs: readonly Song[]) {
    if (!this.#queue.current) return this.play(songs);
    this.#queue.add(songs);
    this.#edited();
  }

  playAt(index: number) {
    if (this.#queue.entries[index]) this.#go(index);
  }

  move(from: number, to: number) {
    this.#queue.move(from, to);
    this.#edited();
  }

  remove(index: number) {
    const before = this.#queue.current;
    this.#queue.remove(index);
    const now = this.#queue.current;
    if (now === before) return this.#edited();
    if (!now) return void this.stop();
    const { playing } = this;
    this.#go(this.#queue.index);
    if (!playing) this.pause();
  }

  resume() {
    if (!this.#queue.current) return;
    if (this.#finished) this.#go(0);
    else this.#engine.resume();
  }

  pause() { this.#engine.pause(); }
  toggle() { if (this.playing) this.pause(); else this.resume(); }

  next() {
    const to = this.#queue.step(1);
    if (to !== null) this.#go(to);
  }

  previous() {
    const to = this.#queue.step(-1);
    if (this.#finished) this.#go(this.#queue.index);
    else if (to === null || this.#engine.position() > RESTART_SECONDS) this.seek(0);
    else this.#go(to);
  }

  seek(seconds: number) {
    const end = this.current?.song.seconds ?? 0;
    if (!this.#finished) this.#engine.seek(Math.max(0, end ? Math.min(seconds, end) : seconds));
  }

  seekBy(seconds: number) { this.seek(this.#engine.position() + seconds); }

  /** Empties the queue. Wait for it before signing out, so that Jellyfin hears of it. */
  stop(): Promise<void> {
    const told = this.#reporter.stop();
    this.#queue.clear();
    this.#finished = false;
    this.#show();
    this.#engine.stop();
    return told;
  }

  toggleShuffle() {
    this.#queue.shuffle(!this.#queue.shuffled);
    this.#edited();
  }

  /** Off, then the whole queue, then the one song. */
  cycleRepeat() {
    this.#queue.repeat = ({ off: "all", all: "one", one: "off" } as const)[this.#queue.repeat];
    this.#edited();
  }

  setLevelling(on: boolean) {
    remember("levelling", (this.levelling = on));
    this.#engine.refresh();
  }

  setExact(on: boolean) {
    remember("exact", (this.exact = on));
    this.#engine.setExact(on);
  }

  #go(index: number) {
    void this.#reporter.stop();
    this.#finished = false;
    this.#queue.index = index;
    this.#show();
    this.#engine.play(this.#queue.current!);
  }

  /** The song played to its end, and the engine has gone on by itself. */
  #moved(entry: Entry | null) {
    void this.#reporter.stop(this.current?.song.seconds);
    if (entry) this.#queue.index = this.#queue.entries.indexOf(entry);
    else this.#finished = true;
    this.#show();
    this.#look();
  }

  #edited() {
    this.#show();
    this.#engine.refresh();
  }

  #volume(entry: Entry) {
    const { trackGain, albumGain } = entry.song;
    return this.levelling ? normalizedVolume(trackGain, albumGain, this.#queue.partOfAlbum(entry)) : 1;
  }

  /** Copies the queue to what the pages see. */
  #show() {
    const { entries, current, shuffled, repeat } = this.#queue;
    if (current?.song !== this.current?.song) showSong(current?.song ?? null);
    Object.assign(this, { entries, current, shuffled, repeat });
  }

  /** Looks at how far the song is. */
  #look() {
    const { current } = this, engine = this.#engine;
    this.playing = engine.playing;
    this.waiting = engine.playing && !engine.sounding;
    this.converted = engine.converted;
    this.position = this.#finished ? 0 : engine.position();
    if (current && !this.#finished) {
      const state = !engine.playing ? "paused" : engine.sounding ? "playing" : "waiting";
      this.#reporter.update(current.key, current.song.id, engine.converted, this.position, state);
    }
    const state = !current ? "none" : engine.playing ? "playing" : "paused";
    showState(state, engine.whole, this.position, current?.song.seconds ?? 0);
  }
}

export const playback = new Playback();
