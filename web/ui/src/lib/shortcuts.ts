/** What single keys do. Which key does what is up to each person: see preferences.ts. */

/** What can be done, with the key that does it at first. */
export const ACTIONS = {
  toggle: { label: "Play or pause", key: " " },
  next: { label: "Next song", key: "n" },
  previous: { label: "Previous song", key: "p" },
  forward: { label: "Forward 10 seconds", key: "ArrowRight" },
  back: { label: "Back 10 seconds", key: "ArrowLeft" },
  louder: { label: "Volume up", key: "=" },
  quieter: { label: "Volume down", key: "-" },
  mute: { label: "Mute", key: "m" },
  favorite: { label: "Favorite this song", key: "l" },
  shuffle: { label: "Shuffle", key: "s" },
  repeat: { label: "Repeat", key: "r" },
  player: { label: "Open or close the player", key: "f" },
  search: { label: "Search", key: "/" },
} as const;

export type Action = keyof typeof ACTIONS;
export type Keys = Record<Action, string>;

export const actions = Object.keys(ACTIONS) as Action[];

/** Those that go on while their key is held down. */
export const HELD: readonly Action[] = ["forward", "back", "louder", "quieter"];

const NAMES: Record<string, string> = { " ": "Space", ArrowRight: "→", ArrowLeft: "←", ArrowUp: "↑", ArrowDown: "↓" };

/** Capital letters count as small ones, for when Caps Lock is on. */
export const plainKey = (key: string) => (key.length === 1 ? key.toLowerCase() : key);

/** How a key is written on screen. */
export const keyName = (key: string) => NAMES[key] ?? (key.length === 1 ? key.toUpperCase() : key);

export interface Press {
  readonly key: string;
  readonly ctrlKey: boolean;
  readonly metaKey: boolean;
  readonly altKey: boolean;
}

/** Whether a key can be a shortcut. The rest move about the page, or belong to the browser. */
export const canBeShortcut = ({ key, ctrlKey, metaKey, altKey }: Press) =>
  !ctrlKey && !metaKey && !altKey && !["Enter", "Escape", "Tab", "Shift", "Control", "Alt", "Meta", "Dead", "Unidentified"].includes(key);

export function actionFor(press: Press, keys: Readonly<Keys>): Action | null {
  if (!canBeShortcut(press)) return null;
  const key = plainKey(press.key);
  return actions.find(action => keys[action] === key) ?? null;
}
