/**
 * Where sound leaves the page when it goes through Web Audio: past the visualizer's analyser, and then
 * through the volume, so that turning the music down doesn't flatten the visualizer.
 */
import { SIZE } from "./spectrum";

export class Output {
  readonly context = new AudioContext();
  /** What is to be heard is connected to this. */
  readonly input = this.context.createGain();
  readonly analyser = this.context.createAnalyser();
  #volume = this.context.createGain();
  #routed = new Set<HTMLAudioElement>();

  constructor(volume: number) {
    this.analyser.fftSize = SIZE;
    this.input.connect(this.analyser);
    this.input.connect(this.#volume).connect(this.context.destination);
    this.#volume.gain.value = volume;
  }

  setVolume(volume: number) { this.#volume.gain.value = volume; }

  /** Sends an element's sound this way from now on. Browsers can't undo that. */
  route(audio: HTMLAudioElement) {
    if (this.#routed.has(audio)) return;
    this.context.createMediaElementSource(audio).connect(this.input);
    this.#routed.add(audio);
  }

  has(audio: HTMLAudioElement) { return this.#routed.has(audio); }
}
