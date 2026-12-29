/** How the visualizer looks, in the player and in the small preview of the settings. */
import type { Color } from "./colors";
import type { Levels } from "./levels";

const rgba = (color: Color, strength: number) => `rgba(${color.map(value => Math.round(value)).join()},${strength})`;

/** `bottom` is where the bars stand. */
export function drawBars(context: CanvasRenderingContext2D, { shown }: Levels, area: { left: number; width: number; bottom: number; tallest: number }, ink: Color, strength: number) {
  const each = area.width / shown.length, thick = each * 0.62;
  context.fillStyle = rgba(ink, strength);
  context.beginPath();
  shown.forEach((level, band) => {
    const tall = 4 + level * area.tallest;
    context.roundRect(area.left + band * each + (each - thick) / 2, area.bottom - tall, thick, tall, Math.min(4, thick / 2));
  });
  context.fill();
}

/** The same on both sides. */
export function drawRing(context: CanvasRenderingContext2D, { shown }: Levels, { x, y, inner }: { x: number; y: number; inner: number }, ink: Color, strength: number) {
  const bands = shown.length, reach = inner * 0.3;
  context.strokeStyle = rgba(ink, strength);
  // Many lines have to be thinner, to stay apart.
  context.lineWidth = Math.min(3, (inner * Math.PI) / bands / 2);
  context.lineCap = "round";
  context.beginPath();
  for (let n = 0; n < bands * 2; n++) {
    const outer = inner + 3 + shown[n < bands ? n : bands * 2 - 1 - n]! * reach;
    const turn = (n / bands) * Math.PI - Math.PI / 2, across = Math.cos(turn), down = Math.sin(turn);
    context.moveTo(x + across * inner, y + down * inner);
    context.lineTo(x + across * outer, y + down * outer);
  }
  context.stroke();
}

/** Where the lights sit, as parts of the width and height. */
const SPOTS = [[0.24, 0.56], [0.73, 0.3], [0.65, 0.85]] as const;

/** Drifts slowly and swells with the bass. */
export function drawGlow(context: CanvasRenderingContext2D, { shown, bass }: Levels, width: number, height: number, drift: number, colors: readonly Color[]) {
  // The TV app's sizes are for a screen 540 high.
  const scale = height / 540;
  SPOTS.forEach(([across, down], n) => {
    const x = width * across + Math.sin(drift * 0.4 + n * 2) * 70 * scale, y = height * down + Math.cos(drift * 0.3 + n) * 50 * scale;
    const level = shown[Math.floor((n * shown.length) / SPOTS.length)]!;
    const radius = (210 + bass * 170 + level * 60) * scale;
    const color = colors[n % colors.length]!, light = context.createRadialGradient(x, y, 0, x, y, radius);
    light.addColorStop(0, rgba(color, 0.3 + bass * 0.5));
    light.addColorStop(1, rgba(color, 0));
    context.fillStyle = light;
    context.fillRect(0, 0, width, height);
  });
}
