/** What the home page shows. */
import { SvelteMap } from "svelte/reactivity";
import { ApiError, type LibraryItem, type Listing } from "./api";
import { getPage } from "./library.svelte";
import type { HomeRowName, RowChoice } from "./preferences";
import { settings } from "./settings.svelte";
import { explain } from "./text";

interface HomeRow {
  title: string;
  shape: "tile" | "poster" | "card";
  listing: Listing;
}

const BUILT_IN: Record<HomeRowName, HomeRow> = {
  played: { title: "Most played", shape: "tile", listing: { list: "songs", sort: "played", limit: 18 } },
  rediscover: { title: "Rediscover", shape: "poster", listing: { list: "albums", sort: "random", limit: 20 } },
  released: { title: "New releases", shape: "card", listing: { list: "albums", sort: "newest", limit: 20 } },
  recent: { title: "Recently played", shape: "tile", listing: { list: "songs", sort: "recent", limit: 18 } },
  added: { title: "Recently added", shape: "card", listing: { list: "albums", sort: "added", limit: 20 } },
  loved: { title: "Favorite songs", shape: "tile", listing: { list: "songs", favorites: true, sort: "random", limit: 18 } },
  playlists: { title: "Playlists", shape: "card", listing: { list: "playlists", limit: 20 } },
};

/** What a chosen row shows: one of those above, the songs of a playlist, or albums of a genre. */
export function homeRow({ id, title = "" }: RowChoice): HomeRow {
  if (Object.hasOwn(BUILT_IN, id)) return BUILT_IN[id as HomeRowName];
  const [kind, of = ""] = id.split(":");
  return kind === "playlist"
    ? { title, shape: "tile", listing: { list: "playlist-songs", of, limit: 18 } }
    : { title, shape: "card", listing: { list: "albums", genre: of, sort: "random", limit: 20 } };
}

const PICKS = 5;

export class HomeData {
  /** The songs in the banner; null until they are known. */
  picks = $state.raw<readonly LibraryItem[] | null>(null);
  why = $state("");
  /** Which of them the banner shows. */
  pick = $state(0);
  /** By the ID of the row. */
  rows = new SvelteMap<string, readonly LibraryItem[]>();
  problem = $state("");
  /** What the picks were chosen from. */
  #banner = "";
  #asked = new Set<string>();

  /** Asks for whatever isn't here yet. */
  async load() {
    this.problem = "";
    const banner = settings.now.banner === this.#banner ? null : this.#loadPicks();
    const rows = settings.now.rows.filter(({ id, on }) => on && !this.#asked.has(id)).map(row => this.#loadRow(row));
    try {
      await Promise.all([banner, ...rows]);
    } catch (failure) {
      this.problem = explain(failure);
    }
  }

  async #loadRow(row: RowChoice) {
    const { id } = row;
    this.#asked.add(id);
    try {
      this.rows.set(id, (await getPage(homeRow(row).listing)).items);
    } catch (failure) {
      // A playlist or genre may be gone, which shouldn't take the rest of the page with it.
      if (id.includes(":") && failure instanceof ApiError && failure.status === 404) this.rows.set(id, []);
      else {
        this.#asked.delete(id);
        throw failure;
      }
    }
  }

  /** Random favorites or what is new, or any songs if there are none. */
  async #loadPicks() {
    const banner = this.#banner = settings.now.banner;
    if (banner === "off") {
      this.picks = [];
      return;
    }
    this.picks = null;
    try {
      const listing: Listing = { list: "songs", sort: "random", limit: PICKS };
      const chosen = (await getPage(banner === "added" ? { ...listing, sort: "added" } : { ...listing, favorites: true })).items;
      const picks = chosen.length ? chosen : (await getPage(listing)).items;
      if (banner !== this.#banner) return;
      this.why = !chosen.length ? "From your library" : banner === "added" ? "Recently added" : "From your favorites";
      this.pick = 0;
      this.picks = picks;
    } catch (failure) {
      if (banner === this.#banner) this.#banner = "";
      throw failure;
    }
  }
}
