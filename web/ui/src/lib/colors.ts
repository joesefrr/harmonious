/** The colours of the page, taken from a cover. */
export type Color = readonly [number, number, number];
/** From the brightest to the deepest. */
export type Palette = readonly [Color, Color, Color];

/** For before there is a cover, and for music without one. */
export const PLAIN: Palette = [[96, 74, 168], [44, 62, 138], [22, 18, 52]];

/** The ready-made backgrounds. */
export const SCENES = {
  aurora: ["#7b4dff", "#2fb7ff", "#ff4d8d"],
  sea: ["#22b8b0", "#2569d8", "#123a70"],
  ember: ["#ff7a45", "#c7304f", "#54206b"],
  night: ["#2a2d44", "#1a1c2c", "#10111c"],
} as const;

const HUES = 12;

/** How bright a colour looks, from 0 to 1. */
export const lightness = ([r, g, b]: Color) => (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;

/** White text sits straight on these colours, so none may be lighter than it can stand out from. */
export function dim(color: Color): Color {
  const scale = Math.min(1, 0.36 / Math.max(lightness(color), 0.001));
  return [color[0] * scale, color[1] * scale, color[2] * scale];
}

/** Such as "#8fd0ff". */
export const isHex = (text: unknown): text is string => typeof text === "string" && /^#[0-9a-f]{6}$/i.test(text);

export const fromHex = (hex: string): Color => [parseInt(hex.slice(1, 3), 16), parseInt(hex.slice(3, 5), 16), parseInt(hex.slice(5, 7), 16)];

export const css = (color: Color) => `rgb(${color.map(value => Math.round(value)).join()})`;

/** The accent is used for words too, so a dark colour is made lighter until it can be read. */
export function readable(color: Color): Color {
  let [r, g, b] = color;
  const lift = (value: number) => Math.min(255, value + (255 - value) * 0.1 + 1);
  while (lightness([r, g, b]) < 0.68) [r, g, b] = [lift(r), lift(g), lift(b)];
  return [r, g, b];
}

/** The colours of a chosen background, dark enough for white text; null if they come from the cover. */
export function paletteFor(background: string): Palette | null {
  if (isHex(background)) {
    const [r, g, b] = fromHex(background);
    return [dim([r, g, b]), dim([r * 0.7, g * 0.7, b * 0.7]), dim([r * 0.35, g * 0.35, b * 0.35])];
  }
  if (!Object.hasOwn(SCENES, background)) return null;
  const [bright, middle, deep] = SCENES[background as keyof typeof SCENES];
  return [dim(fromHex(bright)), dim(fromHex(middle)), dim(fromHex(deep))];
}

/** Picks from the red, green, blue and alpha of each pixel, as a canvas gives them. */
export function paletteOf(pixels: ArrayLike<number>): Palette {
  // One group for each hue, and the last for greys. Colourful pixels count for more.
  const groups = Array.from({ length: HUES + 1 }, (_, hue) => ({ hue, r: 0, g: 0, b: 0, weight: 0 }));
  const all = { r: 0, g: 0, b: 0, weight: 0 };
  for (let at = 0; at + 3 < pixels.length; at += 4) {
    const r = pixels[at]!, g = pixels[at + 1]!, b = pixels[at + 2]!;
    const most = Math.max(r, g, b), range = most - Math.min(r, g, b), chroma = range / 255;
    const weight = 0.02 + chroma * chroma;
    let hue = HUES;
    if (chroma > 0.08) {
      const turn = most === r ? (g - b) / range : most === g ? 2 + (b - r) / range : 4 + (r - g) / range;
      hue = Math.floor((((turn + 6) % 6) / 6) * HUES) % HUES;
    }
    for (const sum of [groups[hue]!, all]) {
      sum.r += r * weight;
      sum.g += g * weight;
      sum.b += b * weight;
      sum.weight += weight;
    }
  }
  if (!all.weight) return PLAIN;
  const average = ({ r, g, b, weight }: typeof all, scale = 1): Color =>
    [(r / weight) * scale, (g / weight) * scale, (b / weight) * scale];
  groups.sort((a, b) => b.weight - a.weight);
  const main = groups[0]!;
  const apart = (a: number, b: number) => Math.min(Math.abs(a - b), HUES - Math.abs(a - b));
  const second = groups.find(group =>
    group !== main && group.weight > main.weight * 0.15 && (group.hue === HUES || main.hue === HUES || apart(group.hue, main.hue) > 1));
  return [dim(average(main)), dim(second ? average(second) : average(main, 0.6)), dim(average(all, 0.45))];
}

const known = new Map<string, Promise<Palette>>();

export function colorsOf(cover: string): Promise<Palette> {
  let colors = known.get(cover);
  if (!colors) {
    colors = read(cover).catch(() => {
      known.delete(cover);
      return PLAIN;
    });
    known.set(cover, colors);
  }
  return colors;
}

async function read(cover: string): Promise<Palette> {
  const image = new Image();
  image.src = `${cover}&width=96`;
  await image.decode();
  const canvas = document.createElement("canvas");
  canvas.width = canvas.height = 32;
  const context = canvas.getContext("2d", { willReadFrequently: true })!;
  context.drawImage(image, 0, 0, 32, 32);
  return paletteOf(context.getImageData(0, 0, 32, 32).data);
}

/** A colour of its own for each name, always the same one. */
export function gradientFor(name: string): string {
  let hash = 7;
  for (const letter of name) hash = (hash * 31 + letter.codePointAt(0)!) % 9973;
  const hue = hash % 360;
  return `linear-gradient(140deg, hsl(${hue} 55% 36%), hsl(${(hue + 40) % 360} 60% 26%))`;
}
