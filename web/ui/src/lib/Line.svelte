<!-- One item as a line of a list. Without an item, it holds the place of one that is on its way. -->
<script lang="ts">
  import type { LibraryItem } from "./api";
  import Beat from "./Beat.svelte";
  import Cover from "./Cover.svelte";
  import Heart from "./Heart.svelte";
  import Icon from "./Icon.svelte";
  import { openMenu, rightClick } from "./library.svelte";
  import Open from "./Open.svelte";
  import type { Rows } from "./pagedList.svelte";
  import { playback } from "./playback.svelte";
  import { selection } from "./selection.svelte";
  import { clock, detailOf } from "./text";

  interface Props {
    item: LibraryItem | undefined;
    index: number;
    /** What it is a line of, for selecting several songs. */
    list: Rows;
    spot: string;
    /** For the songs of an album: a number instead of its cover. */
    numbered?: boolean;
    /** The album's artist, who needn't be named on every line. */
    albumBy?: string;
    onplay: (index: number) => void;
  }
  const { item, index, list, spot, numbered = false, albumBy = "", onplay }: Props = $props();

  const now = $derived(!!item?.song && playback.current?.song.id === item.id);
  const chosen = $derived(selection.has(list, index));
  const choice = $derived(item?.song ? [{ label: chosen ? "Deselect" : "Select", act: () => choose(false) }] : []);
  const detail = $derived(item && !(numbered && item.by === albumBy) ? detailOf(item) : "");
  const from = $derived(numbered ? "" : item?.song?.album ?? (item?.kind === "album" ? item.genre : "") ?? "");

  const choose = (through: boolean) => void selection.choose(list, index, through);

  function press(event: MouseEvent) {
    if (selection.size || event.ctrlKey || event.metaKey || event.shiftKey) choose(event.shiftKey);
    else onplay(index);
  }
</script>

<div class={["item line", { now, chosen, choosing: selection.size, round: item?.kind === "artist" }]} role="listitem" oncontextmenu={event => rightClick(item, event, choice)}>
  {#if item}<Open {item} {spot} onplay={press} verb={selection.size ? "Select" : "Play"} />{/if}
  <div class="lead">
    {#if !numbered}<Cover cover={item?.cover} width={48} {now} />
    {:else if now}<Beat />
    {:else}<span class="soft">{index + 1}</span>{/if}
    {#if item?.song}
      <button class="icon tick" role="checkbox" aria-checked={chosen} aria-label={`Select ${item.name}`} onclick={event => choose(event.shiftKey)}></button>
    {/if}
  </div>
  {#if item}
    <div class="text">
      <div class="name cut">{item.name}</div>
      {#if detail}<div class="by soft cut">{detail}</div>{/if}
    </div>
    {#if from}<div class="from by soft cut">{from}</div>{/if}
    {#if item.song}<span class="long soft">{clock(item.song.seconds)}</span>{/if}
    <Heart {item} />
    <button class="icon more" aria-label={`More for ${item.name}`} aria-haspopup="menu" onclick={event => openMenu(item, event.currentTarget, choice)}><Icon name="more" /></button>
  {/if}
</div>
