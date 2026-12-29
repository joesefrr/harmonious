<!-- A titled row that scrolls sideways. With `stacked`, its items are three to a column. -->
<script lang="ts">
  import type { Snippet } from "svelte";
  import Icon from "./Icon.svelte";
  import { look } from "./look.svelte";

  const { title, stacked = false, children }: { title: string; stacked?: boolean; children: Snippet } = $props();
  let strip: HTMLElement;

  function scroll(way: 1 | -1) {
    strip.scrollBy({ left: way * strip.clientWidth * 0.8, behavior: look.calm ? "auto" : "smooth" });
  }
</script>

<section aria-label={title}>
  <div class="head">
    <h2>{title}</h2>
    <div class="ways">
      <button class="icon" aria-label="Scroll back" onclick={() => scroll(-1)}><Icon name="left" /></button>
      <button class="icon" aria-label="Scroll on" onclick={() => scroll(1)}><Icon name="right" /></button>
    </div>
  </div>
  <div class={["strip", { stacked }]} role="list" bind:this={strip}>{@render children()}</div>
</section>

<style>
  section { min-width: 0; }
  .head { display: flex; align-items: center; justify-content: space-between; padding: 0 var(--side); margin-bottom: 14px; min-height: 44px; }
  .head h2 { font-size: 1.6rem; font-weight: 650; letter-spacing: -.015em; margin: 0; }
  .ways { display: flex; }
  .strip { display: flex; gap: calc(20px * var(--air)); overflow-x: auto; padding: 6px var(--side) 10px; scroll-padding: 0 var(--side); scroll-snap-type: x proximity; scrollbar-width: none; }
  .strip::-webkit-scrollbar { display: none; }
  .strip > :global(*) { flex: none; scroll-snap-align: start; }
  .strip > :global(.card-item) { width: var(--cover); }
  .strip > :global(.poster) { width: calc(var(--cover) * 1.35); }
  .stacked { display: grid; grid-auto-flow: column; grid-template-rows: repeat(3, auto); grid-auto-columns: minmax(300px, calc((100% - 28px) / 3)); gap: calc(12px * var(--air)) 14px; }
  @media (max-width: 760px) {
    .ways { display: none; }
    .strip { gap: 14px; }
    .stacked { grid-auto-columns: 84%; gap: 12px 14px; }
    .head h2 { font-size: 1.4rem; }
  }
</style>
