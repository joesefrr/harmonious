/** What the server's test_api.rs sends. W1 generates these from the Rust types. */
export interface Album {
  id: string;
  name: string;
  by: string;
  cover: string | null;
}

export interface Track {
  title: string;
  seconds: number;
  url: string;
  trackGain: number | null;
  albumGain: number | null;
}

export interface Albums {
  connected: boolean;
  problem: string | null;
  albums: Album[];
}

async function get<T>(path: string): Promise<T> {
  const answer = await fetch(path);
  if (!answer.ok) throw new Error((await answer.text()) || `The server answered with ${answer.status}.`);
  return answer.json();
}

export const getAlbums = (search = "") => get<Albums>(`/api/test/albums?search=${encodeURIComponent(search)}`);
export const getTracks = (album: string) => get<Track[]>(`/api/test/albums/${encodeURIComponent(album)}`);

/** Copying needs HTTPS, except this old way, which works on a home network too. */
export function copy(area: HTMLTextAreaElement): boolean {
  area.focus();
  area.select();
  area.setSelectionRange(0, area.value.length);
  return document.execCommand("copy");
}
