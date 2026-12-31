<!-- Everything that can be chosen. It takes effect at once, so the page itself is the preview. -->
<script lang="ts">
  import type { Account } from "../lib/api";
  import { SECTIONS, type Section } from "../lib/views";
  import AccountPart from "./settings/AccountPart.svelte";
  import LayoutPart from "./settings/LayoutPart.svelte";
  import LookPart from "./settings/LookPart.svelte";
  import PlaybackPart from "./settings/PlaybackPart.svelte";
  import ShortcutsPart from "./settings/ShortcutsPart.svelte";
  import VisualizerPart from "./settings/VisualizerPart.svelte";

  const { section, account }: { section: Section; account: Account } = $props();
  let menu: HTMLElement;

  // On phones not all of them fit, and the current one is brought into view.
  $effect(() => {
    void section;
    const chosen = menu.querySelector<HTMLElement>("[aria-current]");
    if (chosen) menu.scrollLeft = chosen.offsetLeft - (menu.clientWidth - chosen.offsetWidth) / 2;
  });

  const NAMES: Record<Section, string> = {
    account: "Account", look: "Look", layout: "Home and library", playback: "Playback", visualizer: "Visualizer", shortcuts: "Shortcuts",
  };
</script>

<svelte:head><title>Settings: Harmonious</title></svelte:head>

<div class="page">
  <h1>Settings</h1>
  <div class="settings">
    <nav aria-label="Settings" bind:this={menu}>
      {#each SECTIONS as name (name)}
        <a href={`/settings/${name}`} data-replace="" aria-current={name === section ? "page" : undefined}>{NAMES[name]}</a>
      {/each}
    </nav>
    <div class="parts">
      {#if section === "account"}<AccountPart {account} />
      {:else if section === "look"}<LookPart />
      {:else if section === "layout"}<LayoutPart />
      {:else if section === "playback"}<PlaybackPart />
      {:else if section === "visualizer"}<VisualizerPart />
      {:else}<ShortcutsPart />{/if}
    </div>
  </div>
</div>

<style>
  .settings { display: grid; grid-template-columns: 200px minmax(0, 780px); gap: 48px; align-items: start; margin-top: 30px; }
  nav { position: sticky; top: 100px; display: grid; gap: 2px; }
  nav a { display: flex; align-items: center; min-height: 44px; padding: 0 16px; border-radius: calc(16px * var(--round)); font-weight: 600; color: rgba(255,255,255,.85); text-decoration: none; white-space: nowrap; }
  nav a:hover { background: rgba(255,255,255,.12); }
  nav a[aria-current] { background: rgba(255,255,255,.2); color: #fff; }
  /* What the parts share. */
  .parts :global(h2) { margin: 0 0 6px; }
  .parts :global(h2 ~ h2) { margin-top: 34px; }
  .parts :global(h2 + p) { margin-bottom: 14px; }
  .parts :global(.box) { padding: 6px 22px; border-radius: calc(28px * var(--round)); background: rgba(10,8,18,.26); box-shadow: inset 0 1px 0 rgba(255,255,255,.16), inset 0 0 0 1px rgba(255,255,255,.08); }
  .parts :global(.box .btn), .parts :global(.actions .btn) { min-height: 42px; padding: 0 18px; font-size: .93rem; }
  .parts :global(.actions) { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }
  @media (max-width: 760px) {
    .settings { grid-template-columns: minmax(0, 1fr); gap: 20px; margin-top: 18px; }
    nav { position: relative; top: 0; display: flex; overflow-x: auto; margin: 0 calc(var(--side) * -1); padding: 4px var(--side); scrollbar-width: none; }
    .parts :global(.box) { padding: 4px 16px; }
  }
</style>
