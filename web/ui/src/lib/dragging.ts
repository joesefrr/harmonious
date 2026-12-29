/** Where rows of equal height go while one of them is dragged. */

/** The place of a row dragged `moved` pixels from its own: it changes with a neighbour halfway over it. */
export const dropPlace = (from: number, moved: number, pitch: number, count: number) =>
  Math.min(Math.max(from + Math.round(moved / pitch), 0), count - 1);

/** How many rows the row at `index` makes way by: -1, 0 or 1. */
export function shiftOf(index: number, from: number, to: number): number {
  if (index > from && index <= to) return -1;
  return index < from && index >= to ? 1 : 0;
}
