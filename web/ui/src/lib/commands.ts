/** What keyboard shortcuts do. Those that change something unseen say so. */
import { favorites, itemOf } from "./library.svelte";
import { menu, say } from "./notices.svelte";
import { playback } from "./playback.svelte";
import { playlists } from "./playlists.svelte";
import { router } from "./router.svelte";
import { settings } from "./settings.svelte";
import { actionFor, HELD, type Action } from "./shortcuts";

const REPEATS = { off: "Repeat is off", all: "Repeating the queue", one: "Repeating this song" } as const;

function nudge(by: number) {
  if (!playback.hasVolume) return;
  playback.setVolume(Math.min(Math.max(Math.round((playback.volume + by) * 100) / 100, 0), 1));
  say(`Volume ${Math.round(playback.volume * 100)}%`);
}

const acts: Record<Action, () => void> = {
  toggle: () => playback.toggle(),
  next: () => playback.next(),
  previous: () => playback.previous(),
  forward: () => playback.seekBy(10),
  back: () => playback.seekBy(-10),
  louder: () => nudge(0.05),
  quieter: () => nudge(-0.05),
  mute: () => {
    if (!playback.hasVolume) return;
    playback.toggleMute();
    say(playback.muted ? "Muted" : "Sound on");
  },
  favorite: () => {
    const item = playback.current && itemOf(playback.current.song);
    if (item) void favorites.toggle(item);
  },
  shuffle: () => {
    playback.toggleShuffle();
    say(playback.shuffled ? "Shuffle is on" : "Shuffle is off");
  },
  repeat: () => {
    playback.cycleRepeat();
    say(REPEATS[playback.repeat]);
  },
  player: () => {
    if (router.path === "/player") router.back("/");
    else router.go("/player");
  },
  search: () => router.go("/search"),
};

/** Whether a key belongs to what has focus rather than to the shortcuts. */
function isTaken(target: EventTarget | null, key: string): boolean {
  if (!(target instanceof Element)) return false;
  if (target.closest("input, textarea, select, dialog, [role=menu]")) return true;
  // These move between items, also when there is none in that direction.
  if (key.startsWith("Arrow")) return target.closest("[data-key], .grip") !== null;
  // Space presses what the keyboard is on. What was only clicked keeps focus too, but then it is free.
  return key === " " && target.closest("a, button")?.matches(":focus-visible") === true;
}

/** For the window. */
export function onShortcut(event: KeyboardEvent) {
  if (event.defaultPrevented || !settings.now.useKeys || menu.choices.length || playlists.bundle) return;
  const action = actionFor(event, settings.now.keys);
  if (!action || isTaken(event.target, event.key)) return;
  if (action !== "search" && !playback.current) return;
  event.preventDefault();
  if (!event.repeat || HELD.includes(action)) acts[action]();
}
