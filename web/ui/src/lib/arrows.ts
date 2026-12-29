/** Moving between the items on a page with the arrow keys. */
import type { Attachment } from "svelte/attachments";

export interface Box { left: number; top: number; width: number; height: number }

const DIRECTIONS: Record<string, readonly [number, number]> = {
  ArrowUp: [0, -1], ArrowDown: [0, 1], ArrowLeft: [-1, 0], ArrowRight: [1, 0],
};

/** Which of `boxes` is next to `from` in the direction of an arrow key, or -1. */
export function neighbour(from: Box, boxes: readonly Box[], key: string): number {
  const [x, y] = DIRECTIONS[key]!;
  let best = -1, least = Infinity;
  boxes.forEach((box, index) => {
    const across = box.left + box.width / 2 - from.left - from.width / 2;
    const down = box.top + box.height / 2 - from.top - from.height / 2;
    const ahead = across * x + down * y, aside = Math.abs(across * y) + Math.abs(down * x);
    // Must be further on by about half its size, so that something beside it doesn't count.
    if (ahead < (x ? box.width : box.height) / 2) return;
    // Left and right stay in the row. Up and down may go to a row whose items lie differently.
    if (x && aside > box.height / 2) return;
    const distance = ahead + aside * 2;
    if (distance < least) [best, least] = [index, distance];
  });
  return best;
}

/** For the page. Items are found by their `data-key`. */
export const arrows: Attachment<HTMLElement> = page => {
  function move(event: KeyboardEvent) {
    if (!(event.key in DIRECTIONS) || event.ctrlKey || event.metaKey || event.altKey || event.shiftKey) return;
    const from = document.activeElement;
    if (!(from instanceof HTMLElement) || from.dataset.key === undefined) return;
    const others = [...page.querySelectorAll<HTMLElement>("[data-key]")].filter(item => item !== from);
    const next = others[neighbour(from.getBoundingClientRect(), others.map(item => item.getBoundingClientRect()), event.key)];
    if (!next) return;
    event.preventDefault();
    next.focus();
  }
  page.addEventListener("keydown", move);
  return () => page.removeEventListener("keydown", move);
};
