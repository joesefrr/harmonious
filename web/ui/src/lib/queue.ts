import { restoreOrder } from "./queueOrder";
import type { Song } from "./types";

export type Repeat = "off" | "all" | "one";

/** One place in the queue. The key stays with it as it moves, even if the same song is queued twice. */
export interface Entry {
  readonly key: number;
  readonly song: Song;
}

let lastKey = 0;
const entriesOf = (songs: readonly Song[]) => songs.map((song): Entry => ({ key: ++lastKey, song }));

function mixed<T>(items: readonly T[], random: () => number): T[] {
  const result = [...items];
  for (let i = result.length - 1; i > 0; i--) {
    const other = Math.floor(random() * (i + 1));
    [result[i], result[other]] = [result[other]!, result[i]!];
  }
  return result;
}

/**
 * The songs in the order they play. Shuffling rearranges the queue itself, so that what it shows is
 * always what plays next.
 */
export class Queue {
  entries: Entry[] = [];
  /** Which entry is playing, or -1. */
  index = -1;
  repeat: Repeat = "off";
  shuffled = false;
  #original: Entry[] = [];

  constructor(private random = Math.random) {}

  get current(): Entry | null {
    return this.entries[this.index] ?? null;
  }

  /** With shuffle on, the song at `startAt` comes first and the rest are mixed after it. */
  set(songs: readonly Song[], startAt = 0, shuffled = this.shuffled) {
    this.entries = entriesOf(songs);
    this.index = songs.length ? Math.min(Math.max(startAt, 0), songs.length - 1) : -1;
    this.shuffled = false;
    this.#original = [];
    this.shuffle(shuffled);
  }

  /** What plays when the current song ends by itself; null at the end. */
  following(): Entry | null {
    return this.repeat === "one" ? this.current : this.entries[this.step(1) ?? -1] ?? null;
  }

  /** The place before or after the current one, for the previous and next buttons. */
  step(by: 1 | -1): number | null {
    const to = this.index + by, count = this.entries.length;
    if (to >= 0 && to < count) return to;
    return this.repeat === "all" && count ? (to + count) % count : null;
  }

  shuffle(on: boolean) {
    if (on === this.shuffled) return;
    this.shuffled = on;
    const { current } = this;
    if (on) {
      this.#original = this.entries;
      const rest = mixed(this.entries.filter(entry => entry !== current), this.random);
      this.#arrange(current ? [current, ...rest] : rest, current);
    } else {
      this.#arrange(restoreOrder(this.entries, this.#original), current);
      this.#original = [];
    }
  }

  playNext(songs: readonly Song[]) {
    this.entries = this.entries.toSpliced(this.index + 1, 0, ...entriesOf(songs));
  }

  add(songs: readonly Song[]) {
    this.entries = [...this.entries, ...entriesOf(songs)];
  }

  move(from: number, to: number) {
    const entry = this.entries[from];
    if (!entry || !this.entries[to]) return;
    this.#arrange(this.entries.toSpliced(from, 1).toSpliced(to, 0, entry), this.current);
  }

  /** When the current song is removed, the one after it takes its place; null if there is none. */
  remove(at: number) {
    if (!this.entries[at]) return;
    this.entries = this.entries.toSpliced(at, 1);
    if (at < this.index) this.index--;
  }

  clear() {
    this.entries = [];
    this.#original = [];
    this.index = -1;
  }

  /** Whether an entry plays next to another song of its album, so that the album's own levels count. */
  partOfAlbum(entry: Entry): boolean {
    const at = this.entries.indexOf(entry), album = entry.song.albumId;
    return at >= 0 && album !== null && [at - 1, at + 1].some(n => this.entries[n]?.song.albumId === album);
  }

  #arrange(entries: Entry[], current: Entry | null) {
    this.entries = entries;
    this.index = current ? entries.indexOf(current) : -1;
  }
}
