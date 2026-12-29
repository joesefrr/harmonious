/** Music of every kind, as a search or the favorites find it. */
import type { LibraryItem, List, Listing } from "./api";
import { getPage } from "./library.svelte";
import { explain } from "./text";

export interface Group {
  title: string;
  items: readonly LibraryItem[];
}

const TITLES = { artists: "Artists", albums: "Albums", playlists: "Playlists", songs: "Songs" } as const;
type Whole = keyof typeof TITLES & List;

export class Found {
  /** Those with something in them; null until the first answer. What was found stays until then. */
  groups = $state.raw<readonly Group[] | null>(null);
  problem = $state("");
  /** What the groups are for. */
  term = $state("");
  #turn = 0;

  /** Asks for the first of each kind in `limits`, in that order. */
  async find(what: Omit<Listing, "list" | "limit">, limits: readonly (readonly [Whole, number])[]) {
    const turn = ++this.#turn;
    try {
      const found = await Promise.all(limits.map(async ([list, limit]) => ({
        title: TITLES[list],
        items: (await getPage({ ...what, list, limit })).items,
      })));
      if (turn !== this.#turn) return;
      this.groups = found.filter(group => group.items.length);
      this.term = what.search ?? "";
      this.problem = "";
    } catch (failure) {
      if (turn === this.#turn) this.problem = explain(failure);
    }
  }

  clear() {
    this.#turn++;
    this.groups = null;
    this.term = this.problem = "";
  }
}
