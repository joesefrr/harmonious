<!-- A list or grid of any length. Only what is near the screen exists, so thousands of songs scroll as
     smoothly as ten. All rows have to be equally high; how high is measured on the first one. -->
<script lang="ts">
  import { untrack, type Snippet } from "svelte";
  import type { LibraryItem } from "./api";
  import type { Rows } from "./pagedList.svelte";

  interface Props {
    list: Rows;
    grid?: boolean;
    row: Snippet<[item: LibraryItem | undefined, index: number]>;
  }
  const { list, grid = false, row }: Props = $props();

  /** Rows that are ready above and below the screen. */
  const SPARE = 6;
  /** How many to hold a place for before the length is known. */
  const UNKNOWN = 12;
  /** The least time between asking for parts, so that racing past thousands doesn't ask for all. */
  const ASK_MS = 80;
  /** How far below the top of the window a row is brought, to be clear of the navigation. */
  const HEADROOM = 100;

  let box: HTMLElement;
  let shown: HTMLElement;
  let columns = $state(1);
  /** From the top of one row to the top of the next. */
  let pitch = $state(0);
  let first = $state(0);
  let count = $state(24);
  let asking = 0;

  const total = $derived(list.total ?? UNKNOWN);
  const height = $derived(Math.ceil(total / columns) * pitch);
  const start = $derived(Math.max(0, Math.min(first, Math.ceil(total / columns) - 1)) * columns);
  const end = $derived(Math.min(total, (first + count) * columns));
  const indexes = $derived(Array.from({ length: Math.max(0, end - start) }, (_, n) => start + n));

  function look() {
    if (!pitch) return;
    const above = -box.getBoundingClientRect().top;
    const rows = Math.ceil(total / columns);
    count = Math.ceil(innerHeight / pitch) + 2 * SPARE;
    first = Math.max(0, Math.min(Math.floor(above / pitch) - SPARE, rows - count));
  }

  function measure() {
    const style = getComputedStyle(shown), one = shown.firstElementChild;
    columns = grid ? Math.max(1, style.gridTemplateColumns.split(" ").length) : 1;
    if (one) pitch = one.getBoundingClientRect().height + (parseFloat(style.rowGap) || 0);
    look();
  }

  $effect(() => {
    // What is above the list may change its height too, which moves the list.
    const watcher = new ResizeObserver(measure);
    watcher.observe(shown);
    watcher.observe(document.body);
    addEventListener("scroll", look, { passive: true });
    addEventListener("resize", measure);
    untrack(measure);
    return () => {
      clearTimeout(asking);
      watcher.disconnect();
      removeEventListener("scroll", look);
      removeEventListener("resize", measure);
    };
  });

  $effect(() => {
    void [list, start, end];
    asking ||= window.setTimeout(() => {
      asking = 0;
      list.need(start, end);
    }, ASK_MS);
  });

  /** Scrolls to an item. */
  export function jump(index: number) {
    scrollTo(0, scrollY + box.getBoundingClientRect().top + Math.floor(index / columns) * pitch - HEADROOM);
  }
</script>

<div bind:this={box} style:height={pitch ? `${height}px` : undefined}>
  <div class={{ grid, lines: !grid }} role="list" bind:this={shown} style:transform={`translateY(${(start / columns) * pitch}px)`}>
    {#each indexes as index (index)}{@render row(list.at(index), index)}{/each}
  </div>
</div>

<style>
  .lines { display: grid; row-gap: 2px; grid-template-columns: minmax(0, 1fr); }
  .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(var(--cover), 45%), 1fr)); gap: calc(26px * var(--air)) calc(20px * var(--air)); }
  @media (max-width: 760px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px 14px; } }
</style>
