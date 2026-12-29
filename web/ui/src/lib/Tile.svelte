<!-- A song on the home page. -->
<script lang="ts">
  import type { LibraryItem } from "./api";
  import Cover from "./Cover.svelte";
  import Icon from "./Icon.svelte";
  import { openMenu, rightClick } from "./library.svelte";
  import Open from "./Open.svelte";
  import { playback } from "./playback.svelte";
  import { detailOf } from "./text";

  const { item, spot, onplay }: { item: LibraryItem | undefined; spot: string; onplay: () => void } = $props();
  const now = $derived(!!item?.song && playback.current?.song.id === item.id);
</script>

<div class={["item tile", { now }]} role="listitem" oncontextmenu={event => rightClick(item, event)}>
  {#if item}<Open {item} {spot} {onplay} />{/if}
  <Cover cover={item?.cover} width={60} {now} />
  {#if item}
    <div class="text"><div class="name cut">{item.name}</div><div class="by soft cut">{detailOf(item)}</div></div>
    <button class="icon more" aria-label={`More for ${item.name}`} aria-haspopup="menu" onclick={event => openMenu(item, event.currentTarget)}><Icon name="more" /></button>
  {/if}
</div>
