/** What the page takes its colours from. */
import { playback } from "./playback.svelte";

class SceneSource {
  /** The cover to use while nothing is playing. */
  cover = $state<string | null>(null);

  get shown() { return playback.current ? playback.current.song.cover : this.cover; }
}

export const scene = new SceneSource();
