<!-- What a click anywhere on an item does: songs play, and everything else opens its page. -->
<script lang="ts">
  import type { LibraryItem } from "./api";
  import { pageOf } from "./library.svelte";

  /** `spot` tells apart items that are on a page twice. */
  const { item, spot, onplay, verb = "Play" }: { item: LibraryItem; spot: string; onplay?: ((event: MouseEvent) => void) | undefined; verb?: string } = $props();
  const title = $derived(item.by ? `${item.name}, ${item.by}` : item.name);
</script>

{#if item.kind === "song"}
  <button class="open" data-key={`${spot} ${item.id}`} aria-label={`${verb} ${title}`} onclick={onplay}></button>
{:else}
  <a class="open" data-key={`${spot} ${item.id}`} href={pageOf(item)} aria-label={title}></a>
{/if}
