/** Below this a sample counts as silence. */
const SILENCE = 0.0005;

/** Finds silences between sounds, by looking at every sample played. */
export class GapMeter {
  #heard = false;
  #run = 0;
  #now = 0;
  /** Finished silences: when each ended and how long it was, in samples. */
  #gaps: { end: number; length: number }[] = [];

  feed(samples: Float32Array) {
    for (const sample of samples) {
      this.#now++;
      if (Math.abs(sample) < SILENCE) {
        this.#run++;
        continue;
      }
      // Waves cross zero all the time, so a few quiet samples in a row are not a gap.
      if (this.#heard && this.#run > 4) this.#gaps.push({ end: this.#now, length: this.#run });
      this.#heard = true;
      this.#run = 0;
    }
    if (this.#gaps.length > 5000) this.#gaps.splice(0, 2500);
  }

  /** The longest silence that ended, or is still going on, within the last `samples`. */
  longest(samples: number): number {
    const recent = this.#gaps.filter(gap => gap.end > this.#now - samples).map(gap => gap.length);
    return Math.max(0, this.#heard && this.#run > 4 ? this.#run : 0, ...recent);
  }
}
