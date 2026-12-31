<script lang="ts">
  import { untrack } from "svelte";
  import Card from "../lib/Card.svelte";
  import { HomeData, homeRow } from "../lib/home.svelte";
  import Icon from "../lib/Icon.svelte";
  import { playSongs } from "../lib/library.svelte";
  import { look } from "../lib/look.svelte";
  import { settings } from "../lib/settings.svelte";
  import { router } from "../lib/router.svelte";
  import { scene } from "../lib/backdrop.svelte";
  import Strip from "../lib/Strip.svelte";
  import { coverUrl } from "../lib/text";
  import Tile from "../lib/Tile.svelte";

  const home = router.keep("home", () => new HomeData());
  const picks = $derived(home.picks ?? []);
  const pick = $derived(picks[home.pick]);
  const album = $derived(pick?.song?.albumId);
  const rows = $derived(settings.now.rows.filter(({ on }) => on).map(row => ({ ...homeRow(row), id: row.id, items: home.rows.get(row.id) })));
  const empty = $derived(home.picks?.length === 0 && rows.length > 0 && rows.every(({ items }) => items?.length === 0));
  const wanted = $derived(`${settings.now.banner} ${rows.map(({ id }) => id).join()}`);
  /** Holds the place of a row that is on its way. */
  const unknown = Array.from({ length: 9 }, () => undefined);

  // Coming back from the settings, other rows may be wanted than were loaded.
  $effect(() => {
    void wanted;
    untrack(() => void home.load());
  });
  $effect(() => {
    if (pick) scene.cover = pick.cover;
  });
</script>

<svelte:head><title>Harmonious</title></svelte:head>

<h1 class="unseen">Home</h1>

{#if pick || (home.picks === null && settings.now.banner !== "off" && !home.problem)}
  <section class="hero" aria-label="Suggestions">
    <div class="art">
      {#key pick?.id}{#if pick?.cover}<img src={coverUrl(pick.cover, 900)} alt="" />{/if}{/key}
    </div>
    <div class="words">
      {#if pick}
        <div class="why">{home.why}</div>
        <h2>{pick.name}</h2>
        <div class="why">{pick.by}</div>
        <div class="go">
          <button class="btn main" onclick={() => playSongs(picks, home.pick)}><Icon name="play" />Play</button>
          {#if album}<a class="btn capsule" href={`/album/${album}`} data-key="hero-album" {@attach look.pane}>Go to album</a>{/if}
        </div>
      {/if}
    </div>
    {#if picks.length > 1}
      <div class="picks" role="group" aria-label="Choose a song" {@attach look.pane}>
        {#each picks as song, n (song.id)}
          <button aria-pressed={n === home.pick} aria-label={`${song.name}, ${song.by}`} onclick={() => (home.pick = n)}>
            {#if song.cover}<img src={coverUrl(song.cover, 64)} alt="" />{/if}
          </button>
        {/each}
      </div>
    {/if}
  </section>
{/if}

<div class={["rows", { plain: !pick && (home.picks !== null || settings.now.banner === "off" || home.problem) }]}>
  {#if home.problem}
    <div class="trouble"><p class="error" role="alert">{home.problem}</p><button class="btn" onclick={() => home.load()}>Try again</button></div>
  {:else if empty}
    <p class="soft nothing">There is no music on this server yet.</p>
  {:else if !rows.length && !pick && home.picks}
    <p class="soft nothing">Nothing is chosen for this page. <a class="link" href="/settings/layout">Choose what it shows</a></p>
  {/if}
  {#each rows as { id, title, shape, items } (id)}
    {#if items ? items.length : !home.problem}
      <Strip {title} stacked={shape === "tile"}>
        {#each items ?? unknown as item, n (n)}
          {#if shape === "tile"}
            <Tile {item} spot={id} onplay={() => items && playSongs(items, n)} />
          {:else}
            <Card {item} spot={id} poster={shape === "poster"} />
          {/if}
        {/each}
      </Strip>
    {:else if id === "played" && !home.problem && !empty}
      <p class="soft hint">Songs you play often show up here.</p>
    {/if}
  {/each}
</div>

<style>
  .unseen { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }

  /* The chosen song's cover fills the top of the page and melts into the background. */
  .hero { position: relative; min-height: min(74vh, 680px); display: flex; align-items: flex-end; gap: 24px; padding: 120px var(--side) 44px; }
  .art { position: absolute; z-index: -1; inset: 0; overflow: hidden; -webkit-mask: linear-gradient(#000 45%, transparent); mask: linear-gradient(#000 45%, transparent); }
  .art img { position: absolute; right: 0; top: 0; width: 76%; height: 100%; object-fit: cover; -webkit-mask: linear-gradient(90deg, transparent, #000 55%); mask: linear-gradient(90deg, transparent, #000 55%); animation: arrive 1.1s var(--ease); }
  /* Keeps white words readable over a pale cover. */
  .art::after { content: ""; position: absolute; inset: 0; background: linear-gradient(75deg, rgba(8,6,16,.62), rgba(8,6,16,.3) 50%, transparent 75%), linear-gradient(rgba(8,6,16,.35), transparent 130px); }
  @keyframes arrive { from { opacity: 0; transform: scale(1.06); } }
  .words { flex: 1; min-width: 0; }
  h2 { font-size: clamp(2.7rem, 7.2vw, 6.2rem); font-weight: 700; letter-spacing: -.03em; line-height: 1; margin: 10px 0 16px; text-wrap: balance; overflow-wrap: anywhere; text-shadow: 0 2px 40px rgba(0,0,0,.25);
    display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 4; line-clamp: 4; overflow: hidden; padding-bottom: .08em; }
  .why { font-size: 1.1rem; color: rgba(255,255,255,.9); text-shadow: 0 1px 12px rgba(0,0,0,.5); }
  .go { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 28px; }
  .go .btn { min-height: 52px; padding: 0 30px; }
  .picks { display: flex; gap: 8px; padding: 9px; border-radius: calc(26px * var(--round)); flex: none; }
  .picks button { width: 58px; height: 58px; border-radius: calc(18px * var(--round)); overflow: hidden; background: rgba(255,255,255,.12); transition: transform .4s var(--spring), box-shadow .2s; opacity: .8; }
  @media (hover: hover) { .picks button:hover { transform: translateY(-4px); opacity: 1; } }
  .picks button[aria-pressed=true] { opacity: 1; box-shadow: 0 0 0 2.5px #fff; }
  .picks img { display: block; width: 100%; height: 100%; object-fit: cover; }

  .rows { padding-bottom: 150px; display: grid; gap: calc(44px * var(--air)); grid-template-columns: minmax(0, 1fr); }
  .plain { padding-top: calc(104px + var(--safe-top)); }
  .hint { padding: 0 var(--side); }

  @media (max-width: 760px) {
    .hero { min-height: 0; flex-direction: column; align-items: stretch; padding: 74vw var(--side) 34px; }
    .art { inset: 0 0 auto; height: 108vw; -webkit-mask: linear-gradient(#000 50%, transparent); mask: linear-gradient(#000 50%, transparent); }
    .art img { width: 100%; -webkit-mask: none; mask: none; }
    .art::after { background: linear-gradient(rgba(8,6,16,.35), transparent 30%, transparent 45%, rgba(8,6,16,.55) 75%); }
    h2 { font-size: clamp(2.6rem, 13.5vw, 4rem); }
    .go { margin-top: 20px; gap: 10px; }
    .go .btn { padding: 0 clamp(16px, 6vw, 30px); }
    .picks { justify-content: space-between; }
    .picks button { flex: 1; width: auto; height: auto; aspect-ratio: 1; }
    .rows { gap: calc(32px * var(--air)); padding-bottom: calc(160px + var(--foot)); }
  }
  /* On its side, the banner is as wide as on a computer but has to fit the height. */
  @media (max-height: 500px) and (min-width: 560px) {
    .hero { min-height: 100vh; min-height: 100svh; flex-direction: row; align-items: flex-end; padding: 76px var(--side) 24px; }
    .art { inset: 0; height: auto; }
    h2 { font-size: 2.4rem; -webkit-line-clamp: 2; line-clamp: 2; }
    .picks button { flex: none; width: 46px; height: 46px; }
    .rows { padding-bottom: calc(90px + var(--foot)); }
  }
</style>
