/**
 * `current` put back in the order of `original`, for turning shuffle off. Items removed meanwhile
 * stay removed; ones added meanwhile stay behind the item they currently follow.
 */
export function restoreOrder<T>(current: readonly T[], original: readonly T[]): T[] {
  const places = new Map<T, number[]>();
  original.forEach((item, index) => {
    const known = places.get(item);
    if (known) known.push(index);
    else places.set(item, [index]);
  });
  let previous = -1;
  return current
    .map(item => {
      previous = places.get(item)?.shift() ?? previous;
      return { item, place: previous };
    })
    // Sorting keeps equals in order, so added items keep following their neighbour.
    .sort((a, b) => a.place - b.place)
    .map(({ item }) => item);
}
