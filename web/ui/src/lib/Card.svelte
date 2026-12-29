<!-- One item as a cover with its name below, or as a tall poster with its name on it. -->
<script lang="ts">
  import type { LibraryItem } from "./api";
  import Cover from "./Cover.svelte";
  import Icon from "./Icon.svelte";
  import { openMenu, playItem, rightClick } from "./library.svelte";
  import Open from "./Open.svelte";
  import { playback } from "./playback.svelte";
  import { detailOf } from "./text";

  interface Props {
    item: LibraryItem | undefined;
    spot: string;
    poster?: boolean;
    /** What playing a song does. Everything else plays from its start. */
    onplay?: () => void;
  }
  const { item, spot, poster = false, onplay }: Props = $props();

  const now = $derived(!!item?.song && playback.current?.song.id === item.id);
  // An empty line is as high as a full one, so that all cards are.
  const name = $derived(item?.name || "\u00a0");
  const detail = $derived((item && detailOf(item)) || "\u00a0");
</script>

{#snippet words()}
  <div class="name cut">{name}</div>
  <div class="by soft cut">{detail}</div>
{/snippet}

<div class={["item card-item", { now, poster, round: item?.kind === "artist" }]} role="listitem" oncontextmenu={event => rightClick(item, event)}>
  {#if item}<Open {item} {spot} {onplay} />{/if}
  <Cover cover={item?.cover} width={poster ? 340 : 240} {now}>
    {#if poster}<div class="text">{@render words()}</div>{/if}
    {#if item && item.kind !== "artist"}
      <button class="icon more" aria-label={`More for ${item.name}`} aria-haspopup="menu" onclick={event => openMenu(item, event.currentTarget)}><Icon name="more" /></button>
      <button class="icon play" aria-label={`Play ${item.name}`} onclick={() => (item.song && onplay ? onplay() : playItem(item))}><Icon name="play" /></button>
    {/if}
  </Cover>
  {#if !poster}{@render words()}{/if}
</div>
