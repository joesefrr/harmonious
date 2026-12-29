/**
 * Everything a person can choose, what it is at first, and which values make sense. The server keeps
 * these without looking at them, and themes come from files, so every value is checked here.
 */
import { isHex, SCENES } from "./colors";
import { BANDS } from "./levels";
import { levellings, type Levelling } from "./loudness";
import { actions, ACTIONS, canBeShortcut, type Keys } from "./shortcuts";
import { visualizerStyles, type VisualizerStyle } from "./spectrum";

/** What the player shows beside its controls. */
export const PARTS = ["cover", "lyrics", "queue"] as const;
export type Part = (typeof PARTS)[number];

export const homeRowNames = ["played", "rediscover", "released", "recent", "added", "loved", "playlists"] as const;
export type HomeRowName = (typeof homeRowNames)[number];

/** A row of the home page. */
export interface RowChoice {
  /** One of the names above, or "playlist:" or "genre:" and an ID. */
  id: string;
  on: boolean;
  /** What a playlist or genre is called. */
  title?: string;
}

/** What a theme sets. Text size and motion suit a person and the glass level a device, so they aren't part of it. */
export interface ThemeLook {
  /** From 0 to 100. */
  frost: number;
  /** "cover", "picture", the name of a scene, or a colour. */
  background: string;
  /** "cover", or a colour. */
  accent: string;
  /** How round corners are, in percent. */
  round: number;
  space: "roomy" | "compact";
}

export interface Theme {
  name: string;
  look: ThemeLook;
}

export interface Preferences extends ThemeLook {
  themes: Theme[];
  /** Which version of their own picture to ask for; empty without one. */
  picture: string;
  /** In percent. */
  text: number;
  motion: "full" | "less";
  /** How wide covers are, in pixels. */
  cover: number;
  banner: "favorites" | "added" | "off";
  rows: RowChoice[];
  library: "list" | "grid";
  /** Those the player shows where there is room for several. */
  parts: Part[];
  levelling: Levelling;
  exact: boolean;
  /** In seconds; 0 is off. */
  crossfade: number;
  /** The most data a song may take, in kilobits a second; 0 is for no limit. */
  quality: number;
  /** How many songs one press of "Add similar" adds. */
  similar: number;
  visualizer: VisualizerStyle;
  /** Automatic is white bars, and light in the colours of the cover. */
  ink: "auto" | "accent" | "cover";
  /** In percent. */
  sensitivity: number;
  bands: number;
  useKeys: boolean;
  keys: Keys;
}

export type Name = keyof Preferences;

export const QUALITIES = [0, 320, 192, 128] as const;
export const SIMILAR = [10, 20, 30, 50] as const;
export const LONGEST_THEME_NAME = 30;
const MOST_THEMES = 50;
const MOST_ROWS = 40;
const ID = /^(playlist|genre):[0-9a-f]{32}$/i;

/** Made anew each time, as the result may be changed. */
export const defaults = (): Preferences => ({
  frost: 10,
  background: "cover",
  accent: "#ffffff",
  round: 100,
  space: "roomy",
  themes: [],
  picture: "",
  text: 100,
  motion: "full",
  cover: 200,
  banner: "favorites",
  rows: homeRowNames.map((id, n) => ({ id, on: n < 3 })),
  library: "list",
  parts: [...PARTS],
  levelling: "auto",
  exact: false,
  crossfade: 0,
  quality: 0,
  similar: 20,
  visualizer: "off",
  ink: "auto",
  sensitivity: 100,
  bands: BANDS,
  useKeys: true,
  keys: Object.fromEntries(actions.map(action => [action, ACTIONS[action].key])) as Keys,
});

/** Gives the value if it makes sense, or the nearest one that does; otherwise undefined. */
type Check<T> = (value: unknown) => T | undefined;

const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === "object" && value !== null && !Array.isArray(value);
const flag: Check<boolean> = value => (typeof value === "boolean" ? value : undefined);
const oneOf = <T>(options: readonly T[]): Check<T> => value => options.find(option => option === value);
const between = (least: number, most: number): Check<number> => value =>
  typeof value === "number" && Number.isFinite(value) ? Math.round(Math.min(Math.max(value, least), most)) : undefined;
const words = (value: unknown, longest: number) => (typeof value === "string" ? value.trim().slice(0, longest) || undefined : undefined);

const checkLook: { [K in keyof ThemeLook]: Check<ThemeLook[K]> } = {
  frost: between(0, 100),
  background: value => (isHex(value) || value === "cover" || value === "picture" || (typeof value === "string" && Object.hasOwn(SCENES, value)) ? (value as string) : undefined),
  accent: value => (isHex(value) || value === "cover" ? (value as string) : undefined),
  round: between(25, 115),
  space: oneOf(["roomy", "compact"]),
};

function checkTheme(value: unknown): Theme | undefined {
  if (!isRecord(value) || !isRecord(value.look)) return undefined;
  const name = words(value.name, LONGEST_THEME_NAME);
  const frost = checkLook.frost(value.look.frost), background = checkLook.background(value.look.background);
  const accent = checkLook.accent(value.look.accent), round = checkLook.round(value.look.round), space = checkLook.space(value.look.space);
  if (name === undefined || frost === undefined || background === undefined || accent === undefined || round === undefined || space === undefined) return undefined;
  // A picture belongs to one person, and isn't part of a theme.
  return { name, look: { frost, background: background === "picture" ? "cover" : background, accent, round, space } };
}

function checkRow(value: unknown): RowChoice | undefined {
  if (!isRecord(value) || typeof value.id !== "string" || typeof value.on !== "boolean") return undefined;
  const { id, on } = value;
  if (homeRowNames.some(name => name === id)) return { id, on };
  const title = words(value.title, 200);
  return ID.test(id) && title !== undefined ? { id, on, title } : undefined;
}

/** Only the first of those that `key` says are the same. */
function distinct<T>(items: readonly T[], key: (item: T) => string): T[] {
  const seen = new Set<string>();
  return items.filter(item => !seen.has(key(item)) && seen.add(key(item)));
}

const listOf = <T>(value: unknown, check: Check<T>) => (Array.isArray(value) ? value.map(check).filter(item => item !== undefined) as T[] : undefined);

const checks: { [K in Name]: Check<Preferences[K]> } = {
  ...checkLook,
  themes: value => {
    const themes = listOf(value, checkTheme);
    return themes && distinct(themes, ({ name }) => name).slice(0, MOST_THEMES);
  },
  picture: value => (typeof value === "string" && /^[0-9a-z]{0,20}$/.test(value) ? value : undefined),
  text: between(90, 130),
  motion: oneOf(["full", "less"]),
  cover: between(140, 280),
  banner: oneOf(["favorites", "added", "off"]),
  rows: value => {
    const rows = listOf(value, checkRow);
    if (!rows) return undefined;
    // Rows that came with a newer version are there to be turned on.
    const missing = homeRowNames.filter(name => !rows.some(({ id }) => id === name)).map(id => ({ id, on: false }));
    const own = distinct(rows, ({ id }) => id).slice(0, MOST_ROWS);
    return [...own, ...missing];
  },
  library: oneOf(["list", "grid"]),
  parts: value => (Array.isArray(value) ? PARTS.filter(part => value.includes(part)) : undefined),
  levelling: oneOf(levellings),
  exact: flag,
  crossfade: between(0, 12),
  quality: oneOf<number>(QUALITIES),
  similar: oneOf<number>(SIMILAR),
  visualizer: oneOf(visualizerStyles),
  ink: oneOf(["auto", "accent", "cover"]),
  sensitivity: between(50, 150),
  bands: value => {
    const bands = between(16, 96)(value);
    return bands && Math.round(bands / 8) * 8;
  },
  useKeys: flag,
  keys: value => {
    if (!isRecord(value)) return undefined;
    const keys = defaults().keys;
    for (const action of actions) {
      const key = value[action];
      if (typeof key === "string" && key.length > 0 && key.length <= 20 && canBeShortcut({ key, ctrlKey: false, metaKey: false, altKey: false })) keys[action] = key;
    }
    return keys;
  },
};

export const names = Object.keys(checks) as Name[];

/** What was kept, with the default for everything that is missing or makes no sense. */
export function preferencesFrom(kept: unknown): Preferences {
  const result = defaults();
  if (!isRecord(kept)) return result;
  const take = <K extends Name>(name: K) => {
    const value = Object.hasOwn(kept, name) ? checks[name](kept[name]) : undefined;
    if (value !== undefined) result[name] = value;
  };
  names.forEach(name => take(name));
  return result;
}

/** What to send to the server for `changed`: null stands for a default, so that it needn't be kept. */
export function changesFor(now: Preferences, changed: Iterable<Name>): Record<string, unknown> {
  const original = defaults();
  return Object.fromEntries([...changed].map(name => [name, JSON.stringify(now[name]) === JSON.stringify(original[name]) ? null : now[name]]));
}

// ---- Themes ----

const theme = (name: string, frost: number, background: string, accent: string, round: number): Theme =>
  ({ name, look: { frost, background, accent, round, space: "roomy" } });

export const readyMade: readonly Theme[] = [
  theme("Original", 10, "cover", "#ffffff", 100),
  theme("Nebula", 25, "aurora", "#c9b0ff", 115),
  theme("Harbor", 10, "sea", "#92f2c8", 100),
  theme("Campfire", 45, "ember", "#ffd08a", 85),
  theme("After dark", 70, "night", "#8fd0ff", 45),
];

export const lookOf = ({ frost, background, accent, round, space }: ThemeLook): ThemeLook => ({ frost, background, accent, round, space });

export const isSameLook = (a: ThemeLook, b: ThemeLook) => JSON.stringify(lookOf(a)) === JSON.stringify(lookOf(b));

const FILE_TYPE = "harmonious-theme";

/** A theme as the text of a file. */
export const toFile = ({ name, look }: Theme) => JSON.stringify({ type: FILE_TYPE, version: 1, name, look: lookOf(look) }, null, 2);

/** The theme in a file, or null if it holds none. */
export function fromFile(text: string): Theme | null {
  try {
    const value: unknown = JSON.parse(text);
    return (isRecord(value) && value.type === FILE_TYPE && checkTheme(value)) || null;
  } catch {
    return null;
  }
}
