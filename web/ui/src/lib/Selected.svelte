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

<div class="selected dense" data-raised={raised || undefined} role="group" aria-label="Selected songs" {@attach look.pane}>
  <button class="icon" aria-label="Clear the selection" title="Clear the selection" onclick={() => finish()}><Icon name="close" /></button>
  <span class="name" role="status">{selection.size} selected</span>
  <button class="btn" onclick={() => finish(items => playSongs(items, 0))}>Play</button>
  <button class="btn" onclick={() => finish(items => queueSongs(items, true))}>Play next</button>
  <button class="btn" onclick={() => finish(items => queueSongs(items, false))}>Add to queue</button>
  <button class="icon" aria-label="Add to a playlist" title="Add to a playlist" onclick={() => finish(saveSongs)}><Icon name="playlistAdd" /></button>
</div>

<style>
  .selected { position: fixed; z-index: 11; left: 50%; bottom: calc(20px + var(--safe-bottom)); translate: -50% 0; display: flex; align-items: center; gap: 4px; padding: 6px 10px 6px 6px; border-radius: calc(28px * var(--round)); white-space: nowrap; animation: pop .35s var(--spring); }
  .selected[data-raised] { bottom: calc(108px + var(--safe-bottom)); }
  .name { margin-right: 10px; }
  @keyframes pop { from { opacity: 0; transform: scale(.86); } }
  .btn { min-height: 40px; padding: 0 14px; font-size: .92rem; background: none; box-shadow: none; }
  .btn:hover { background: rgba(255,255,255,.18); }
  @media (max-width: 760px) {
    /* What to do goes below how many there are, as it doesn't fit beside it. */
    .selected { bottom: calc(68px + var(--foot)); width: min(420px, 100vw - 24px); flex-wrap: wrap; gap: 0; padding: 4px 6px 6px; }
    .selected[data-raised] { bottom: calc(142px + var(--foot)); }
    .name { flex: 1 0 calc(100% - 60px); margin: 0; }
    .btn { flex: 1 0 auto; padding: 0 6px; font-size: min(.92rem, 4.1vw); }
  }
  @media (max-height: 500px) and (min-width: 560px) {
    .selected { bottom: var(--foot); }
    .selected[data-raised] { bottom: calc(68px + var(--foot)); }
  }
</style>
