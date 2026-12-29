/** Everything the page asks of our server. The types come from the Rust code: see types.ts. */
import type { Account, Albums, FindServer, PasswordSignIn, QuickConnectCode, Report, ServerInfo, Song, Status, Track } from "./types";

export type { Account, Album, Albums, ServerInfo, Song, Status, Track } from "./types";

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

/** `can` is what this browser plays: see formats.ts. */
export const getSongs = (album: string, can: string) =>
  ask<Song[]>(`/api/albums/${encodeURIComponent(album)}/songs?can=${encodeURIComponent(can)}`);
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
