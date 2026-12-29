<!-- Artists, albums, playlists and songs below each other. -->
<script lang="ts">
  import type { Group } from "./found.svelte";
  import { playSongs } from "./library.svelte";
  import Line from "./Line.svelte";
  import LongList from "./LongList.svelte";
  import { rowsOf } from "./pagedList.svelte";

  const { groups }: { groups: readonly Group[] } = $props();
  const lists = $derived(groups.map(group => ({ ...group, list: rowsOf(group.items) })));
</script>

{#each lists as { title, items, list } (title)}
  <section aria-label={title}>
    <h2>{title}</h2>
    <LongList {list}>
      {#snippet row(item, index)}
        <Line {item} {index} {list} spot={title} onplay={n => playSongs(items, n)} />
      {/snippet}
    </LongList>
  </section>
{/each}
