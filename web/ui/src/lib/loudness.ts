/** By what a song's loudness is judged. Automatic goes by album when one plays in order. */
export const levellings = ["auto", "song", "album", "off"] as const;
export type Levelling = (typeof levellings)[number];

/**
 * The volume, from 0 to 1, that evens out a song's loudness. The same rule as Loudness.kt: songs are
 * only ever turned down, and an album keeps its own quiet and loud songs.
 */
export function normalizedVolume(trackGain: number | null, albumGain: number | null, partOfAlbum: boolean): number {
  const gain = partOfAlbum ? (albumGain ?? trackGain) : trackGain;
  return gain === null ? 1 : 10 ** (Math.min(gain, 0) / 20);
}

/** The same, as someone chose it. `partOfAlbum` says whether the song plays next to others of its album. */
export function volumeFor(trackGain: number | null, albumGain: number | null, partOfAlbum: boolean, levelling: Levelling): number {
  if (levelling === "off") return 1;
  return normalizedVolume(trackGain, albumGain, levelling === "auto" ? partOfAlbum : levelling === "album");
}
