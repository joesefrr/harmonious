<script lang="ts">
  import { onMount } from "svelte";
  import { gradientFor } from "../lib/colors";
  import { Found } from "../lib/found.svelte";
  import Groups from "../lib/Groups.svelte";
  import Icon from "../lib/Icon.svelte";
  import { genres } from "../lib/library.svelte";
  import { look } from "../lib/look.svelte";
  import { router } from "../lib/router.svelte";

  /** How long to wait for the next letter before searching. */
  const PAUSE_MS = 250;

  const found = router.keep("found", () => new Found());
  let typed = $state(router.query.get("q") ?? "");
  let input: HTMLInputElement;
  let timer = 0;
  const term = $derived(typed.trim());

  onMount(() => {
    genres.load();
    // Coming back, what was found is still here.
    if (term && found.term !== term) search();
    if (!found.groups) input.focus({ preventScroll: true });
    return () => clearTimeout(timer);
  });

  function search() {
    clearTimeout(timer);
    if (!term) return found.clear();
    void found.find({ search: term }, [["artists", 6], ["albums", 12], ["songs", 60], ["playlists", 6]]);
  }

  /** Searches, and puts what was typed in the address. */
  function submit() {
    router.go(term ? `/search?q=${encodeURIComponent(term)}` : "/search", true);
    search();
  }

  function type() {
    clearTimeout(timer);
    if (!term) found.clear();
    timer = window.setTimeout(submit, PAUSE_MS);
  }

  function clear() {
    typed = "";
    type();
    input.focus();
  }
</script>

<svelte:head><title>{term ? `${term}: Harmonious` : "Search: Harmonious"}</title></svelte:head>

<div class="page">
  <h1 class="unseen">Search</h1>
  <div class="find capsule" role="search" {@attach look.pane}>
    <Icon name="search" />
    <input type="search" placeholder="Artists, albums, songs and playlists" aria-label="Search" autocomplete="off" autocapitalize="none" spellcheck="false" enterkeyhint="search"
      bind:this={input} bind:value={typed} oninput={type} onkeydown={event => { if (event.key === "Enter") submit(); }} />
    {#if typed}<button class="icon" aria-label="Clear" onclick={clear}><Icon name="close" /></button>{/if}
  </div>

  {#if found.problem}
    <div class="trouble"><p class="error" role="alert">{found.problem}</p><button class="btn" onclick={search}>Try again</button></div>
  {/if}
  {#if !term}
    {#if genres.all.length}
      <h2>Browse by genre</h2>
      <div class="genres">
        {#each genres.all as { id, name } (id)}
          <a href={`/library/albums?genre=${id}`} data-key={`genre ${id}`} style:background={gradientFor(name)}><span>{name}</span></a>
        {/each}
      </div>
    {/if}
  {:else if found.groups?.length}
    <Groups groups={found.groups} />
  {:else if found.groups}
    <p class="soft nothing" role="status">Nothing matches “{found.term}”.</p>
  {:else if !found.problem}
    <p class="soft nothing" role="status">Searching…</p>
  {/if}
</div>

<style>
  .unseen { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
  .find { display: flex; align-items: center; gap: 12px; width: min(680px, 100%); height: 62px; padding: 0 12px 0 22px; margin: 0 auto 12px; }
  .find:focus-within { outline: 3px solid #fff; outline-offset: 3px; }
  input { flex: 1; min-width: 0; height: 100%; border: 0; background: none; outline: 0; font-size: 1.15rem; -webkit-appearance: none; appearance: none; }
  @media (max-width: 760px) { input { font-size: max(1rem, 16px); text-overflow: ellipsis; } }
  input::placeholder { color: rgba(255,255,255,.7); }
  input::-webkit-search-cancel-button { display: none; }
  .genres { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(190px, 45%), 1fr)); gap: 14px; }
  .genres a { min-width: 0; height: 104px; padding: 16px 18px; display: flex; align-items: flex-end; font-size: 1.15rem; font-weight: 650; line-height: 1.2; text-decoration: none; border-radius: calc(24px * var(--round)); box-shadow: inset 0 1px 1px rgba(255,255,255,.35), inset 0 0 0 1px rgba(255,255,255,.12); transition: transform .35s var(--spring); }
  .genres a:hover { transform: scale(1.02); }
  .genres span { min-width: 0; overflow-wrap: anywhere; }
</style>
