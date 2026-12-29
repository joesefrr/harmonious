<!-- Moves with the music, behind the player: bars above the controls, a ring around the cover, or light
     in its colours. It rests while nothing plays. -->
<script lang="ts">
  import { colorsOf, PLAIN, readable, type Color } from "./colors";
  import { drawBars, drawGlow, drawRing } from "./drawing";
  import { glowColors, Levels } from "./levels";
  import { look } from "./look.svelte";
  import { playback } from "./playback.svelte";
  import { settings } from "./settings.svelte";
  import type { VisualizerStyle } from "./spectrum";

  interface Props {
    style: Exclude<VisualizerStyle, "off">;
    cover: string | null;
    /** Whether it has the window to itself. */
    alone: boolean;
    /** Behind words it holds back. */
    faint: boolean;
    /** What the ring goes around: the cover, or without one the middle of the stage. */
    sleeve: HTMLElement | null;
    stage: HTMLElement;
    /** What the bars stand on. */
    deck: HTMLElement;
  }
  const { style, cover, alone, faint, sleeve, stage, deck }: Props = $props();

  /** About 30 pictures a second, as on the TV. */
  const FRAME_MS = 30;
  /** For how long it is drawn after a change, as the cover takes a moment to find its place. */
  const SETTLE_MS = 700;

  const levels = $derived(new Levels(settings.now.bands));
  const { ink } = $derived(settings.now);
  let canvas: HTMLCanvasElement;
  let main = $state.raw<Color>(PLAIN[0]);
  const line = $derived<Color>(ink === "accent" ? look.accent : ink === "cover" ? readable(main) : [255, 255, 255]);
  const lights = $derived(glowColors(ink === "accent" ? look.accent : main));
  let next = 0, last = 0, settled = 0, drift = 0;

  function draw() {
    // Light is soft anyway, so it does without a sharp screen's extra dots.
    const sharp = style === "glow" ? 1 : Math.min(devicePixelRatio, 2);
    const width = innerWidth, height = innerHeight, context = canvas.getContext("2d")!;
    if (canvas.width !== Math.round(width * sharp) || canvas.height !== Math.round(height * sharp)) {
      canvas.width = Math.round(width * sharp);
      canvas.height = Math.round(height * sharp);
    }
    context.setTransform(sharp, 0, 0, sharp, 0, 0);
    context.clearRect(0, 0, width, height);
    if (style === "glow") drawGlow(context, levels, width, height, drift, lights);
    else if (style === "ring") {
      const area = (sleeve ?? stage).getBoundingClientRect();
      const inner = sleeve ? area.width / 2 + 10 : area.height * 0.28;
      drawRing(context, levels, { x: area.left + area.width / 2, y: area.top + area.height / 2, inner }, line, sleeve || alone ? 0.75 : 0.22);
    } else {
      const { left, width: wide, top } = deck.getBoundingClientRect();
      drawBars(context, levels, { left, width: wide, bottom: alone ? height - 22 : top - 6, tallest: height * (alone ? 0.5 : 0.2) }, line, faint && !alone ? 0.22 : 0.45);
    }
  }

  /** Browsers stop calling this while the tab is hidden, so it costs nothing then. */
  function step(now: number) {
    if (now - last < FRAME_MS) {
      next = requestAnimationFrame(step);
      return;
    }
    if (playback.playing) drift += Math.min(0.1, (now - last) / 1000);
    last = now;
    const moving = levels.step(playback.playing ? playback.analyser : null, settings.now.sensitivity / 100);
    draw();
    next = moving || playback.playing || now < settled ? requestAnimationFrame(step) : 0;
  }

  function wake() {
    settled = performance.now() + SETTLE_MS;
    next ||= requestAnimationFrame(step);
  }

  $effect(() => () => cancelAnimationFrame(next));
  $effect(() => {
    void [style, alone, faint, sleeve, levels, line, lights];
    // Playing means that there has been a click, which browsers want first.
    if (playback.playing) void playback.listen();
    wake();
  });
  $effect(() => {
    const wanted = cover;
    void (wanted ? colorsOf(wanted) : Promise.resolve(PLAIN)).then(([color]) => {
      if (wanted === cover) main = color;
    });
  });
</script>

<svelte:window onresize={wake} />
<canvas bind:this={canvas} aria-hidden="true"></canvas>

<style>
  canvas { position: absolute; inset: 0; z-index: -1; width: 100%; height: 100%; pointer-events: none; }
</style>
