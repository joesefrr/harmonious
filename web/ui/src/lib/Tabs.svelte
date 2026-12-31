<!-- Links in a capsule of glass, with a drop of light that slides to the current one. -->
<script lang="ts">
  import Icon, { type IconName } from "./Icon.svelte";
  import { look } from "./look.svelte";

  interface Item { name: string; label: string; href: string; icon?: IconName }
  /** With `replace`, choosing one doesn't add a page for Back to return to. */
  const { items, current, label, replace = false }: { items: readonly Item[]; current: string; label: string; replace?: boolean } = $props();

  let bar: HTMLElement;
  let left = $state(0), width = $state(0);

  /** Where not all of them fit, the current one is brought into view. */
  function reveal() {
    const chosen = bar.querySelector<HTMLElement>("[aria-current]");
    if (chosen) bar.scrollLeft = chosen.offsetLeft - (bar.clientWidth - chosen.offsetWidth) / 2;
  }

  function measure() {
    const chosen = bar.querySelector<HTMLElement>("[aria-current]");
    left = chosen?.offsetLeft ?? 0;
    width = chosen?.offsetWidth ?? 0;
  }

  $effect(() => {
    void current;
    measure();
    reveal();
    const watcher = new ResizeObserver(measure);
    watcher.observe(bar);
    return () => watcher.disconnect();
  });
</script>

<nav class="tabs capsule" aria-label={label} bind:this={bar} {@attach look.pane}>
  <i class="drop" style:width={`${width}px`} style:transform={`translateX(${left}px)`}></i>
  {#each items as item (item.name)}
    <a href={item.href} aria-current={item.name === current ? "page" : undefined} data-replace={replace ? "" : undefined}>
      {#if item.icon}<Icon name={item.icon} />{/if}{item.label}
    </a>
  {/each}
</nav>

<style>
  .tabs { display: flex; padding: 5px; max-width: 100%; overflow-x: auto; scrollbar-width: none; }
  .tabs::-webkit-scrollbar { display: none; }
  .drop { position: absolute; top: 5px; bottom: 5px; left: 0; border-radius: 99px; background: rgba(255,255,255,.22); box-shadow: inset 0 1px 1px rgba(255,255,255,.5), inset 0 0 0 1px rgba(255,255,255,.12), 0 4px 12px rgba(0,0,0,.2); transition: transform .55s var(--spring), width .45s var(--spring); }
  a { position: relative; flex: 1 0 auto; min-height: 40px; padding: 0 20px; border-radius: 99px; display: flex; align-items: center; justify-content: center; gap: 8px; font-weight: 600; font-size: .95rem; color: rgba(255,255,255,.82); text-decoration: none; white-space: nowrap; }
  a:hover, a[aria-current] { color: #fff; }
  a:focus-visible { outline-offset: -3px; }
  @media (max-width: 760px) { a { min-height: 46px; padding: 0 clamp(6px, 5vw - 8px, 16px); font-size: min(.95rem, 4.2vw); } }
</style>
