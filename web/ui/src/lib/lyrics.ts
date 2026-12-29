/** One line of a song's words. `startMs` is null where the lyrics aren't timed. */
export interface LyricLine {
  text: string;
  startMs: number | null;
}

/** True when every line says when it is sung, so the words can follow the song. */
export const isSynced = (lines: readonly LyricLine[]) => lines.length > 0 && lines.every(line => line.startMs !== null);

/** The line being sung at `positionMs`; -1 before the first, or when the lyrics aren't timed. */
export const lineAt = (lines: readonly LyricLine[], positionMs: number) =>
  isSynced(lines) ? lines.findLastIndex(line => line.startMs! <= positionMs) : -1;
