<!-- The lyrics of a song. Timed ones follow it, and a click on a line goes there. Make a new one for
     each song, so that one song's words are never shown against another. -->
<script lang="ts" module>
  import type { LyricLine } from "./types";

  /** What was loaded last, as this comes and goes while a song plays. */
  let known: { id: string; lines: readonly LyricLine[] } | null = null;
</script>

<script lang="ts">
  import { onMount } from "svelte";
  import { getLyrics } from "./api";
  import { look } from "./look.svelte";
  import { isSynced, lineAt } from "./lyrics";
  import { playback } from "./playback.svelte";
  import { explain } from "./text";

  /** `centered` is for when the words have the page to themselves. */
  const { id, centered = false }: { id: string; centered?: boolean } = $props();

  const FOLLOW_MS = 100;
  /** Someone reading ahead isn't pulled back until they have stopped for this long. */
  const READING_MS = 4000;
  /** Browsers may land just before the moment asked for, which is still the line before. */
  const INSIDE_MS = 30;

  let box: HTMLElement;
  let lines = $state.raw<readonly LyricLine[] | null>(null);
  let problem = $state("");
  let line = $state(-1);
  let readAt = -Infinity;
  const synced = $derived(lines !== null && isSynced(lines));

  async function load() {
    problem = "";
    if (known?.id !== id) {
      try {
        known = { id, lines: await getLyrics(id) };
      } catch (failure) {
        problem = explain(failure);
        return;
      }
    }
    if (known.id === id) ({ lines } = known);
  }

  /** The line being sung sits in the middle; before the singing starts, the first one waits there. */
  function center(smooth: boolean) {
    const now = box.querySelectorAll<HTMLElement>("button")[Math.max(line, 0)];
    if (!synced || !now) return;
    box.scrollTo({ top: now.offsetTop + (now.offsetHeight - box.clientHeight) / 2, behavior: smooth && !look.calm ? "smooth" : "auto" });
  }

  const reading = () => { readAt = performance.now(); };

  function go({ startMs }: LyricLine) {
    readAt = -Infinity;
    playback.seek((startMs! + INSIDE_MS) / 1000);
  }

  onMount(() => {
    void load();
    const watcher = new ResizeObserver(() => center(false));
    watcher.observe(box);
    return () => watcher.disconnect();
  });

  $effect(() => {
    const words = lines;
    if (!words || !synced) return;
    const follow = () => { line = lineAt(words, playback.positionNow() * 1000); };
    follow();
    const timer = setInterval(follow, FOLLOW_MS);
    return () => clearInterval(timer);
  });

  let placed = false;
  $effect(() => {
    void line;
    if (!lines) return;
    if (!placed || performance.now() - readAt > READING_MS) center(placed);
    placed = true;
  });
</script>

<!-- svelte-ignore a11y_no_noninteractive_tabindex (words without times have to be scrolled with the keyboard) -->
<div class={["words", { centered }]} role="region" aria-label="Lyrics" tabindex={lines?.length && !synced ? 0 : undefined} bind:this={box} onwheel={reading} ontouchmove={reading}>
  {#if problem}
    <div class="note"><p class="error" role="alert">{problem}</p><button class="btn" onclick={load}>Try again</button></div>
  {:else if !lines}
    <div class="note soft">Loading lyrics…</div>
  {:else if !lines.length}
    <div class="note soft">No lyrics for this song.</div>
  {:else if synced}
    <div class="space"></div>
    {#each lines as one, n (n)}
      <!-- A timed line with no words is a break in the singing. -->
      <button data-key={`line ${n}`} tabindex={n === Math.max(line, 0) ? 0 : -1} aria-current={n === line ? "true" : undefined} onclick={() => go(one)}>{one.text || "♪"}</button>
    {/each}
    <div class="space"></div>
  {:else}
    <div class="plain">{#each lines as one, n (n)}<p>{one.text || "\u00a0"}</p>{/each}</div>
  {/if}
</div>

<style>
  .words { position: relative; height: 100%; overflow-y: auto; scrollbar-width: none; border-radius: calc(24px * var(--round)); -webkit-mask: linear-gradient(transparent, #000 14%, #000 86%, transparent); mask: linear-gradient(transparent, #000 14%, #000 86%, transparent); }
  .words::-webkit-scrollbar { display: none; }
  /* So that the first and the last line can reach the middle too. */
  .space { height: 50%; }
  /* The line being sung grows by --grow; the width leaves room for that, so no line wraps anew. */
  button:not(.btn) { --grow: 1.3; display: block; width: 100%; max-width: calc(99% / var(--grow)); padding: 12px; border-radius: calc(16px * var(--round)); text-align: left; font-size: 1.4rem; line-height: 1.3; font-weight: 600; letter-spacing: -.01em; color: rgba(255,255,255,.4); transform-origin: 0 50%; transition: color .3s, transform .45s var(--ease); overflow-wrap: anywhere; }
  button:not(.btn):hover { color: #fff; }
  button:not(.btn):focus-visible { outline-offset: -3px; }
  button[aria-current] { color: var(--accent); transform: scale(var(--grow)); }
  .centered button:not(.btn) { margin: 0 auto; text-align: center; transform-origin: 50% 50%; }
  .plain { padding: 22% 12px; display: grid; gap: 8px; font-size: 1.25rem; line-height: 1.4; overflow-wrap: anywhere; }
  .centered .plain { text-align: center; }
  .note { height: 100%; display: grid; place-content: center; justify-items: center; gap: 14px; text-align: center; }
  @media (max-width: 760px) { button:not(.btn) { font-size: 1.2rem; } }
</style>
