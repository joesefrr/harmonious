/** Which page an address stands for. */

export const TABS = ["albums", "artists", "songs", "playlists", "favorites"] as const;
export type Tab = (typeof TABS)[number];

/** The parts of the settings. */
export const SECTIONS = ["account", "look", "layout", "playback", "visualizer", "shortcuts"] as const;
export type Section = (typeof SECTIONS)[number];

export type View =
  | { page: "home" }
  | { page: "library"; tab: Tab }
  | { page: "detail"; kind: "album" | "artist" | "playlist"; id: string }
  | { page: "search" }
  | { page: "player" }
  | { page: "settings"; section: Section }
  | { page: "missing" };

/** The prototype's pages load afresh, so that each test starts with clean memory. */
export const isTestPage = (path: string) => path === "/glass" || path === "/audio";

export function viewOf(path: string): View {
  const [first = "", second = "", ...more] = path.split("/").filter(Boolean);
  if (more.length) return { page: "missing" };
  if (!second) {
    if (!first) return { page: "home" };
    if (first === "library") return { page: "library", tab: "albums" };
    if (first === "settings") return { page: "settings", section: "account" };
    if (first === "search" || first === "player") return { page: first };
  }
  if (first === "library") {
    const tab = TABS.find(name => name === second);
    if (tab) return { page: "library", tab };
  }
  if (first === "settings") {
    const section = SECTIONS.find(name => name === second);
    if (section) return { page: "settings", section };
  }
  if ((first === "album" || first === "artist" || first === "playlist") && /^[0-9a-f]{32}$/i.test(second)) {
    return { page: "detail", kind: first, id: second };
  }
  return { page: "missing" };
}
