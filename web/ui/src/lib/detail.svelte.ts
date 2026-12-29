/** An album, artist or playlist with what is on it. */
import type { LibraryItem, Listing } from "./api";
import { getItem, getPage } from "./library.svelte";
import { PagedList } from "./pagedList.svelte";
import { QUEUE_LIMIT } from "./playQueue";
import { explain } from "./text";

export type DetailKind = "album" | "artist" | "playlist";

const LISTS = { album: "album-songs", artist: "artist-albums", playlist: "playlist-songs" } as const;

export class DetailData {
  item = $state.raw<LibraryItem | null>(null);
  problem = $state("");
  /** Other albums of an album's artist. */
  others = $state.raw<readonly LibraryItem[]>([]);
  readonly listing: Listing;
  readonly list: PagedList;
  #id: string;

  constructor(kind: DetailKind, id: string) {
    this.#id = id;
    this.listing = { list: LISTS[kind], of: id };
    // Songs are queued as a whole, so most albums and playlists come in one go.
    this.list = new PagedList((start, limit) => getPage({ ...this.listing, start, limit }), kind === "artist" ? 60 : QUEUE_LIMIT);
    void this.load();
  }

  async load() {
    if (this.problem) this.problem = "";
    try {
      const item = await getItem(this.#id);
      this.item = item;
      if (item.kind === "album" && item.artistId) {
        const { items } = await getPage({ list: "artist-albums", of: item.artistId, limit: 40 });
        this.others = items.filter(({ id }) => id !== item.id).reverse();
      }
    } catch (failure) {
      this.problem = explain(failure);
    }
  }
}
