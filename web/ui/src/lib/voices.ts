/**
 * The two ways a song sounds:
 *
 * - Streamed: an <audio> element plays it as it arrives.
 * - Whole:    it is decoded into memory first, so that it can be joined to the next to the sample.
 */
import type { Song } from "./types";

export interface Voice {
  readonly song: Song;
  readonly converted: boolean;
  /** Whether it can start at once. */
  readonly ready: boolean;
  /** Whether it is being heard now. */
  readonly sounding: boolean;
  position(): number;
  /** Seconds until the last sample, or Infinity when that isn't known exactly. */
  left(): number;
  /** Starts, or carries on, as soon as it can. */
  play(): void;
  pause(): void;
  seek(seconds: number): void;
  setVolume(volume: number): void;
  dispose(): void;
}

export interface VoiceEvents {
  changed(voice: Voice): void;
  ended(voice: Voice): void;
  failed(voice: Voice): void;
  /** Something outside the page paused it, such as unplugged headphones. */
  pausedOutside(voice: Voice): void;
  /** The browser wants a tap or click first. */
  refused(voice: Voice): void;
}

/** `quality` is for converted songs, in kilobits a second; null is for the best there is. */
export const songUrl = (song: Song, converted: boolean, from = 0, quality: number | null = null) =>
  converted ? `/api/songs/${song.id}/converted?from=${from.toFixed(3)}${quality === null ? "" : `&kbps=${quality}`}` : `/api/songs/${song.id}/file`;

export class StreamedVoice implements Voice {
  /** Where the stream begins. A converted one can't be sought in, so it is asked for anew. */
  #from = 0;
  /** Where to go once the browser knows enough about the file. */
  #target: number | null = null;
  #wanted = false;

  constructor(readonly audio: HTMLAudioElement, readonly song: Song, readonly converted: boolean, private quality: number | null, private events: VoiceEvents) {
    // The element is used for one song after another, and events arrive late. So each one is
    // checked against how the element is now.
    audio.onended = () => { if (audio.ended) events.ended(this); };
    audio.onerror = () => { if (audio.error) events.failed(this); };
    audio.onpause = () => {
      if (!this.#wanted || !audio.paused || audio.ended || audio.error) return;
      this.#wanted = false;
      events.pausedOutside(this);
    };
    audio.onplaying = audio.onwaiting = () => events.changed(this);
    audio.onloadedmetadata = () => {
      if (this.#target !== null) audio.currentTime = this.#target;
      this.#target = null;
    };
  }

  get url() { return songUrl(this.song, this.converted, this.#from, this.quality); }
  get ready() { return this.audio.readyState >= HTMLMediaElement.HAVE_FUTURE_DATA; }
  get sounding() { return !this.audio.paused && !this.audio.ended && !this.audio.error && this.ready; }

  load(at = 0) {
    this.#from = this.converted ? at : 0;
    this.#target = this.converted || !at ? null : at;
    this.audio.src = this.url;
    this.audio.load();
    if (this.#wanted) this.play();
  }

  position() { return this.#target ?? this.#from + this.audio.currentTime; }

  left() {
    const { duration, currentTime } = this.audio;
    return !this.converted && Number.isFinite(duration) ? duration - currentTime : Infinity;
  }

  play() {
    this.#wanted = true;
    this.audio.play().catch((problem: unknown) => {
      if (!this.#wanted || !(problem instanceof DOMException) || problem.name !== "NotAllowedError") return;
      this.#wanted = false;
      this.events.refused(this);
    });
  }

  pause() {
    this.#wanted = false;
    this.audio.pause();
  }

  seek(seconds: number) {
    if (this.converted) this.load(seconds);
    else if (this.audio.readyState >= HTMLMediaElement.HAVE_METADATA) this.audio.currentTime = seconds;
    else this.#target = seconds;
  }

  setVolume(volume: number) { this.audio.volume = volume; }

  dispose() {
    this.#wanted = false;
    const { audio } = this;
    audio.onended = audio.onerror = audio.onpause = audio.onplaying = audio.onwaiting = audio.onloadedmetadata = null;
    audio.pause();
    // Ends the download too.
    audio.removeAttribute("src");
    audio.load();
  }
}

export class WholeVoice implements Voice {
  #level: GainNode;
  #buffer: AudioBuffer | null = null;
  #source: AudioBufferSourceNode | null = null;
  /** When the song's first sample is or would have been heard, on the context's clock. */
  #startsAt = 0;
  /** Where to start, while it hasn't. */
  #offset = 0;
  #wanted = false;
  #download = new AbortController();

  constructor(private context: AudioContext, output: AudioNode, readonly song: Song, readonly converted: boolean, private events: VoiceEvents) {
    this.#level = context.createGain();
    this.#level.connect(output);
    void this.#load();
  }

  get ready() { return this.#buffer !== null; }
  get sounding() { return this.#source !== null && this.context.state === "running" && this.#wanted; }
  get endsAt() { return this.#startsAt + (this.#buffer?.duration ?? 0); }
  get scheduled() { return this.#source !== null; }

  async #load() {
    const { signal } = this.#download;
    try {
      const url = songUrl(this.song, this.converted) + (this.converted ? "&lossless=true" : "");
      const answer = await fetch(url, { signal });
      if (!answer.ok) throw new Error(`The server answered with ${answer.status}.`);
      const buffer = await this.context.decodeAudioData(await answer.arrayBuffer());
      if (signal.aborted) return;
      this.#buffer = buffer;
    } catch {
      if (!signal.aborted) this.events.failed(this);
      return;
    }
    if (this.#wanted) this.play();
    this.events.changed(this);
  }

  position() {
    if (!this.#source) return this.#offset;
    return Math.min(Math.max(this.context.currentTime - this.#startsAt, 0), this.#buffer!.duration);
  }

  left() { return this.#source ? this.endsAt - this.context.currentTime : Infinity; }

  /** Plays from the start at exactly `when`, right after the song before it. */
  schedule(when: number) {
    this.unschedule();
    // If decoding took longer than the song before it, starts now rather than in the past.
    this.#begin(Math.max(when, this.context.currentTime), 0);
  }

  unschedule() {
    if (!this.#source) return;
    this.#source.onended = null;
    this.#source.stop();
    this.#source.disconnect();
    this.#source = null;
    this.#offset = 0;
  }

  #begin(when: number, offset: number) {
    const source = this.context.createBufferSource();
    source.buffer = this.#buffer;
    source.connect(this.#level);
    source.onended = () => this.events.ended(this);
    source.start(when, offset);
    this.#source = source;
    this.#startsAt = when - offset;
  }

  play() {
    this.#wanted = true;
    void this.context.resume();
    if (this.#buffer && !this.#source) this.#begin(this.context.currentTime + 0.02, Math.min(this.#offset, this.#buffer.duration));
  }

  /** Stops the clock itself, so the next song stays joined to this one. */
  pause() {
    this.#wanted = false;
    void this.context.suspend();
  }

  seek(seconds: number) {
    const begun = this.#source !== null;
    this.unschedule();
    this.#offset = seconds;
    if (begun) this.#begin(this.context.currentTime + 0.02, Math.min(seconds, this.#buffer!.duration));
  }

  setVolume(volume: number) { this.#level.gain.value = volume; }

  dispose() {
    this.#wanted = false;
    this.#download.abort();
    this.unschedule();
    this.#buffer = null;
    this.#level.disconnect();
  }
}
