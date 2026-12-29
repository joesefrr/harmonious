/**
 * How things look right now: what was chosen in the settings, fitted to this browser. Sizes and
 * colours that CSS needs are variables in app.css, which Apply.svelte sets.
 */
import { MediaQuery } from "svelte/reactivity";
import type { Color } from "./colors";
import { bestLevel, glass, type Level } from "./glass";
import { PARTS, type Part } from "./preferences";
import { recall, remember } from "./remember";
import { settings } from "./settings.svelte";
import { nextStyle } from "./spectrum";

const LEVELS: readonly Level[] = ["liquid", "soft", "solid"];
const calm = new MediaQuery("prefers-reduced-motion: reduce");

class Look {
  /** Kept in this browser, as it depends on what the device can do. */
  glass = $state(LEVELS.find(level => level === recall("glass")) ?? bestLevel());
  /** The part of the player that phones show. */
  part = $state<Part>("cover");
  /** For the current song, lyric and seek bar; always light enough to read. */
  accent = $state.raw<Color>([255, 255, 255]);

  /** Whether things should keep still. */
  get calm() { return calm.current || settings.now.motion === "less"; }

  /** Makes an element a pane of glass: `{@attach look.pane}`. */
  get pane() {
    // The bend at the edges is worked out for the roundness of the corners.
    void settings.now.round;
    return glass(this.glass, settings.now.frost);
  }

  /** Brings back what suits this browser best. */
  resetGlass() { this.setGlass(bestLevel()); }

  setGlass(level: Level) {
    this.glass = level;
    remember("glass", level);
  }

  togglePart(part: Part) {
    const { parts } = settings.now;
    settings.set("parts", PARTS.filter(name => parts.includes(name) !== (name === part)));
  }

  nextVisualizer() { settings.set("visualizer", nextStyle(settings.now.visualizer)); }
}

export const look = new Look();
