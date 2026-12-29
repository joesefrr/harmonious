/** Fading one song into the next. */
import type { Song } from "./types";

/** For how many seconds `from` fades into `to` when `wanted` were chosen. */
export function fadeSeconds(from: Song, to: Song, wanted: number): number {
  // Songs of an album already follow each other the way they should.
  if (!wanted || (from.albumId !== null && from.albumId === to.albumId)) return 0;
  // A short song is still heard by itself for a while.
  const shorter = Math.min(...[from.seconds, to.seconds].filter(seconds => seconds > 0));
  return Math.min(wanted, shorter / 3);
}

/** How loud both songs are, `part` of the way from 0 to 1. Together they stay equally loud. */
export function fadeLevels(part: number): { leaving: number; coming: number } {
  const turn = (Math.min(Math.max(part, 0), 1) * Math.PI) / 2;
  return { leaving: Math.cos(turn), coming: Math.sin(turn) };
}
