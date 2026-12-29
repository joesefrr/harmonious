/** The most songs that are queued in one go. */
export const QUEUE_LIMIT = 500;

/** How many songs one press of "Add similar" adds. */
export const SIMILAR_COUNT = 20;

const AT_ONCE = 6;

function distinctBy<T>(items: readonly T[], id: (item: T) => unknown): T[] {
  const seen = new Set<unknown>();
  return items.filter(item => !seen.has(id(item)) && seen.add(id(item)));
}

/** The first `limit` of `found` that aren't among the `queued` IDs, none of them twice. */
export function notQueued<T>(found: readonly T[], queued: ReadonlySet<unknown>, limit: number, id: (item: T) => unknown): T[] {
  return distinctBy(found, id).filter(item => !queued.has(id(item))).slice(0, limit);
}

/**
 * `first` and then a mix of `pool`, at most `limit` altogether. Nothing is queued twice. With no
 * `first`, the mix is all there is.
 */
export function shuffledFrom<T>(first: T | null, pool: readonly T[], limit: number, id: (item: T) => unknown, random = Math.random): T[] {
  const start = first === null ? [] : [first];
  const rest = distinctBy(pool, id).filter(item => first === null || id(item) !== id(first));
  for (let i = rest.length - 1; i > 0; i--) {
    const other = Math.floor(random() * (i + 1));
    [rest[i], rest[other]] = [rest[other]!, rest[i]!];
  }
  return [...start, ...rest].slice(0, limit);
}

/**
 * The songs of each of `entries` in turn, until there are `limit` or the entries run out. Several
 * entries are asked for at once, as an album is only a dozen songs or so.
 */
export async function songsOf<E, T>(entries: readonly E[], limit: number, songs: (entry: E) => Promise<T[]>): Promise<T[]> {
  const found: T[] = [];
  for (let at = 0; at < entries.length && found.length < limit; at += AT_ONCE) {
    const batch = await Promise.all(entries.slice(at, at + AT_ONCE).map(songs));
    found.push(...batch.flat());
  }
  return found.slice(0, limit);
}
