/**
 * What the person who is signed in has chosen. It takes effect at once, and is kept on the server a
 * moment later, so that it follows them to other browsers.
 */
import { getSettings, saveSettings } from "./api";
import { say } from "./notices.svelte";
import { changesFor, defaults, names, preferencesFrom, type Name, type Preferences } from "./preferences";
import { explain } from "./text";

/** How long to wait for the next change, as a slider makes many. */
const PAUSE_MS = 600;

class Settings {
  /** Change it with `set`, or it isn't kept. */
  now = $state<Preferences>(defaults());
  #unsaved = new Set<Name>();
  #timer = 0;
  #saving: Promise<void> | null = null;

  constructor() {
    addEventListener("pagehide", () => void this.save());
  }

  /** Throws if the server doesn't answer. */
  async load() {
    const kept = await getSettings();
    clearTimeout(this.#timer);
    this.#unsaved.clear();
    this.now = preferencesFrom(kept);
  }

  set<K extends Name>(name: K, value: Preferences[K]) {
    this.now[name] = value;
    this.#later([name]);
  }

  setAll(values: Partial<Preferences>) {
    Object.assign(this.now, values);
    this.#later(Object.keys(values) as Name[]);
  }

  /** Brings back how everything was at first, except for saved themes. */
  reset() {
    const { themes: _, ...others } = defaults();
    this.setAll(others);
  }

  /** Keeps what has changed right away. */
  async save() {
    clearTimeout(this.#timer);
    // One after the other, so that an older choice never arrives last.
    if (this.#saving) await this.#saving;
    if (!this.#unsaved.size) return;
    const changed = names.filter(name => this.#unsaved.has(name));
    this.#unsaved.clear();
    this.#saving = saveSettings(changesFor($state.snapshot(this.now) as Preferences, changed)).catch((failure: unknown) => {
      // They go out with the next change.
      for (const name of changed) this.#unsaved.add(name);
      say(`Your settings weren't saved. ${explain(failure)}`);
    });
    await this.#saving;
    this.#saving = null;
  }

  #later(changed: readonly Name[]) {
    for (const name of changed) this.#unsaved.add(name);
    clearTimeout(this.#timer);
    this.#timer = window.setTimeout(() => void this.save(), PAUSE_MS);
  }
}

export const settings = new Settings();
