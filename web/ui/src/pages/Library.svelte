<script lang="ts">
  import { firstIndexAtOrAfter, letters } from "../lib/alphaIndex";
  import type { Listing } from "../lib/api";
  import Card from "../lib/Card.svelte";
  import { Found } from "../lib/found.svelte";
  import Groups from "../lib/Groups.svelte";
  import Icon from "../lib/Icon.svelte";
  import { favorites, genres, getPage, playFrom } from "../lib/library.svelte";
  import Line from "../lib/Line.svelte";
  import LongList from "../lib/LongList.svelte";
  import { menu, say } from "../lib/notices.svelte";
  import { PagedList } from "../lib/pagedList.svelte";
  import { playlists } from "../lib/playlists.svelte";
  import { router } from "../lib/router.svelte";
  import { settings } from "../lib/settings.svelte";
  import Tabs from "../lib/Tabs.svelte";
  import { explain, plural } from "../lib/text";
  import { TABS, type Tab } from "../lib/views";

  const { tab, query }: { tab: Tab; query: URLSearchParams } = $props();
  const SORTS = { name: "Name", artist: "Artist", newest: "Newest first" } as const;
  /** From this one back to the fifties. */
  const DECADES = Array.from({ length: Math.floor(new Date().getFullYear() / 10) - 194 }, (_, n) => (Math.floor(new Date().getFullYear() / 10) - n) * 10);
  type SortName = keyof typeof SORTS;
  const isSort = (name: string | null): name is SortName => name !== null && Object.hasOwn(SORTS, name);

  /** Only albums and songs can be sorted and narrowed down. */
  const sortable = $derived(tab === "albums" || tab === "songs");
  const sort = $derived.by((): SortName => {
    const wanted = query.get("sort");
    return sortable && isSort(wanted) ? wanted : "name";
  });
  const genre = $derived((sortable && query.get("genre")) || "");
  /** The first year of ten, or 0 for all years. */
  const decade = $derived((sortable && DECADES.find(first => String(first) === query.get("decade"))) || 0);
  const lovedOnly = $derived(sortable && query.has("loved"));
  const grid = $derived(settings.now.library === "grid");
  const listing = $derived<Listing | null>(tab === "favorites" ? null : { list: tab, sort, genre, decade, favorites: lovedOnly });
  const list = $derived.by(() => {
    const wanted = listing;
    return wanted && router.keep(keyOf(wanted), () => new PagedList((start, limit) => getPage({ ...wanted, start, limit })));
  });
  /** What tells one list from another. The playlists are asked for again when there is a new one. */
  const keyOf = (wanted: Listing) =>
    [wanted.list, sort, genre, decade, lovedOnly && favorites.version, wanted.list === "playlists" && playlists.made].join(" ");
  // Asked for again after every change, but only when the tab is next opened.
  const loved = $derived(tab === "favorites" ? router.keep(`favorites ${favorites.version}`, findFavorites) : null);
  // Songs by artist are sorted by the album's artist, which isn't always the one they name.
  const lettered = $derived(!!list?.total && tab !== "playlists" && (sort === "name" || (sort === "artist" && tab === "albums")));
  const title = $derived(tab[0]!.toUpperCase() + tab.slice(1));

  let rows = $state<ReturnType<typeof LongList>>();
  let jumps = 0;
  let rail = $state<HTMLElement>();
  /** The letter a finger is on, and the wait before going there. */
  let slid = "", waiting = 0;

  function findFavorites() {
    const found = new Found();
    void askFavorites(found);
    return found;
  }
  const askFavorites = (found: Found) =>
    found.find({ favorites: true }, [["artists", 500], ["albums", 500], ["playlists", 500], ["songs", 500]]);

  $effect(() => {
    if (sortable) genres.load();
  });

  /** The address of a tab, keeping the choices that it shares with this one. */
  function hrefOf(name: Tab, changes: { sort?: SortName; genre?: string; decade?: number; lovedOnly?: boolean } = {}) {
    const choices = { sort, genre, decade, lovedOnly, ...changes }, chosen = new URLSearchParams();
    if (name === "albums" || name === "songs") {
      if (choices.sort !== "name") chosen.set("sort", choices.sort);
      if (choices.genre) chosen.set("genre", choices.genre);
      if (choices.decade) chosen.set("decade", String(choices.decade));
      if (choices.lovedOnly) chosen.set("loved", "");
    }
    return `/library/${name}${chosen.size ? `?${chosen}` : ""}`;
  }

  const tabs = $derived(TABS.map(name => ({ name, label: name[0]!.toUpperCase() + name.slice(1), href: hrefOf(name) })));

  function chooseSort(button: HTMLElement) {
    menu.open((Object.keys(SORTS) as SortName[]).map(name => ({ label: SORTS[name], act: () => router.go(hrefOf(tab, { sort: name }), true) })), button);
  }

  function chooseGenre(button: HTMLElement) {
    const choose = (id: string) => () => router.go(hrefOf(tab, { genre: id }), true);
    menu.open([{ label: "All genres", act: choose("") }, ...genres.all.map(({ id, name }) => ({ label: name, act: choose(id) }))], button);
  }

  function chooseDecade(button: HTMLElement) {
    const choose = (first: number) => () => router.go(hrefOf(tab, { decade: first }), true);
    menu.open([{ label: "All years", act: choose(0) }, ...DECADES.map(first => ({ label: `${first}s`, act: choose(first) }))], button);
  }

  const makePlaylist = () => playlists.ask({ what: "", name: "", find: () => [] });

  /** Jellyfin can count what comes before a letter by sort name. Other orders are searched. */
  async function placeOf(letter: string, wanted: Listing, total: number): Promise<number> {
    if (wanted.sort === "name" && wanted.list !== "songs") {
      return (await getPage({ ...wanted, before: letter, limit: 1 })).total;
    }
    return firstIndexAtOrAfter(letter, total, async start => {
      const item = (await getPage({ ...wanted, start, limit: 1 })).items[0];
      return (wanted.sort === "artist" ? item?.by : item?.name) ?? "";
    });
  }

  /** Which letter is at a height of the window, as a finger drifts sideways. */
  function letterAt(y: number): string {
    const { left, width, top, bottom } = rail!.getBoundingClientRect();
    const at = document.elementFromPoint(left + width / 2, Math.min(Math.max(y, top + 1), bottom - 1));
    return at?.closest("button")?.textContent ?? "";
  }

  /** The letters are small for a finger, so sliding over them works too. */
  function slide(event: PointerEvent) {
    if (!event.buttons) return;
    const letter = letterAt(event.clientY);
    if (!letter || letter === slid) return;
    slid = letter;
    clearTimeout(waiting);
    waiting = window.setTimeout(() => void jump(letter), 80);
  }

  function press(event: MouseEvent, letter: string) {
    clearTimeout(waiting);
    // After sliding, the click still belongs to the letter it began on. The keyboard has no place.
    void jump((event.detail && letterAt(event.clientY)) || letter);
  }

  async function jump(letter: string) {
    const turn = ++jumps, wanted = listing, total = list?.total;
    if (letter === "#") return scrollTo(0, 0);
    if (!wanted || !total) return;
    try {
      const place = await placeOf(letter, wanted, total);
      if (turn === jumps && wanted === listing) rows?.jump(Math.min(place, total - 1));
    } catch (failure) {
      say(explain(failure));
    }
  }
</script>

<svelte:head><title>{title}: Harmonious</title></svelte:head>

<div class={["page", { lettered }]}>
  <div class="between">
    <h1>Library</h1>
    {#if sortable || tab === "playlists"}<div class="tools filters">
      {#if sortable}
        {#if genres.all.length || genre}
          <button class="btn" aria-haspopup="menu" aria-label={`Genre: ${genre ? genres.name(genre) ?? "Genre" : "All genres"}`} onclick={event => chooseGenre(event.currentTarget)}>
            <span class="cut">{genre ? genres.name(genre) ?? "Genre" : "All genres"}</span><Icon name="down" />
          </button>
        {/if}
        <button class="btn" aria-haspopup="menu" aria-label={`Years: ${decade ? `${decade}s` : "All years"}`} onclick={event => chooseDecade(event.currentTarget)}>{decade ? `${decade}s` : "All years"}<Icon name="down" /></button>
        <button class="btn" aria-haspopup="menu" aria-label={`Sort by: ${SORTS[sort]}`} onclick={event => chooseSort(event.currentTarget)}>{SORTS[sort]}<Icon name="down" /></button>
      {:else}<button class="btn" onclick={makePlaylist}><Icon name="plus" />New playlist</button>{/if}
    </div>{/if}
    <div class="tools">
      {#if sortable}
        <button class="icon" aria-pressed={lovedOnly} aria-label="Only favorites" title="Only favorites" onclick={() => router.go(hrefOf(tab, { lovedOnly: !lovedOnly }), true)}><Icon name={lovedOnly ? "heart" : "heartOff"} /></button>
      {/if}
      {#if list}
        <button class="icon" aria-pressed={!grid} aria-label="List" title="List" onclick={() => settings.set("library", "list")}><Icon name="list" /></button>
        <button class="icon" aria-pressed={grid} aria-label="Covers" title="Covers" onclick={() => settings.set("library", "grid")}><Icon name="grid" /></button>
      {/if}
    </div>
  </div>
  <div class="kinds"><Tabs items={tabs} current={tab} label="What to show" replace /></div>

  {#if list && listing}
    {#if list.problem}
      <div class="trouble"><p class="error" role="alert">{list.problem}</p><button class="btn" onclick={() => list.retry()}>Try again</button></div>
    {/if}
    {#if list.total === 0}
      <p class="soft nothing">{genre || decade || lovedOnly ? "Nothing matches these choices." : `There are no ${tab} here yet.`}</p>
    {:else if list.total !== null || !list.problem}
      <p class="soft by count" role="status">{list.total === null ? "Loading…" : plural(list.total, tab.slice(0, -1))}</p>
      {#key list}
        <LongList {list} {grid} bind:this={rows}>
          {#snippet row(item, index)}
            {#if grid}
              <Card {item} spot={tab} onplay={() => playFrom(listing, list, index)} />
            {:else}
              <Line {item} {index} {list} spot={tab} onplay={n => playFrom(listing, list, n)} />
            {/if}
          {/snippet}
        </LongList>
      {/key}
    {/if}
  {:else if loved}
    {#if loved.problem}
      <div class="trouble"><p class="error" role="alert">{loved.problem}</p><button class="btn" onclick={() => askFavorites(loved)}>Try again</button></div>
    {:else if !loved.groups}
      <p class="soft by">Loading…</p>
    {:else if loved.groups.length}
      <Groups groups={loved.groups} />
    {:else}
      <p class="soft nothing">No favorites yet. Mark music with the heart and it shows up here.</p>
    {/if}
  {/if}
</div>

{#if lettered}
  <nav class="rail" aria-label="Jump to a letter" bind:this={rail} onpointerdown={() => (slid = "")} onpointermove={slide}>
    {#each letters as letter (letter)}
      <button aria-label={letter === "#" ? "Top" : letter} onclick={event => press(event, letter)}>{letter}</button>
    {/each}
  </nav>
{/if}

<style>
  .between { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
  h1 { margin-right: auto; }
  .tools { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; max-width: 100%; }
  .tools .btn { min-height: 44px; padding: 0 18px; font-size: .93rem; min-width: 0; max-width: 220px; }
  .kinds { width: fit-content; max-width: 100%; margin: 22px 0 16px; }
  .count { margin-bottom: 12px; }
  .lettered { padding-right: calc(var(--side) + 22px); }

  .rail { position: fixed; z-index: 5; right: calc(var(--side) / 2 - 14px); top: 50%; translate: 0 -50%; height: min(62vh, 560px); display: flex; flex-direction: column; touch-action: none; }
  .rail button { flex: 1; min-height: 0; width: 28px; font-size: .74rem; line-height: 1; font-weight: 600; border-radius: 8px; }
  .rail button:hover { background: rgba(255,255,255,.25); }
  .rail button:focus-visible { outline-offset: -2px; }
  @media (max-width: 760px) {
    .rail { right: 1px; top: 46%; height: 56vh; }
    .rail button { width: 22px; font-size: .66rem; }
    .lettered { padding-right: calc(var(--side) + 12px); }
    /* The filters have a line of their own, which scrolls when a name is long. */
    .filters { order: 1; flex: 0 0 100%; flex-wrap: nowrap; overflow-x: auto; scrollbar-width: none; margin: -4px; padding: 4px; }
    .tools .btn { flex: none; padding: 0 11px 0 14px; font-size: .88rem; gap: 5px; }
    .kinds { margin: 14px 0; }
    /* All five fit on most phones. */
    .kinds :global(a) { padding: 0 clamp(4px, 5vw - 13px, 16px); font-size: .84rem; }
  }
  @media (max-height: 500px) {
    .rail { top: 52%; height: 68vh; }
    /* No room for all: # A C E and so on. */
    .rail button:nth-child(odd):not(:first-child) { display: none; }
  }
</style>
