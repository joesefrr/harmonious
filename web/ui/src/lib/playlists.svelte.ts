/** Making playlists and adding songs to them. SavePlaylist.svelte asks which one. */
import { SvelteMap } from "svelte/reactivity";
import { addToPlaylist, createPlaylist, type LibraryItem, type Song } from "./api";
import { plural } from "./text";

/** Songs on their way to a playlist. */
export interface Bundle {
  /** What they are, such as the name of an album. Empty when a playlist is made without songs. */
  what: string;
  /** What a new playlist could be called. */
  name: string;
  find: () => readonly Song[] | Promise<readonly Song[]>;
}

class Playlists {
  /** What is being saved, while the question is open. */
  bundle = $state.raw<Bundle | null>(null);
  /** Goes up when there is another playlist, so that the list of them is asked for again. */
  made = $state(0);
  #versions = new SvelteMap<string, number>();

  /** Changes when songs were added to the playlist `id`. */
  versionOf(id: string) { return this.#versions.get(id) ?? 0; }

  /** Opens the question. */
  ask(bundle: Bundle) { this.bundle = bundle; }
  close() { this.bundle = null; }

  /** Both throw if it didn't work, and otherwise return what to say. */
  async create({ find }: Bundle, name: string): Promise<string> {
    const songs = await find();
    await createPlaylist(name, songs.map(({ id }) => id));
    this.made++;
    return songs.length ? `Made “${name}” with ${plural(songs.length, "song")}` : `Made the playlist “${name}”`;
  }

  async add({ find }: Bundle, { id, name }: LibraryItem): Promise<string> {
    const songs = await find();
    if (!songs.length) throw new Error("There are no songs here.");
    await addToPlaylist(id, songs.map(song => song.id));
    this.made++;
    this.#versions.set(id, this.versionOf(id) + 1);
    return `Added ${songs.length === 1 ? songs[0]!.title : plural(songs.length, "song")} to “${name}”`;
  }
}

export const playlists = new Playlists();
