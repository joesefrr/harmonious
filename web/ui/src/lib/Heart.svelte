<script lang="ts">
  import type { LibraryItem } from "./api";
  import Icon from "./Icon.svelte";
  import { favorites } from "./library.svelte";

  const { item }: { item: LibraryItem } = $props();
  const on = $derived(favorites.has(item));
</script>

<button class="icon heart" aria-pressed={on} aria-label={`Favorite ${item.name}`} title="Favorite" onclick={() => favorites.toggle(item)}>
  <Icon name={on ? "heart" : "heartOff"} />
</button>
