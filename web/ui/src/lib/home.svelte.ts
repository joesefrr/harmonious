/** What the home page shows. */
import { SvelteMap } from "svelte/reactivity";
import type { LibraryItem, Listing } from "./api";
import { getPage } from "./library.svelte";
import { look, type HomeRowName } from "./look.svelte";
import { explain } from "./text";

interface HomeRow {
  title: string;
  shape: "tile" | "poster" | "card";
  listing: Listing;
}

export const homeRows: Record<HomeRowName, HomeRow> = {
  played: { title: "Most played", shape: "tile", listing: { list: "songs", sort: "played", limit: 18 } },
  rediscover: { title: "Rediscover", shape: "poster", listing: { list: "albums", sort: "random", limit: 20 } },
  released: { title: "New releases", shape: "card", listing: { list: "albums", sort: "newest", limit: 20 } },
};

const PICKS = 5;

export class HomeData {
  /** The songs in the banner; null until they are known. */
  picks = $state.raw<readonly LibraryItem[] | null>(null);
  favorites = $state(true);
  /** Which of them the banner shows. */
  pick = $state(0);
  rows = new SvelteMap<HomeRowName, readonly LibraryItem[]>();
  problem = $state("");

  constructor() {
    void this.load();
  }

  /** Asks for whatever isn't here yet. */
  async load() {
    this.problem = "";
    const banner = this.picks ? null : this.#loadPicks();
    const rows = look.rows.filter(name => !this.rows.has(name)).map(async name => {
      this.rows.set(name, (await getPage(homeRows[name].listing)).items);
    });
    try {
      await Promise.all([banner, ...rows]);
    } catch (failure) {
      this.problem = explain(failure);
    }
  }

  /** Random favorites, or any songs if nothing is a favorite yet. */
  async #loadPicks() {
    const listing: Listing = { list: "songs", sort: "random", limit: PICKS };
    const favorites = (await getPage({ ...listing, favorites: true })).items;
    this.favorites = favorites.length > 0;
    this.picks = favorites.length ? favorites : (await getPage(listing)).items;
  }
}
