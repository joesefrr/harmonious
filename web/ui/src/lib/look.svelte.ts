/**
 * How things look. W5 lets each person change all of this; until then only the library's layout can
 * be. Sizes and colours that CSS needs are variables in app.css.
 */
import { bestLevel } from "./glass";

const LAYOUT = "harmonious.library";

function remembered(): "list" | "grid" {
  try {
    return localStorage.getItem(LAYOUT) === "grid" ? "grid" : "list";
  } catch {
    return "list";
  }
}

class Look {
  glass = $state(bestLevel());
  /** From 0 to 100. */
  frost = $state(10);
  library = $state(remembered());
  /** The rows of the home page, in order. */
  rows = $state.raw<readonly HomeRowName[]>(["played", "rediscover", "released"]);

  setLibrary(layout: "list" | "grid") {
    this.library = layout;
    try {
      localStorage.setItem(LAYOUT, layout);
    } catch {
      // Private windows may refuse; then it lasts as long as the page.
    }
  }
}

export type HomeRowName = "played" | "rediscover" | "released";

export const look = new Look();
