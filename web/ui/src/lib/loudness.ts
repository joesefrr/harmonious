/**
 * The volume, from 0 to 1, that evens out a song's loudness. The same rule as Loudness.kt: songs are
 * only ever turned down, and an album keeps its own quiet and loud songs.
 */
export function normalizedVolume(trackGain: number | null, albumGain: number | null, partOfAlbum: boolean): number {
  const gain = partOfAlbum ? (albumGain ?? trackGain) : trackGain;
  return gain === null ? 1 : 10 ** (Math.min(gain, 0) / 20);
}
