<!-- What surrounds every page once someone is signed in. -->
<script lang="ts">
  import { untrack } from "svelte";
  import type { Account } from "./lib/api";
  import Apply from "./lib/Apply.svelte";
  import { arrows } from "./lib/arrows";
  import { onShortcut } from "./lib/commands";
  import Floating from "./lib/Floating.svelte";
  import Logo from "./lib/Logo.svelte";
  import { look } from "./lib/look.svelte";
  import MiniPlayer from "./lib/MiniPlayer.svelte";
  import { menu, say } from "./lib/notices.svelte";
  import { playback } from "./lib/playback.svelte";
  import { playlists } from "./lib/playlists.svelte";
  import { router } from "./lib/router.svelte";
  import SavePlaylist from "./lib/SavePlaylist.svelte";
  import Scene from "./lib/Scene.svelte";
  import Selected from "./lib/Selected.svelte";
  import { selection } from "./lib/selection.svelte";
  import { session } from "./lib/session.svelte";
  import Tabs from "./lib/Tabs.svelte";
  import { explain } from "./lib/text";
  import { viewOf } from "./lib/views";
  import Detail from "./pages/Detail.svelte";
  import Home from "./pages/Home.svelte";
  import Library from "./pages/Library.svelte";
  import Player from "./pages/Player.svelte";
  import Search from "./pages/Search.svelte";
  import Settings from "./pages/Settings.svelte";

  const { account }: { account: Account } = $props();
  const view = $derived(viewOf(router.path));
  /** The page as the visitor last had the library, for its tab to go back to. */
  let libraryAddress = $state("/library/albums");
  let scrolled = $state(false);

  const places = $derived([
    { name: "home", label: "Home", href: "/", icon: "home" },
    { name: "library", label: "Library", href: libraryAddress, icon: "library" },
    { name: "search", label: "Search", href: "/search", icon: "search" },
  ] as const);
  const place = $derived(view.page === "home" || view.page === "search" ? view.page : view.page === "library" || view.page === "detail" ? "library" : "");

  $effect(() => {
    if (view.page === "library") libraryAddress = `${router.path}${router.query.size ? `?${router.query}` : ""}`;
  });
  $effect(() => {
    void router.key;
    untrack(() => menu.close());
  });
  $effect(() => {
    // What is selected belongs to what the page shows.
    void [router.key, router.path, router.query];
    untrack(() => selection.clear());
  });

  const arrive = (page: HTMLElement) => untrack(() => void router.arrive(page));

  function openAccount(button: HTMLElement) {
    menu.open([
      { label: "Settings", act: () => router.go("/settings") },
      { label: "Test the glass", act: () => location.assign("/glass") },
      { label: "Test the sound", act: () => location.assign("/audio") },
      { label: `Sign out ${account.userName}`, act: () => void session.end().catch(failure => say(explain(failure))) },
    ], button);
  }
</script>

<svelte:window onscroll={() => (scrolled = scrollY > 60)} onkeydown={onShortcut} />

<Apply />
<Scene />
<!-- The player covers everything, and has the same controls and more. -->
{#if view.page !== "player"}
  <header>
    <a class={["brand", { scrolled }]} href="/" aria-label="Harmonious, home"><Logo /></a>
    <div class="nav"><Tabs items={places} current={place} label="Main" /></div>
    <div class="mine capsule" {@attach look.pane}>
      <button class="icon" aria-haspopup="menu" aria-label="Settings and account" title={`${account.userName} on ${account.serverName}`} onclick={event => openAccount(event.currentTarget)}>
        <b>{(account.userName[0] ?? "?").toUpperCase()}</b>
      </button>
    </div>
  </header>
{/if}

{#key router.key}
  <main tabindex="-1" {@attach arrows} {@attach arrive}>
    {#if view.page === "home"}<Home />
    {:else if view.page === "library"}<Library tab={view.tab} query={router.query} />
    {:else if view.page === "detail"}<Detail kind={view.kind} id={view.id} />
    {:else if view.page === "search"}<Search />
    {:else if view.page === "player"}<Player />
    {:else if view.page === "settings"}<Settings section={view.section} {account} />
    {:else}
      <div class="page"><h1>There is no such page</h1><p class="lost"><a class="btn" href="/">Go to the home page</a></p></div>
    {/if}
  </main>
{/key}

{#if playback.current && view.page !== "player"}<MiniPlayer song={playback.current.song} />{/if}
{#if selection.size}<Selected raised={!!playback.current} />{/if}
{#if playlists.bundle}<SavePlaylist bundle={playlists.bundle} />{/if}
<Floating />

<style>
  main { outline: 0; }
  header { position: fixed; z-index: 10; top: calc(18px + var(--safe-top)); left: var(--side); right: var(--side); display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; pointer-events: none; }
  header > * { pointer-events: auto; }
  .brand { justify-self: start; text-decoration: none; text-shadow: 0 1px 10px rgba(0,0,0,.5); border-radius: 12px; transition: opacity .3s, transform .3s; }
  .brand :global(.brand) { font-size: 1.25rem; gap: 12px; }
  .brand :global(svg) { width: 34px; height: 34px; }
  .scrolled:not(:focus-visible) { opacity: 0; transform: translateY(-10px); pointer-events: none; }
  .mine { justify-self: end; padding: 3px; }
  b { width: 34px; height: 34px; border-radius: 50%; display: grid; place-items: center; background: linear-gradient(140deg, #8f6bff, #ff5d94); }
  .lost { margin-top: 24px; }
  /* On phones the navigation moves to the thumb. */
  @media (max-width: 760px) {
    header { top: calc(12px + var(--safe-top)); grid-template-columns: 1fr auto; }
    .nav { position: fixed; left: 12px; right: 12px; bottom: var(--foot); }
    /* So that what scrolls below the navigation doesn't clutter it. */
    .nav::before { content: ""; position: fixed; z-index: -1; inset: auto 0 0; height: calc(150px + var(--foot)); background: linear-gradient(transparent, rgba(8,7,13,.72) 65%); pointer-events: none; }
  }
  /* A phone on its side has no height to spare, so there it is at the top again. */
  @media (max-height: 500px) and (min-width: 560px) {
    header { top: calc(10px + var(--safe-top)); grid-template-columns: 1fr auto 1fr; }
    .nav { position: static; }
    .nav::before { content: none; }
  }
  @media (max-height: 500px) and (min-width: 560px) and (max-width: 760px) {
    header { grid-template-columns: auto 1fr; }
    .brand { display: none; }
  }
</style>
