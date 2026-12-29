/**
 * How things look. W5 lets each person change all of this; until then only the library's layout,
 * the parts of the player and the visualizer can be. Sizes and colours that CSS needs are variables in app.css.
 */
import { bestLevel } from "./glass";
import { recall, remember } from "./remember";
import { nextStyle, styleNamed } from "./spectrum";

/** What the player shows beside its controls. */
export const PARTS = ["cover", "lyrics", "queue"] as const;
export type Part = (typeof PARTS)[number];

function rememberedParts(): readonly Part[] {
  const names = recall("parts")?.split(",");
  return names ? PARTS.filter(part => names.includes(part)) : PARTS;
}

class Look {
  glass = $state(bestLevel());
  /** From 0 to 100. */
  frost = $state(10);
  library = $state<"list" | "grid">(recall("library") === "grid" ? "grid" : "list");
  /** Those the player shows where there is room for several. */
  parts = $state.raw(rememberedParts());
  /** The one it shows on phones. */
  part = $state<Part>("cover");
  visualizer = $state(styleNamed(recall("visualizer")));
  /** The rows of the home page, in order. */
  rows = $state.raw<readonly HomeRowName[]>(["played", "rediscover", "released"]);

  setLibrary(layout: "list" | "grid") {
    this.library = layout;
    remember("library", layout);
  }

  togglePart(part: Part) {
    this.parts = PARTS.filter(name => this.parts.includes(name) !== (name === part));
    remember("parts", this.parts.join());
  }

  nextVisualizer() {
    this.visualizer = nextStyle(this.visualizer);
    remember("visualizer", this.visualizer);
  }
}

export type HomeRowName = "played" | "rediscover" | "released";

export const look = new Look();
