<!-- Behind every page: the colours of the current cover, drifting while music plays. Drawn tiny and
     stretched, so it costs little. -->
<script lang="ts">
  import { pictureUrl } from "./api";
  import { colorsOf, paletteFor, PLAIN, type Color, type Palette } from "./colors";
  import { playback } from "./playback.svelte";
  import { scene } from "./backdrop.svelte";
  import { look } from "./look.svelte";
  import { settings } from "./settings.svelte";

  const WIDTH = 160, HEIGHT = 100;
  const FADE_MS = 1100;
  /** It drifts too slowly for more pictures a second than this to be noticed. */
  const DRIFT_MS = 83;

  const chosen = $derived(paletteFor(settings.now.background));
  const picture = $derived(settings.now.background === "picture" ? settings.now.picture : "");
  let canvas: HTMLCanvasElement;
  let from: Palette = PLAIN, goal: Palette = PLAIN;
  let since = -Infinity, time = 0, last = 0, next = 0;

  const faded = () => (look.calm ? 1 : Math.min(1, (performance.now() - since) / FADE_MS));

  function colorsNow(): Palette {
    const part = faded();
    const mix = (a: Color, b: Color): Color =>
      [a[0] + (b[0] - a[0]) * part, a[1] + (b[1] - a[1]) * part, a[2] + (b[2] - a[2]) * part];
    return [mix(from[0], goal[0]), mix(from[1], goal[1]), mix(from[2], goal[2])];
  }

  function draw() {
    const context = canvas.getContext("2d")!;
    const [bright, middle, deep] = colorsNow(), t = time / 9;
    const blob = (x: number, y: number, radius: number, color: Color, strength: number) => {
      const rgb = color.map(Math.round).join(), light = context.createRadialGradient(x, y, 0, x, y, radius);
      light.addColorStop(0, `rgba(${rgb},${strength})`);
      light.addColorStop(1, `rgba(${rgb},0)`);
      context.fillStyle = light;
      context.fillRect(0, 0, WIDTH, HEIGHT);
    };
    context.fillStyle = `rgb(${deep.map(value => Math.round(value * 0.72)).join()})`;
    context.fillRect(0, 0, WIDTH, HEIGHT);
    blob(WIDTH * (0.2 + 0.1 * Math.sin(t)), HEIGHT * (0.35 + 0.15 * Math.cos(t * 0.8)), 85, middle, 0.95);
    blob(WIDTH * (0.85 + 0.08 * Math.cos(t * 0.7)), HEIGHT * (0.25 + 0.12 * Math.sin(t)), 70, bright, 0.8);
    blob(WIDTH * (0.65 + 0.12 * Math.sin(t * 0.6)), HEIGHT * (0.95 + 0.08 * Math.cos(t)), 80, middle, 0.75);
    blob(WIDTH * 0.1, HEIGHT * 1.05, 60, bright, 0.5);
  }

  /** Browsers stop calling this while the tab is hidden, so it costs nothing then. */
  function step(now: number) {
    // The colours may arrive after the page is gone.
    if (!canvas) return;
    const fading = faded() < 1;
    if (fading || now - last >= DRIFT_MS) {
      time += Math.min(0.1, (now - last) / 1000);
      last = now;
      draw();
    }
    next = fading || (playback.playing && !look.calm) ? requestAnimationFrame(step) : 0;
    // The last picture of a fade is the finished one.
    if (!next) draw();
  }

  const wake = () => { next ||= requestAnimationFrame(step); };

  $effect(() => {
    draw();
    return () => cancelAnimationFrame(next);
  });

  $effect(() => {
    const fixed = chosen, { shown } = scene;
    let late = false;
    void (fixed || !shown ? Promise.resolve(fixed ?? PLAIN) : colorsOf(shown)).then(colors => {
      if (late || colors === goal) return;
      from = colorsNow();
      goal = colors;
      since = performance.now();
      wake();
    });
    return () => { late = true; };
  });

  $effect(() => {
    if (playback.playing) wake();
  });
</script>

<canvas bind:this={canvas} width={WIDTH} height={HEIGHT} aria-hidden="true"></canvas>
{#if picture}<img src={pictureUrl(picture)} alt="" />{/if}

<style>
  canvas, img { position: fixed; inset: 0; width: 100%; height: 100%; z-index: -1; }
  /* Dark enough for white text, whatever is in it. */
  img { object-fit: cover; filter: brightness(.36); }
</style>
