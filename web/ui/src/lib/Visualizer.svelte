<!-- Moves with the music, behind the player: bars above the controls, a ring around the cover, or light
     in its colours. It rests while nothing plays. -->
<script lang="ts">
  import { colorsOf, PLAIN, type Color } from "./colors";
  import { BANDS, glowColors, Levels } from "./levels";
  import { playback } from "./playback.svelte";
  import type { VisualizerStyle } from "./spectrum";

  interface Props {
    style: Exclude<VisualizerStyle, "off">;
    cover: string | null;
    /** Behind words it holds back. */
    faint: boolean;
    /** What the ring goes around: the cover, or without one the middle of the stage. */
    sleeve: HTMLElement | null;
    stage: HTMLElement;
    /** What the bars stand on. */
    deck: HTMLElement;
  }
  const { style, cover, faint, sleeve, stage, deck }: Props = $props();

  /** About 30 pictures a second, as on the TV. */
  const FRAME_MS = 30;
  /** For how long it is drawn after a change, as the cover takes a moment to find its place. */
  const SETTLE_MS = 700;
  /** Where the lights sit, as parts of the window's width and height. */
  const SPOTS = [[0.24, 0.56], [0.73, 0.3], [0.65, 0.85]] as const;

  const levels = new Levels();
  let canvas: HTMLCanvasElement;
  let colors = $state.raw<readonly Color[]>(glowColors(PLAIN[0]));
  let next = 0, last = 0, settled = 0, drift = 0;

  function bars(context: CanvasRenderingContext2D, height: number) {
    const area = deck.getBoundingClientRect(), each = area.width / BANDS, thick = each * 0.62, tallest = height * 0.2;
    context.fillStyle = `rgba(255,255,255,${faint ? 0.22 : 0.45})`;
    context.beginPath();
    levels.shown.forEach((level, band) => {
      const tall = 4 + level * tallest;
      context.roundRect(area.left + band * each + (each - thick) / 2, area.top - 6 - tall, thick, tall, Math.min(4, thick / 2));
    });
    context.fill();
  }

  /** The same on both sides. */
  function ring(context: CanvasRenderingContext2D) {
    const area = (sleeve ?? stage).getBoundingClientRect(), x = area.left + area.width / 2, y = area.top + area.height / 2;
    const inner = sleeve ? area.width / 2 + 10 : area.height * 0.28, reach = inner * 0.3;
    context.strokeStyle = `rgba(255,255,255,${sleeve ? 0.75 : 0.22})`;
    context.lineWidth = 3;
    context.lineCap = "round";
    context.beginPath();
    for (let n = 0; n < BANDS * 2; n++) {
      const outer = inner + 3 + levels.shown[n < BANDS ? n : BANDS * 2 - 1 - n]! * reach;
      const turn = (n / BANDS) * Math.PI - Math.PI / 2, across = Math.cos(turn), down = Math.sin(turn);
      context.moveTo(x + across * inner, y + down * inner);
      context.lineTo(x + across * outer, y + down * outer);
    }
    context.stroke();
  }

  /** Drifts slowly and swells with the bass. */
  function glow(context: CanvasRenderingContext2D, width: number, height: number) {
    // The TV app's sizes are for a screen 540 high.
    const scale = height / 540;
    SPOTS.forEach(([across, down], n) => {
      const x = width * across + Math.sin(drift * 0.4 + n * 2) * 70 * scale, y = height * down + Math.cos(drift * 0.3 + n) * 50 * scale;
      const radius = (210 + levels.bass * 170 + levels.shown[(n * BANDS) / SPOTS.length]! * 60) * scale;
      const rgb = colors[n % colors.length]!.map(Math.round).join(), light = context.createRadialGradient(x, y, 0, x, y, radius);
      light.addColorStop(0, `rgba(${rgb},${0.3 + levels.bass * 0.5})`);
      light.addColorStop(1, `rgba(${rgb},0)`);
      context.fillStyle = light;
      context.fillRect(0, 0, width, height);
    });
  }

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
    if (style === "glow") glow(context, width, height);
    else if (style === "ring") ring(context);
    else bars(context, height);
  }

  /** Browsers stop calling this while the tab is hidden, so it costs nothing then. */
  function step(now: number) {
    if (now - last < FRAME_MS) {
      next = requestAnimationFrame(step);
      return;
    }
    if (playback.playing) drift += Math.min(0.1, (now - last) / 1000);
    last = now;
    const moving = levels.step(playback.playing ? playback.analyser : null);
    draw();
    next = moving || playback.playing || now < settled ? requestAnimationFrame(step) : 0;
  }

  function wake() {
    settled = performance.now() + SETTLE_MS;
    next ||= requestAnimationFrame(step);
  }

  $effect(() => () => cancelAnimationFrame(next));
  $effect(() => {
    void [style, faint, sleeve, colors];
    // Playing means that there has been a click, which browsers want first.
    if (playback.playing) void playback.listen();
    wake();
  });
  $effect(() => {
    const wanted = cover;
    void (wanted ? colorsOf(wanted) : Promise.resolve(PLAIN)).then(([main]) => {
      if (wanted === cover) colors = glowColors(main);
    });
  });
</script>

<svelte:window onresize={wake} />
<canvas bind:this={canvas} aria-hidden="true"></canvas>

<style>
  canvas { position: absolute; inset: 0; z-index: -1; width: 100%; height: 100%; pointer-events: none; }
</style>
