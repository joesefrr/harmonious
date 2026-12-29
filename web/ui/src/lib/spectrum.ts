/**
 * What moves the visualizer, ported from Spectrum.kt so that it moves the same way. The TV app also
 * keeps a history of samples, to match what is heard; here the browser's analyser does that.
 */

/** The button in the player steps through these in order. */
export const visualizerStyles = ["off", "bars", "ring", "glow"] as const;
export type VisualizerStyle = (typeof visualizerStyles)[number];

export const nextStyle = (style: VisualizerStyle): VisualizerStyle =>
  visualizerStyles[(visualizerStyles.indexOf(style) + 1) % visualizerStyles.length]!;

/** The remembered style, or off if it isn't one we know. */
export const styleNamed = (name: string | null): VisualizerStyle => visualizerStyles.find(style => style === name) ?? "off";

/** How many samples are looked at together. */
export const SIZE = 2048;
const LOWEST = 40;
const HIGHEST = 14_000;
const TILT = 3;
const TILT_FROM = 200;
const FLOOR = -54;
const CEILING = -6;

const hann = Float32Array.from({ length: SIZE }, (_, i) => 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / (SIZE - 1)));
const cosines = Float32Array.from({ length: SIZE / 2 }, (_, i) => Math.cos((2 * Math.PI * i) / SIZE));
const sines = Float32Array.from({ length: SIZE / 2 }, (_, i) => -Math.sin((2 * Math.PI * i) / SIZE));

/** Turns a stretch of sound into how loud each of `bands` frequency ranges is, from 0 to 1. */
export class Spectrum {
  private real = new Float32Array(SIZE);
  private imaginary = new Float32Array(SIZE);
  private strength = new Float32Array(SIZE / 2);

  constructor(readonly bands: number) {}

  /** `window` holds SIZE samples between -1 and 1; `out` gets a level for each band, bass first. */
  analyze(window: Float32Array, rate: number, out: Float32Array): void {
    const { real, imaginary, strength } = this;
    for (let i = 0; i < SIZE; i++) real[i] = window[i]! * hann[i]!;
    imaginary.fill(0);
    this.transform();
    // Scaled so that a full-volume tone comes to 1.
    for (let i = 0; i < strength.length; i++) strength[i] = (Math.hypot(real[i]!, imaginary[i]!) * 4) / SIZE;

    const binHz = rate / SIZE;
    for (let band = 0; band < this.bands; band++) {
      const low = this.edge(band), high = this.edge(band + 1), middle = Math.sqrt(low * high);
      // The lowest bands are narrower than the transform can tell apart, so read between two bins.
      const at = Math.min(Math.max(middle / binHz, 0), SIZE / 2 - 2), below = Math.floor(at);
      let peak = strength[below]! + (strength[below + 1]! - strength[below]!) * (at - below);
      for (let bin = Math.floor(low / binHz) + 1; bin < strength.length && bin * binHz < high; bin++) {
        peak = Math.max(peak, strength[bin]!);
      }
      // Music is weaker the higher it goes; lift the top so that it moves too.
      const decibels = 20 * Math.log10(Math.max(peak, 1e-6)) + TILT * Math.max(0, Math.log2(middle / TILT_FROM));
      out[band] = Math.min(Math.max((decibels - FLOOR) / (CEILING - FLOOR), 0), 1);
    }
  }

  /** Bands cover equal steps of pitch rather than of frequency, as hearing does. */
  private edge(band: number): number {
    return LOWEST * (HIGHEST / LOWEST) ** (band / this.bands);
  }

  /** A fast Fourier transform of `real` and `imaginary`, in place. */
  private transform(): void {
    const { real, imaginary } = this;
    for (let i = 1, j = 0; i < SIZE; i++) {
      let bit = SIZE >> 1;
      for (; j & bit; bit >>= 1) j ^= bit;
      j |= bit;
      if (i < j) {
        [real[i], real[j]] = [real[j]!, real[i]!];
        [imaginary[i], imaginary[j]] = [imaginary[j]!, imaginary[i]!];
      }
    }
    for (let half = 1; half < SIZE; half *= 2) {
      const step = SIZE / (half * 2);
      for (let start = 0; start < SIZE; start += half * 2) {
        for (let k = 0; k < half; k++) {
          const a = start + k, b = a + half, cosine = cosines[k * step]!, sine = sines[k * step]!;
          const turnedReal = real[b]! * cosine - imaginary[b]! * sine;
          const turnedImaginary = real[b]! * sine + imaginary[b]! * cosine;
          real[b] = real[a]! - turnedReal;
          imaginary[b] = imaginary[a]! - turnedImaginary;
          real[a]! += turnedReal;
          imaginary[a]! += turnedImaginary;
        }
      }
    }
  }
}
