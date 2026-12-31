<!-- Asks for a playlist to put songs in: a new one, or one that is there. See playlists.svelte.ts. -->
<script lang="ts">
  import { onMount } from "svelte";
  import type { LibraryItem } from "./api";
  import Cover from "./Cover.svelte";
  import Icon from "./Icon.svelte";
  import { getPage } from "./library.svelte";
  import { look } from "./look.svelte";
  import { say } from "./notices.svelte";
  import { playlists, type Bundle } from "./playlists.svelte";
  import { detailOf, explain } from "./text";

  const { bundle }: { bundle: Bundle } = $props();

  let box: HTMLDialogElement;
  let input: HTMLInputElement;
  let name = $state("");
  let known = $state.raw<readonly LibraryItem[] | null>(null);
  let problem = $state("");
  let busy = $state(false);

  onMount(() => {
    ({ name } = bundle);
    box.showModal();
    input.focus();
    if (bundle.what) void load();
  });

  async function load() {
    try {
      known = (await getPage({ list: "playlists", limit: 500 })).items;
    } catch (failure) {
      problem = explain(failure);
    }
  }

  /** Stays open if it didn't work, so that it can be tried again. */
  async function save(act: () => Promise<string>) {
    if (busy) return;
    busy = true;
    problem = "";
    try {
      const done = await act();
      // Closing it first gives focus back to what opened it.
      box.close();
      say(done);
    } catch (failure) {
      problem = explain(failure);
    }
    busy = false;
  }

  function create(event: SubmitEvent) {
    event.preventDefault();
    const wanted = name.trim();
    if (!wanted) {
      problem = "Give the playlist a name.";
      input.focus();
    } else void save(() => playlists.create(bundle, wanted));
  }

  /** Keys here are not for the page behind, where Escape closes the player. */
  function keys(event: KeyboardEvent) {
    event.stopPropagation();
    if (event.key !== "Escape") return;
    event.preventDefault();
    box.close();
  }

  // Everything within is covered by the pane, so only the space around it is the dialog itself.
  const close = () => box.close();
  const outside = (event: MouseEvent) => { if (event.target === box) close(); };
</script>

<!-- svelte-ignore a11y_click_events_have_key_events, a11y_no_noninteractive_element_interactions (Escape does the same as clicking beside it) -->
<dialog aria-labelledby="save-title" bind:this={box} onclose={() => playlists.close()} onkeydown={keys} onclick={outside}>
  <div class="ask dense" {@attach look.pane}>
    <header>
      <h2 id="save-title">{bundle.what ? "Add to a playlist" : "New playlist"}</h2>
      <button class="icon" aria-label="Close" onclick={close}><Icon name="close" /></button>
    </header>
    {#if bundle.what}<p class="soft cut">{bundle.what}</p>{/if}
    <form onsubmit={create}>
      <input class="field" type="text" maxlength="200" placeholder={bundle.what ? "Name of a new playlist" : "Name"} aria-label="Name of the new playlist" autocomplete="off" bind:this={input} bind:value={name} />
      <button class="btn main" disabled={busy}>Create</button>
    </form>
    {#if problem}<p class="error" role="alert">{problem}</p>{/if}
    {#if known?.length}
      <ul aria-label="Your playlists">
        {#each known as playlist (playlist.id)}
          <li>
            <button disabled={busy} onclick={() => save(() => playlists.add(bundle, playlist))}>
              <Cover cover={playlist.cover} width={44} />
              <span class="words"><span class="name cut">{playlist.name}</span><span class="by soft cut">{detailOf(playlist)}</span></span>
            </button>
          </li>
        {/each}
      </ul>
    {:else if bundle.what && !known && !problem}
      <p class="soft">Loading your playlists…</p>
    {/if}
  </div>
</dialog>

<style>
  dialog { margin: auto; padding: 0; border: 0; background: none; color: inherit; overflow: visible; width: min(460px, calc(100vw - 32px)); max-height: none; }
  dialog::backdrop { background: rgba(8,6,16,.5); }
  .ask { display: flex; flex-direction: column; gap: 14px; max-height: min(640px, calc(100vh - 48px)); max-height: min(640px, calc(100dvh - 48px)); padding: 16px 20px 20px; border-radius: calc(32px * var(--round)); }
  header { display: flex; align-items: center; justify-content: space-between; margin-right: -8px; }
  h2 { font-size: 1.3rem; font-weight: 650; letter-spacing: -.02em; }
  form { display: flex; gap: 10px; }
  ul { flex: 1; min-height: 0; overflow-y: auto; list-style: none; margin: 0 -10px; scrollbar-width: thin; scrollbar-color: rgba(255,255,255,.35) transparent; }
  li button { width: 100%; display: flex; align-items: center; gap: 12px; padding: 6px 10px; text-align: left; border-radius: calc(16px * var(--round)); }
  li button:hover { background: rgba(255,255,255,.14); }
  li button:focus-visible { outline-offset: -3px; }
  li button:disabled { opacity: .5; cursor: default; }
  li :global(.pic) { width: 44px; height: 44px; flex: none; border-radius: calc(11px * var(--round)); box-shadow: none; }
  .words { flex: 1; min-width: 0; }
  .words span { display: block; }
</style>
