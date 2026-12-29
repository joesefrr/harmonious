<!-- The page of an album, artist or playlist. -->
<script lang="ts">
  import Card from "../lib/Card.svelte";
  import { DetailData, type DetailKind } from "../lib/detail.svelte";
  import Heart from "../lib/Heart.svelte";
  import Icon from "../lib/Icon.svelte";
  import { openMenu, playFrom, playItem, shuffleItem } from "../lib/library.svelte";
  import Line from "../lib/Line.svelte";
  import LongList from "../lib/LongList.svelte";
  import { playlists } from "../lib/playlists.svelte";
  import { router } from "../lib/router.svelte";
  import { scene } from "../lib/backdrop.svelte";
  import Strip from "../lib/Strip.svelte";
  import { coverUrl, duration, plural } from "../lib/text";

  const { kind, id }: { kind: DetailKind; id: string } = $props();
  const detail = $derived(router.keep(`${kind} ${id} ${playlists.versionOf(id)}`, () => new DetailData(kind, id)));
  const item = $derived(detail.item);
  const list = $derived(detail.list);

  $effect(() => {
    if (item?.cover) scene.cover = item.cover;
  });

  const facts = $derived.by(() => {
    const { total } = list;
    if (total === null) return "";
    if (kind === "artist") return plural(total, "album");
    const songs = list.whole();
    const length = songs ? duration(songs.reduce((sum, { song }) => sum + (song?.seconds ?? 0), 0)) : "";
    return [kind === "album" && item?.year, kind === "album" && item?.genre, [plural(total, "song"), length].filter(Boolean).join(", ")].filter(Boolean).join(" · ");
  });
</script>

<svelte:head><title>{item ? `${item.name}: Harmonious` : "Harmonious"}</title></svelte:head>

<div class="page">
  {#if detail.problem && !item}
    <div class="trouble"><p class="error" role="alert">{detail.problem}</p><button class="btn" onclick={() => { void detail.load(); list.retry(); }}>Try again</button></div>
  {:else}
    <div class="lede">
      <div class={["pic", { round: kind === "artist" }]}>{#if item?.cover}<img src={coverUrl(item.cover, 300)} alt="" />{/if}</div>
      <div class="words">
        <div class="soft">{kind[0]!.toUpperCase() + kind.slice(1)}</div>
        <h1>{item?.name ?? "\u00a0"}</h1>
        <p>
          {#if item?.kind === "album" && item.by}
            {#if item.artistId}<a class="link" href={`/artist/${item.artistId}`} data-key="artist">{item.by}</a>{:else}{item.by}{/if}
            <span class="soft">{facts && ` · ${facts}`}</span>
          {:else}<span class="soft">{facts || "\u00a0"}</span>{/if}
        </p>
        <div class="go">
          <button class="btn main" disabled={!item} onclick={() => item && playItem(item)}><Icon name="play" />Play</button>
          <button class="btn" disabled={!item} onclick={() => item && shuffleItem(item)}><Icon name="shuffle" />Shuffle</button>
          {#if item}
            <Heart {item} />
            <button class="icon" aria-label="More" title="More" aria-haspopup="menu" onclick={event => openMenu(item, event.currentTarget)}><Icon name="more" /></button>
          {/if}
        </div>
      </div>
    </div>

    {#if kind === "artist"}<h2>Albums</h2>{/if}
    {#if list.problem}
      <div class="trouble"><p class="error" role="alert">{list.problem}</p><button class="btn" onclick={() => list.retry()}>Try again</button></div>
    {:else if list.total === 0}
      <p class="soft nothing">There is nothing here.</p>
    {/if}
    {#if list.total !== 0}
      <LongList {list} grid={kind === "artist"}>
        {#snippet row(one, index)}
          {#if kind === "artist"}<Card item={one} spot="album" />
          {:else}<Line item={one} {index} {list} spot="song" numbered={kind === "album"} albumBy={item?.by ?? ""} onplay={n => playFrom(detail.listing, list, n)} />{/if}
        {/snippet}
      </LongList>
    {/if}

    {#if item && detail.others.length}
      <div class="wide">
        <Strip title={`More by ${item.by}`}>
          {#each detail.others as other (other.id)}<Card item={other} spot="other" />{/each}
        </Strip>
      </div>
    {/if}
  {/if}
</div>

<style>
  .lede { display: flex; align-items: flex-end; gap: 36px; margin-bottom: 30px; }
  .lede > .pic { width: clamp(180px, 24vw, 300px); aspect-ratio: 1; flex: none; }
  .words { min-width: 0; display: grid; gap: 12px; justify-items: start; }
  .go { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-top: 10px; }
  .wide { margin: 40px calc(var(--side) * -1) 0; }
  @media (max-width: 760px) {
    .lede { flex-direction: column; align-items: center; text-align: center; gap: 22px; }
    .lede > .pic { width: 62vw; }
    .words { justify-items: center; }
    .go { justify-content: center; gap: 6px; }
  }
</style>
