/** What the visualizer draws, moved on step by step as in the TV app's Visualizer.kt. */
import { dim, type Color } from "./colors";
import { SIZE, Spectrum } from "./spectrum";

/** How many bars there are unless someone chose otherwise. */
export const BANDS = 48;
/** Which part of the bands is below about 150 Hz. */
const BASS_PART = 11 / 48;

/** Where the sound comes from: the browser's analyser. */
export interface Ear {
  getFloatTimeDomainData(window: Float32Array<ArrayBuffer>): void;
  readonly context: { readonly sampleRate: number };
}

export class Levels {
  /** How high each band stands, from 0 to 1, bass first. */
  readonly shown: Float32Array;
  /** From 0 to 1. */
  bass = 0;
  #spectrum: Spectrum;
  #window = new Float32Array(SIZE);
  #heard: Float32Array;

  constructor(readonly bands = BANDS) {
    this.shown = new Float32Array(bands);
    this.#heard = new Float32Array(bands);
    this.#spectrum = new Spectrum(bands);
  }

  /**
   * Moves on towards what is heard, or towards silence without an `ear`. False once at rest. How far
   * it swings is multiplied by `sensitivity`.
   */
  step(ear: Ear | null, sensitivity = 1): boolean {
    const heard = this.#heard, { shown } = this;
    if (ear) {
      ear.getFloatTimeDomainData(this.#window);
      this.#spectrum.analyze(this.#window, ear.context.sampleRate, heard);
      if (sensitivity !== 1) for (let i = 0; i < heard.length; i++) heard[i] = Math.min(1, heard[i]! * sensitivity);
    } else heard.fill(0);
    let moving = false;
    // Quick to rise with a beat and slow to fall back, so that it reads as movement and not flicker.
    for (let i = 0; i < shown.length; i++) {
      shown[i]! += (heard[i]! - shown[i]!) * (heard[i]! > shown[i]! ? 0.7 : 0.22);
      if (shown[i]! > 0.005) moving = true;
      else shown[i] = 0;
    }
    const bass = Math.max(1, Math.round(shown.length * BASS_PART));
    const low = heard.subarray(0, bass).reduce((sum, level) => sum + level, 0) / bass;
    // Raised to a power so that the beat stands out from the steady part.
    this.bass += (low ** 3 - this.bass) * 0.5;
    if (this.bass > 0.005) moving = true;
    else this.bass = 0;
    return moving;
  }
}

/** Bright colours for the glow in the hue of a cover's colour, but dark enough for white text. */
export function glowColors([r, g, b]: Color): Color[] {
  const most = Math.max(r, g, b), range = most - Math.min(r, g, b);
  const turn = !range ? 0 : most === r ? (g - b) / range : most === g ? 2 + (b - r) / range : 4 + (r - g) / range;
  const own = most ? range / most : 0;
  // A grey cover has no hue to speak of; keep its light white rather than inventing one.
  const saturation = own < 0.15 ? own : Math.max(own, 0.65);
  return [0, 28, -45].map(more => {
    const hue = (turn * 60 + more + 360) % 360;
    const part = (n: number) => {
      const k = (n + hue / 60) % 6;
      return 255 * (1 - saturation * Math.max(0, Math.min(k, 4 - k, 1)));
    };
    return dim([part(5), part(3), part(1)]);
  });
}
