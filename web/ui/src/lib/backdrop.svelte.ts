/** What the background takes its colours from while nothing is playing. */
class SceneSource {
  cover = $state<string | null>(null);
}

export const scene = new SceneSource();
