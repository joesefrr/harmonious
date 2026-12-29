<!-- What to do with the selected songs, above the player. -->
<script lang="ts">
  import type { LibraryItem } from "./api";
  import Icon from "./Icon.svelte";
  import { playSongs, queueSongs, saveSongs } from "./library.svelte";
  import { look } from "./look.svelte";
  import { selection } from "./selection.svelte";

  /** `raised` is for when the player is below. */
  const { raised }: { raised: boolean } = $props();

  function finish(act?: (items: LibraryItem[]) => void) {
    const { items } = selection;
    selection.clear();
    // The buttons are about to go, and the keyboard would start over at the top of the window.
    document.querySelector<HTMLElement>("main")?.focus({ preventScroll: true });
    act?.(items);
  }

  function keys(event: KeyboardEvent) {
    // A menu that is open is closed first.
    if (event.key === "Escape" && !event.defaultPrevented) finish();
  }
</script>

<svelte:window onkeydown={keys} />

<div class="selected dense capsule" data-raised={raised || undefined} role="group" aria-label="Selected songs" {@attach look.pane}>
  <span class="name" role="status">{selection.size} selected</span>
  <button class="btn" onclick={() => finish(items => playSongs(items, 0))}>Play</button>
  <button class="btn" onclick={() => finish(items => queueSongs(items, true))}>Play next</button>
  <button class="btn" onclick={() => finish(items => queueSongs(items, false))}>Add to queue</button>
  <button class="icon" aria-label="Add to a playlist" title="Add to a playlist" onclick={() => finish(saveSongs)}><Icon name="playlistAdd" /></button>
  <button class="icon" aria-label="Clear the selection" onclick={() => finish()}><Icon name="close" /></button>
</div>

<style>
  .selected { position: fixed; z-index: 11; left: 50%; bottom: 20px; translate: -50% 0; display: flex; align-items: center; gap: 4px; padding: 6px 6px 6px 20px; white-space: nowrap; animation: pop .35s var(--spring); }
  .selected[data-raised] { bottom: 108px; }
  @keyframes pop { from { opacity: 0; transform: scale(.86); } }
  .btn { min-height: 40px; padding: 0 14px; font-size: .92rem; background: none; box-shadow: none; }
  .btn:hover { background: rgba(255,255,255,.18); }
  @media (max-width: 760px) {
    .selected { bottom: 80px; padding-left: 14px; }
    .selected[data-raised] { bottom: 154px; }
    .btn { padding: 0 9px; font-size: .84rem; }
  }
</style>
