<script lang="ts">
  import { onMount } from "svelte";
  import { copy, getAlbums } from "../lib/api";
  import { measureFrames, type FrameStats } from "../lib/frames";
  import { bestLevel, canBend, glass, type Level } from "../lib/glass";
  import { sampleCovers } from "../lib/sampleCovers";

  const levels: [Level, string][] = [["liquid", "Liquid"], ["soft", "Soft"], ["solid", "Solid"]];
  const SECONDS = 6;

  let level = $state<Level>(bestLevel());
  let frost = $state(10);
  let moving = $state(false);
  let covers = $state<string[]>(sampleCovers);
  let measuring = $state("");
  let results = $state<[string, FrameStats | null][]>([]);
  let area = $state<HTMLTextAreaElement>();
  let copied = $state(false);

  const report = $derived(
    results.length
      ? [
          `Glass test, ${innerWidth}x${innerHeight} at ${devicePixelRatio}x, frosting ${frost}`,
          navigator.userAgent,
          ...results.map(([name, s]) =>
            s
              ? `${name}: average ${s.average.toFixed(1)} ms, p95 ${s.p95.toFixed(1)} ms, slow ${s.slow.toFixed(1)}%`
              : `${name}: not measured, the page was hidden`),
        ].join("\n")
      : "",
  );

  onMount(async () => {
    try {
      const real = (await getAlbums()).albums.flatMap(a => a.cover ?? []);
      // Repeated until there are enough to scroll through.
      if (real.length) covers = Array.from({ length: 48 }, (_, n) => real[n % real.length]!);
    } catch { /* The invented ones will do. */ }
  });

  // Scrolls up and down by itself, so that every pane has to be redrawn in every frame.
  $effect(() => {
    if (!moving) return;
    let next = requestAnimationFrame(function step(now) {
      const room = document.documentElement.scrollHeight - innerHeight;
      scrollTo(0, room * (0.5 - 0.5 * Math.cos(now / 2500)));
      next = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(next);
  });

  async function measureAll() {
    const before = level;
    results = [];
    copied = false;
    moving = true;
    for (const [id, name] of levels) {
      if (id === "liquid" && !canBend) continue;
      level = id;
      measuring = name;
      // Let the change settle, so that making the glass isn't counted.
      await new Promise(done => setTimeout(done, 700));
      results.push([name, await measureFrames(SECONDS * 1000)]);
    }
    moving = false;
    measuring = "";
    level = before;
  }
</script>

<svelte:head><title>Glass test: Harmonious</title></svelte:head>

<nav class="capsule" {@attach glass(level, frost)}>
  <a href="/">Prototype</a><a href="/glass" aria-current="page">Glass</a><a href="/audio">Sound</a>
</nav>

<div class="covers">
  {#each covers as cover, n (n)}<img src={cover} alt="" loading="lazy" />{/each}
</div>

<section class="panel dense" {@attach glass(level, frost)}>
  <h1>Glass test</h1>
  <fieldset class="choice" disabled={!!measuring}>
    <legend>Glass</legend>
    {#each levels as [id, name] (id)}
      <label><input type="radio" name="level" value={id} bind:group={level} disabled={id === "liquid" && !canBend} />{name}</label>
    {/each}
  </fieldset>
  {#if !canBend}<p class="soft">This browser can't bend light, so Liquid isn't offered.</p>{/if}
  <label class="slide">Frosting <input type="range" min="0" max="100" bind:value={frost} disabled={!!measuring} /></label>
  <label class="flip"><input type="checkbox" bind:checked={moving} disabled={!!measuring} /> Scroll by itself</label>
  <button class="btn main" onclick={measureAll} disabled={!!measuring}>
    {measuring ? `Measuring ${measuring}…` : "Measure every level"}
  </button>
  {#if report}
    <textarea readonly rows="7" bind:this={area} value={report} aria-label="Results"></textarea>
    {#if !measuring}<button class="btn" onclick={() => (copied = copy(area!))}>{copied ? "Copied" : "Copy results"}</button>{/if}
  {/if}
</section>

<div class="player capsule" {@attach glass(level, frost)}>
  <img src={covers[0]} alt="" />
  <div><strong>A song title over the glass</strong><div class="soft">Can you read this over every cover?</div></div>
</div>

<style>
  .covers { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(200px, 40vw), 1fr)); gap: 18px; padding: 100px var(--side) 140px; }
  .covers img { width: 100%; aspect-ratio: 1; object-fit: cover; border-radius: 16px; display: block; background: rgba(255,255,255,.06); }
  nav, .panel, .player { position: fixed; z-index: 1; }
  nav { top: 18px; left: 50%; transform: translateX(-50%); display: flex; padding: 5px; }
  nav a { padding: 9px 18px; border-radius: 99px; text-decoration: none; font-weight: 600; }
  nav a[aria-current] { background: rgba(255,255,255,.22); }
  .panel { right: var(--side); top: 92px; width: min(350px, calc(100vw - 2 * var(--side))); max-height: calc(100vh - 210px); overflow-y: auto; padding: 22px; display: grid; gap: 14px; }
  .panel h1 { font-size: 1.4rem; }
  legend { margin-bottom: 8px; }
  .slide { display: grid; gap: 4px; }
  textarea { width: 100%; padding: 10px; border-radius: 12px; border: 1px solid rgba(255,255,255,.2); background: rgba(0,0,0,.35); color: #fff; font: .8rem/1.5 ui-monospace, monospace; resize: vertical; }
  .player { bottom: 22px; left: 50%; transform: translateX(-50%); width: min(620px, calc(100vw - 32px)); padding: 10px 26px 10px 10px; display: flex; gap: 14px; align-items: center; }
  .player img { width: 54px; height: 54px; border-radius: 50%; object-fit: cover; }
</style>
