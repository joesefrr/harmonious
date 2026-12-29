/** How numbers, music and pictures are written on screen. */
import type { LibraryItem } from "./types";

export const explain = (failure: unknown) => (failure instanceof Error ? failure.message : String(failure));

export const plural = (count: number, thing: string) => `${count.toLocaleString()} ${thing}${count === 1 ? "" : "s"}`;

/** Such as "3:05", or "1:02:03" for something long. */
export function clock(seconds: number): string {
  const whole = Math.max(0, Math.floor(seconds)), two = (n: number) => String(n).padStart(2, "0");
  const hours = Math.floor(whole / 3600), minutes = Math.floor(whole / 60) % 60;
  return hours ? `${hours}:${two(minutes)}:${two(whole % 60)}` : `${minutes}:${two(whole % 60)}`;
}

/** Such as "47 min" or "2 hr 5 min". */
export function duration(seconds: number): string {
  const minutes = Math.round(seconds / 60);
  return minutes > 90 ? `${Math.floor(minutes / 60)} hr ${minutes % 60} min` : `${minutes} min`;
}

/** The words below the name of an album, artist, playlist or song. */
export function detailOf({ kind, by, year, count, genre }: LibraryItem): string {
  if (kind === "album") return [by, year].filter(Boolean).join(" · ");
  if (kind === "playlist") return count === null ? "" : plural(count, "song");
  return kind === "artist" ? genre ?? "" : by;
}

/** Few sizes, so that the browser can use a picture again elsewhere. */
const WIDTHS = [96, 192, 320, 480, 640, 960, 1280];

/** The address of a cover that is shown `width` wide, sharp enough for this screen. */
export function coverUrl(cover: string, width: number, density = globalThis.devicePixelRatio || 1): string {
  // More than twice the detail can't be seen, and only costs memory.
  const wanted = width * Math.min(density, 2);
  return `${cover}&width=${WIDTHS.find(size => size >= wanted) ?? 1280}`;
}
