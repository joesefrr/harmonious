/** Everything the page asks of our server. The types come from the Rust code: see types.ts. */
import type { Account, Albums, Favorite, FindServer, Genre, LibraryItem, List, LyricLine, MadePlaylist, MoreSongs, NewPlaylist, Page, PasswordSignIn, QuickConnectCode, Report, ServerInfo, Sort, Status, Track } from "./types";

export type { Account, Album, Albums, Genre, Kind, LibraryItem, List, LyricLine, Page, Sort, ServerInfo, Song, Status, Track } from "./types";

/** A problem with a message that can be shown on screen as it is. */
export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
  }
}

async function ask<T>(path: string, options?: RequestInit): Promise<T> {
  let answer: Response;
  try {
    answer = await fetch(path, options);
  } catch (problem) {
    if (options?.signal?.aborted) throw problem;
    throw new ApiError("Harmonious didn't answer. Check your connection.", 0);
  }
  const text = await answer.text();
  if (!answer.ok) {
    // Only our own messages are plain text; a proxy in between answers with a whole page.
    const ours = answer.headers.get("Content-Type")?.startsWith("text/plain") && text;
    throw new ApiError(ours || `The server answered with ${answer.status}.`, answer.status);
  }
  return (text ? JSON.parse(text) : undefined) as T;
}

const send = <T>(path: string, body: unknown = {}, signal?: AbortSignal) =>
  ask<T>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
    signal: signal ?? null,
  });

export const getStatus = () => ask<Status>("/api/status");
/** `address` is as typed, or null when the server is set in Docker. */
export const findServer = (address: string | null) =>
  send<ServerInfo>("/api/server", { address } satisfies FindServer);
export const signIn = (details: PasswordSignIn) => send<Account>("/api/sign-in", details);
export const startQuickConnect = (address: string | null, signal: AbortSignal) =>
  send<QuickConnectCode>("/api/quick-connect", { address } satisfies FindServer, signal);
/** Null until the code has been approved. */
export const checkQuickConnect = (id: string, signal: AbortSignal) =>
  send<Account | null>(`/api/quick-connect/${id}`, {}, signal);
export const signOut = () => send<void>("/api/sign-out");

/** Told when a page asks for music and it turns out that nobody is signed in any more. */
export const signedOut = new EventTarget();

async function browse<T>(path: string): Promise<T> {
  try {
    return await ask<T>(path);
  } catch (problem) {
    if (problem instanceof ApiError && problem.status === 401) signedOut.dispatchEvent(new Event("change"));
    throw problem;
  }
}

/** What to list. The server has the same in library.rs. */
export interface Listing {
  list: List;
  /** The album, artist or playlist whose items are wanted. */
  of?: string;
  start?: number;
  limit?: number;
  sort?: Sort;
  /** The ID of a genre. */
  genre?: string;
  /** The first year of ten, such as 1990. */
  decade?: number;
  search?: string;
  favorites?: boolean;
  /** Only what is sorted before this letter. The total then says where the letter begins. */
  before?: string;
}

export function getPage(listing: Listing, can: string): Promise<Page> {
  const query = new URLSearchParams({ can });
  for (const [name, value] of Object.entries(listing)) if (value) query.set(name, String(value));
  return browse<Page>(`/api/library?${query}`);
}

export const getItem = (id: string, can: string) =>
  browse<LibraryItem>(`/api/library/${encodeURIComponent(id)}?can=${encodeURIComponent(can)}`);
export const getGenres = () => browse<Genre[]>("/api/genres");
export const setFavorite = (id: string, favorite: boolean) =>
  send<void>(`/api/favorites/${encodeURIComponent(id)}`, { favorite } satisfies Favorite);

/** The IDs of songs, in order. */
export const createPlaylist = (name: string, songs: string[]) => send<MadePlaylist>("/api/playlists", { name, songs } satisfies NewPlaylist);
export const addToPlaylist = (id: string, songs: string[]) =>
  send<void>(`/api/playlists/${encodeURIComponent(id)}/songs`, { songs } satisfies MoreSongs);

/** What this person has chosen: see preferences.ts. */
export const getSettings = () => ask<unknown>("/api/settings");
/** Goes out even while the page is closing. Null brings back a default. */
export const saveSettings = (changes: Record<string, unknown>) =>
  ask<void>("/api/settings", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(changes), keepalive: true });

/** `version` has to change with the picture, as browsers keep it. */
export const pictureUrl = (version: string) => `/api/picture?v=${version}`;
export const keepPicture = (picture: Blob) =>
  ask<void>("/api/picture", { method: "POST", headers: { "Content-Type": "image/jpeg" }, body: picture });

/** Empty for a song without lyrics. */
export const getLyrics = (song: string) => browse<LyricLine[]>(`/api/songs/${encodeURIComponent(song)}/lyrics`);
/** `can` is what this browser plays: see formats.ts. */
export const getSimilar = (song: string, limit: number, can: string) =>
  browse<LibraryItem[]>(`/api/songs/${encodeURIComponent(song)}/similar?limit=${limit}&can=${encodeURIComponent(can)}`);

/** Goes out even while the page is closing. */
export const report = (what: Report) =>
  ask<void>("/api/playing", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(what),
    keepalive: true,
    signal: AbortSignal.timeout(15_000),
  });

export const getAlbums = (search = "") => ask<Albums>(`/api/test/albums?search=${encodeURIComponent(search)}`);
export const getTracks = (album: string) => ask<Track[]>(`/api/test/albums/${encodeURIComponent(album)}`);

/** Copying needs HTTPS, except this old way, which works on a home network too. */
export function copy(area: HTMLTextAreaElement): boolean {
  area.focus();
  area.select();
  area.setSelectionRange(0, area.value.length);
  return document.execCommand("copy");
}
