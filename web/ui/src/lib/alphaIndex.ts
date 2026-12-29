/** The jump targets beside a long list; "#" is everything before the letters. */
export const letters: readonly string[] = ["#", ..."ABCDEFGHIJKLMNOPQRSTUVWXYZ"];

/** The jump target that `title` is listed under; like Jellyfin, this looks past a leading article. */
export function letterOf(title: string): string {
  const first = title.replace(/^(the|an|a) /i, "").charAt(0).toUpperCase();
  return /^[A-Z]$/.test(first) ? first : "#";
}

/**
 * The position of the first of `count` names, sorted ignoring case, that starts at or after
 * `letter`. Fetches only about log2(count) names through `nameAt`.
 */
export async function firstIndexAtOrAfter(letter: string, count: number, nameAt: (index: number) => Promise<string>): Promise<number> {
  if (letter === "#") return 0;
  let low = 0, high = count;
  while (low < high) {
    const middle = Math.floor((low + high) / 2);
    if ((await nameAt(middle)).toLowerCase() < letter.toLowerCase()) low = middle + 1;
    else high = middle;
  }
  return low;
}
