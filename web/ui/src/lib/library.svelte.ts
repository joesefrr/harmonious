/** What can be done with music on any page: playing it, queueing it and marking it as a favorite. */
import { SvelteMap } from "svelte/reactivity";
import { getGenres, getItem as askItem, getPage as askPage, setFavorite, type Genre, type Kind, type LibraryItem, type List, type Listing, type Song } from "./api";
import { menu, say, type Choice } from "./notices.svelte";
import type { PagedList } from "./pagedList.svelte";
import { playback } from "./playback.svelte";
import { QUEUE_LIMIT } from "./playQueue";
import { router } from "./router.svelte";
import { explain, plural } from "./text";

export const getPage = (listing: Listing) => askPage(listing, playback.can);
export const getItem = (id: string) => askItem(id, playback.can);

/** Where an album, artist or playlist has its page. */
export const pageOf = (item: LibraryItem) => `/${item.kind}/${item.id}`;

const SONGS: Record<Exclude<Kind, "song">, List> = { album: "album-songs", artist: "artist-songs", playlist: "playlist-songs" };

const songsIn = (items: readonly LibraryItem[]) => items.flatMap(({ song }) => song ?? []);

/** The songs an item stands for: itself, or those on it. */
async function songsOf(item: LibraryItem): Promise<Song[]> {
  if (item.kind === "song") return songsIn([item]);
  return songsIn((await getPage({ list: SONGS[item.kind], of: item.id, limit: QUEUE_LIMIT })).items);
}

/** Counts what was asked for, so that a slow answer doesn't replace something chosen since. */
let asked = 0;

/**
 * Finds songs and hands them on. Call it from a tap or click, or the browser may stay silent. With
 * `latest`, they aren't used if other music was chosen meanwhile.
 */
async function withSongs(find: () => Promise<Song[]>, use: (songs: Song[]) => void, latest = true) {
  const turn = latest ? ++asked : 0;
  const late = () => latest && turn !== asked;
  playback.unlock();
  try {
    const songs = await find();
    if (late()) return;
    if (songs.length) use(songs);
    else say("There are no songs here");
  } catch (failure) {
    if (!late()) say(explain(failure));
  }
}

export function playSongs(items: readonly LibraryItem[], index: number) {
  const chosen = items[index]?.song, songs = songsIn(items);
  asked++;
  playback.play(songs, chosen ? songs.indexOf(chosen) : 0, false);
}

export const playItem = (item: LibraryItem) => withSongs(() => songsOf(item), songs => playback.play(songs, 0, false));
export const shuffleItem = (item: LibraryItem) =>
  withSongs(() => songsOf(item), songs => playback.play(songs, Math.floor(Math.random() * songs.length), true));

/** Plays a list of songs from `index` on. A very long one is queued from there, not from its start. */
export function playFrom(listing: Listing, list: PagedList, index: number) {
  const all = (list.total ?? Infinity) <= QUEUE_LIMIT ? list.whole() : null;
  if (all) return playSongs(all, index);
  const short = (list.total ?? Infinity) <= QUEUE_LIMIT, start = short ? 0 : index;
  void withSongs(
    async () => songsIn((await getPage({ ...listing, start, limit: QUEUE_LIMIT })).items),
    songs => playback.play(songs, index - start, false),
  );
}

export function queue(item: LibraryItem, next: boolean) {
  void withSongs(() => songsOf(item), songs => {
    if (next) playback.playNext(songs);
    else playback.add(songs);
    say(`${next ? "Playing next" : "Added to the queue"}: ${item.kind === "song" ? item.name : plural(songs.length, "song")}`);
  }, false);
}

class Favorites {
  /** What was changed here, which the lists loaded earlier don't know about. */
  #changed = new SvelteMap<string, boolean>();
  /** Goes up with every change, so that the list of favorites is asked for again. */
  version = 0;

  has(item: LibraryItem) { return this.#changed.get(item.id) ?? item.favorite; }

  async toggle(item: LibraryItem) {
    const favorite = !this.has(item);
    this.#changed.set(item.id, favorite);
    try {
      await setFavorite(item.id, favorite);
      this.version++;
      say(`${favorite ? "Added to favorites" : "Removed from favorites"}: ${item.name}`);
    } catch (failure) {
      this.#changed.set(item.id, !favorite);
      say(explain(failure));
    }
  }

  forget() { this.#changed.clear(); }
}

export const favorites = new Favorites();

class Genres {
  all = $state.raw<readonly Genre[]>([]);
  #loading: Promise<void> | null = null;

  /** Asks once. Pages do without them if that fails, until the next page asks. */
  load() {
    this.#loading ??= getGenres().then(
      found => { this.all = found; },
      () => { this.#loading = null; },
    );
  }

  name(id: string) { return this.all.find(genre => genre.id === id)?.name; }

  forget() {
    this.all = [];
    this.#loading = null;
  }
}

export const genres = new Genres();

/** What the menu of an item offers. */
function choicesFor(item: LibraryItem): Choice[] {
  const choices: Choice[] = [{ label: "Play", act: () => void playItem(item) }];
  if (item.kind !== "song") choices.push({ label: "Shuffle", act: () => void shuffleItem(item) });
  choices.push(
    { label: "Play next", act: () => queue(item, true) },
    { label: "Add to queue", act: () => queue(item, false) },
    { label: favorites.has(item) ? "Remove from favorites" : "Add to favorites", act: () => void favorites.toggle(item) },
  );
  const { artistId } = item, albumId = item.song?.albumId;
  if (albumId) choices.push({ label: "Go to album", act: () => router.go(`/album/${albumId}`) });
  if (artistId && item.kind !== "artist") choices.push({ label: "Go to artist", act: () => router.go(`/artist/${artistId}`) });
  return choices;
}

export const openMenu = (item: LibraryItem, at: HTMLElement | MouseEvent) => menu.open(choicesFor(item), at);

/** For right-clicks, which replace the browser's own menu. */
export function rightClick(item: LibraryItem | undefined, event: MouseEvent) {
  if (!item) return;
  event.preventDefault();
  openMenu(item, event);
}
