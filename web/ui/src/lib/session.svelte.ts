/** Who is signed in. */
import { getStatus, signedOut, signOut, type Account, type Status } from "./api";
import { favorites, genres } from "./library.svelte";
import { playback } from "./playback.svelte";
import { router } from "./router.svelte";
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
      this.status = await getStatus();
    } catch (failure) {
      this.problem = explain(failure);
    }
  }

  start(account: Account) {
    // The next person may see other music.
    router.forget();
    favorites.forget();
    genres.forget();
    if (this.status) this.status.account = account;
  }

  /** Throws if the server couldn't be told. */
  async end() {
    // First, so that Jellyfin still hears that the music stopped.
    await playback.stop();
    await signOut();
    if (this.status) this.status.account = null;
    router.go("/", true);
  }
}

export const session = new Session();
