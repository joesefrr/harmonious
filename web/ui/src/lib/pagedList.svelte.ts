import { SvelteMap } from "svelte/reactivity";
import type { LibraryItem, Page } from "./api";
import { explain } from "./text";

/** What a long list on screen needs to know. */
export interface Rows {
  /** Null until it is known. */
  readonly total: number | null;
  /** Undefined while it is on its way. */
  at(index: number): LibraryItem | undefined;
  /** Says which items are on screen, up to but not including `to`. */
  need(from: number, to: number): void;
}

/** A list that is all there. */
export const rowsOf = (items: readonly LibraryItem[]): Rows => ({ total: items.length, at: index => items[index], need() {} });

/**
 * A list of any length that loads only the pages being looked at. Its size is known after the first
 * page, so the screen can jump straight to any position.
 */
export class PagedList implements Rows {
  total = $state<number | null>(null);
  problem = $state("");
  #pages = new SvelteMap<number, readonly LibraryItem[]>();
  #loading = new Set<number>();
  #wanted: [number, number] = [0, 1];

  #fetch: (start: number, limit: number) => Promise<Page>;
  #size: number;

  constructor(fetch: (start: number, limit: number) => Promise<Page>, size = 60) {
    this.#fetch = fetch;
    this.#size = size;
    this.need(0, 1);
  }

  at(index: number) {
    return this.#pages.get(Math.floor(index / this.#size))?.[index % this.#size];
  }

  /** Everything, or null if some of it isn't here. */
  whole(): LibraryItem[] | null {
    if (this.total === null) return null;
    const items: LibraryItem[] = [];
    for (let index = 0; index < this.total; index++) {
      const item = this.at(index);
      if (!item) return null;
      items.push(item);
    }
    return items;
  }

  need(from: number, to: number) {
    this.#wanted = [from, to];
    for (let page = Math.floor(from / this.#size); page * this.#size < to; page++) void this.#load(page);
  }

  retry() {
    const [from, to] = this.#wanted;
    this.problem = "";
    if (this.total === null) this.need(0, 1);
    this.need(from, to);
  }

  async #load(page: number) {
    if (this.#pages.has(page) || this.#loading.has(page)) return;
    this.#loading.add(page);
    try {
      const { items, total } = await this.#fetch(page * this.#size, this.#size);
      this.#pages.set(page, items);
      this.total = total;
      this.problem = "";
    } catch (failure) {
      this.problem = explain(failure);
    } finally {
      this.#loading.delete(page);
    }
  }
}
