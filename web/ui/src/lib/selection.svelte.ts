/** Songs chosen in a list, to do something with all of them at once. */
import { SvelteMap } from "svelte/reactivity";
import type { LibraryItem } from "./api";
import { say } from "./notices.svelte";
import type { Rows } from "./pagedList.svelte";
import { QUEUE_LIMIT } from "./playQueue";
import { explain } from "./text";

export class Selection {
  /** By their place in the list, as a playlist may hold a song twice. */
  #chosen = new SvelteMap<number, LibraryItem>();
  /** All of them are from one list. */
  #list: Rows | null = null;
  #last = 0;

  get size() { return this.#chosen.size; }
  /** In the order of the list. */
  get items() { return [...this.#chosen].sort(([a], [b]) => a - b).map(([, item]) => item); }

  has(list: Rows, index: number) { return this.#chosen.has(index) && list === this.#list; }

  /** Adds or takes away the song at `index`. With `through`, adds all from the last one to it. */
  async choose(list: Rows, index: number, through = false) {
    if (list !== this.#list) this.clear();
    this.#list = list;
    if (!through || !this.size) {
      this.#last = index;
      if (this.#chosen.delete(index)) return;
      return this.#add(index, [list.at(index)]);
    }
    const from = Math.min(this.#last, index), to = Math.min(Math.max(this.#last, index), from + QUEUE_LIMIT);
    this.#last = index;
    try {
      const items = await list.range(from, to + 1);
      // Something else may have been opened meanwhile.
      if (list === this.#list) this.#add(from, items);
    } catch (failure) {
      say(explain(failure));
    }
  }

  clear() {
    this.#chosen.clear();
    this.#list = null;
  }

  #add(from: number, items: readonly (LibraryItem | undefined)[]) {
    for (const [n, item] of items.entries()) {
      if (!item?.song || this.#chosen.has(from + n)) continue;
      if (this.size >= QUEUE_LIMIT) return say(`No more than ${QUEUE_LIMIT} songs can be selected`);
      this.#chosen.set(from + n, item);
    }
  }
}

export const selection = new Selection();
