<!-- The visualizer in small, moved by an invented beat. -->
<script lang="ts">
  import { scene } from "../../lib/backdrop.svelte";
  import { colorsOf, PLAIN, readable, type Color } from "../../lib/colors";
  import { drawBars, drawGlow, drawRing } from "../../lib/drawing";
  import { glowColors, Levels, type Ear } from "../../lib/levels";
  import { look } from "../../lib/look.svelte";
  import { settings } from "../../lib/settings.svelte";
  import type { VisualizerStyle } from "../../lib/spectrum";

  const { style }: { style: Exclude<VisualizerStyle, "off"> } = $props();

  const FRAME_MS = 30, RATE = 44_100;
  /** Notes to hear at once, from bass to treble. */
  const NOTES = [55, 110, 220, 330, 523, 880, 1500, 2600, 4500, 7800];

  const { ink } = $derived(settings.now);
  let canvas: HTMLCanvasElement;
  let main = $state.raw<Color>(PLAIN[0]);
  let time = 0;

  const ear: Ear = {
    context: { sampleRate: RATE },
    getFloatTimeDomainData(window) {
      // Two beats a second, and each note comes and goes at a pace of its own.
      const beat = Math.exp(-((time * 2) % 1) * 4);
      const loud = NOTES.map((_, n) => (n < 2 ? 0.35 * beat : (0.12 * (1 + Math.sin(time * (1.1 + n * 0.37) + n))) / (1 + n * 0.25)));
      for (let i = 0; i < window.length; i++) {
        let sum = 0;
        for (let n = 0; n < NOTES.length; n++) sum += loud[n]! * Math.sin((2 * Math.PI * NOTES[n]! * i) / RATE);
        window[i] = sum;
      }
    },
  };

  function draw(levels: Levels) {
    const width = canvas.clientWidth, height = canvas.clientHeight, sharp = Math.min(devicePixelRatio, 2), context = canvas.getContext("2d")!;
    if (canvas.width !== Math.round(width * sharp) || canvas.height !== Math.round(height * sharp)) {
      canvas.width = Math.round(width * sharp);
      canvas.height = Math.round(height * sharp);
    }
    context.setTransform(sharp, 0, 0, sharp, 0, 0);
    context.clearRect(0, 0, width, height);
    const line: Color = ink === "accent" ? look.accent : ink === "cover" ? readable(main) : [255, 255, 255];
    if (style === "glow") drawGlow(context, levels, width, height, time, glowColors(ink === "accent" ? look.accent : main));
    else if (style === "ring") drawRing(context, levels, { x: width / 2, y: height / 2, inner: height * 0.32 }, line, 0.75);
    else drawBars(context, levels, { left: 22, width: width - 44, bottom: height - 18, tallest: height * 0.7 }, line, 0.6);
  }

  $effect(() => {
    const levels = new Levels(settings.now.bands);
    let last = 0, next = requestAnimationFrame(function step(now) {
      if (now - last >= FRAME_MS) {
        time += Math.min(0.1, (now - last) / 1000);
        last = now;
        levels.step(ear, settings.now.sensitivity / 100);
        draw(levels);
      }
      next = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(next);
  });

  $effect(() => {
    const { shown } = scene;
    let late = false;
    void (shown ? colorsOf(shown) : Promise.resolve(PLAIN)).then(([color]) => { if (!late) main = color; });
    return () => { late = true; };
  });
</script>

<canvas bind:this={canvas} aria-hidden="true"></canvas>

<style>
  canvas { display: block; width: 100%; height: 190px; margin: 16px 0; border-radius: calc(20px * var(--round)); background: rgba(8,6,16,.4); }
</style>
