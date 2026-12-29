/** Who is signed in. */
import { getStatus, signedOut, signOut, type Account, type Status } from "./api";
import { favorites, genres } from "./library.svelte";
import { playback } from "./playback.svelte";
import { say } from "./notices.svelte";
import { router } from "./router.svelte";
import { settings } from "./settings.svelte";
import { explain } from "./text";

class Session {
  /** Null until the server has answered. */
  status = $state<Status | null>(null);
  problem = $state("");

  constructor() {
    signedOut.addEventListener("change", () => void this.load());
  }

  async load() {
    this.problem = "";
    try {
      const status = await getStatus();
      // First, so that the pages never show up in another look.
      if (status.account && !this.status?.account) await settings.load();
      this.status = status;
    } catch (failure) {
      this.problem = explain(failure);
    }
  }

  async start(account: Account) {
    // The next person may see other music.
    router.forget();
    favorites.forget();
    genres.forget();
    try {
      await settings.load();
    } catch (failure) {
      say(`Your settings couldn't be loaded. ${explain(failure)}`);
    }
    if (this.status) this.status.account = account;
  }

  /** Throws if the server couldn't be told. */
  async end() {
    // First, so that Jellyfin still hears that the music stopped.
    await playback.stop();
    await settings.save();
    await signOut();
    if (this.status) this.status.account = null;
    router.go("/", true);
  }
}

export const session = new Session();
