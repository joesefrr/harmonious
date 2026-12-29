/** What can be done with music on any page: playing it, queueing it and marking it as a favorite. */
import { SvelteMap } from "svelte/reactivity";
import { getGenres, getItem as askItem, getPage as askPage, getSimilar, setFavorite, type Genre, type Kind, type LibraryItem, type List, type Listing, type Song } from "./api";
import { menu, say, type Choice } from "./notices.svelte";
import type { PagedList } from "./pagedList.svelte";
import { playback } from "./playback.svelte";
import { playlists } from "./playlists.svelte";
import { notQueued, QUEUE_LIMIT } from "./playQueue";
import { router } from "./router.svelte";
import { settings } from "./settings.svelte";
import { explain, plural } from "./text";

export const getPage = (listing: Listing) => askPage(listing, playback.can);
export const getItem = (id: string) => askItem(id, playback.can);

/** Where an album, artist or playlist has its page. */
export const pageOf = (item: LibraryItem) => `/${item.kind}/${item.id}`;

const SONGS: Record<Exclude<Kind, "song">, List> = { album: "album-songs", artist: "artist-songs", playlist: "playlist-songs" };

/** The items that songs came from, so that the player knows their artists and whether they are favorites. */
const known = new WeakMap<Song, LibraryItem>();
export const itemOf = (song: Song) => known.get(song);

const songsIn = (items: readonly LibraryItem[]) => items.flatMap(item => {
  if (item.song) known.set(item.song, item);
  return item.song ?? [];
});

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

function put(songs: readonly Song[], next: boolean) {
  if (next) playback.playNext(songs);
  else playback.add(songs);
  say(`${next ? "Playing next" : "Added to the queue"}: ${songs.length === 1 ? songs[0]!.title : plural(songs.length, "song")}`);
}

export const queue = (item: LibraryItem, next: boolean) => void withSongs(() => songsOf(item), songs => put(songs, next), false);
export const queueSongs = (items: readonly LibraryItem[], next: boolean) => put(songsIn(items), next);

/** Asks which playlist to add music to. */
export const savePlaylist = (item: LibraryItem) =>
  playlists.ask({ what: item.name, name: item.kind === "song" ? "" : item.name, find: () => songsOf(item) });
export const saveSongs = (items: readonly LibraryItem[]) =>
  playlists.ask({ what: items.length === 1 ? items[0]!.name : plural(items.length, "song"), name: "", find: () => songsIn(items) });
export function saveQueue() {
  const songs = playback.entries.map(({ song }) => song);
  playlists.ask({ what: "The queue", name: "", find: () => songs });
}

/** For which choice of music similar songs are being found. */
let findingFor = -1;

/** Adds songs like the current one to the end of the queue. */
export async function addSimilar() {
  const current = playback.current?.song;
  if (!current || findingFor === asked) return;
  const turn = findingFor = asked, wanted = settings.now.similar;
  say("Finding similar songs…", true);
  let outcome: string;
  try {
    // Enough that there are still new ones if every queued song comes back.
    const found = await getSimilar(current.id, playback.entries.length + wanted, playback.can);
    // They belong to the queue they were asked for, not to a new one.
    if (turn !== asked || !playback.current) outcome = "";
    else {
      const songs = notQueued(songsIn(found), new Set(playback.entries.map(({ song }) => song.id)), wanted, song => song.id);
      if (songs.length) playback.add(songs);
      outcome = songs.length ? `Added ${plural(songs.length, "similar song")}` : "No more similar songs to add";
    }
  } catch (failure) {
    outcome = explain(failure);
  }
  if (findingFor === turn) {
    findingFor = -1;
    say(outcome);
  }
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
  choices.push({ label: "Play next", act: () => queue(item, true) }, { label: "Add to queue", act: () => queue(item, false) });
  return [...choices, ...aboutItem(item)];
}

/** What a menu offers wherever the item is, also in the queue. */
export function aboutItem(item: LibraryItem): Choice[] {
  const choices: Choice[] = [{ label: favorites.has(item) ? "Remove from favorites" : "Add to favorites", act: () => void favorites.toggle(item) }];
  choices.push({ label: "Add to playlist…", act: () => savePlaylist(item) });
  const { artistId } = item, albumId = item.song?.albumId;
  if (albumId) choices.push({ label: "Go to album", act: () => router.go(`/album/${albumId}`) });
  if (artistId && item.kind !== "artist") choices.push({ label: "Go to artist", act: () => router.go(`/artist/${artistId}`) });
  return choices;
}

export const openMenu = (item: LibraryItem, at: HTMLElement | MouseEvent, more: readonly Choice[] = []) => menu.open([...choicesFor(item), ...more], at);

/** For right-clicks, which replace the browser's own menu. */
export function rightClick(item: LibraryItem | undefined, event: MouseEvent, more: readonly Choice[] = []) {
  if (!item) return;
  event.preventDefault();
  openMenu(item, event, more);
}
