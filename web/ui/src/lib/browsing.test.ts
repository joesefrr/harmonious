import { describe, expect, it } from "vitest";
import { neighbour, type Box } from "./arrows";
import { lightness, paletteOf, PLAIN } from "./colors";
import { clock, coverUrl, detailOf, duration, plural } from "./text";
import type { LibraryItem } from "./types";
import { viewOf } from "./views";

const ID = "0123456789abcdef0123456789abcdef";

describe("addresses", () => {
  it("lead to pages", () => {
    expect(viewOf("/")).toEqual({ page: "home" });
    expect(viewOf("/library")).toEqual({ page: "library", tab: "albums" });
    expect(viewOf("/library/songs")).toEqual({ page: "library", tab: "songs" });
    expect(viewOf(`/album/${ID}`)).toEqual({ page: "detail", kind: "album", id: ID });
    expect(viewOf("/search")).toEqual({ page: "search" });
    expect(viewOf("/player")).toEqual({ page: "player" });
    expect(viewOf("/settings")).toEqual({ page: "settings", section: "account" });
    expect(viewOf("/settings/look")).toEqual({ page: "settings", section: "look" });
  });
  it("that mean nothing are said to be missing", () => {
    for (const path of ["/nothing", "/library/nothing", "/album", "/album/1", `/album/${ID}/more`, "/search/more", "/settings/nothing"]) {
      expect(viewOf(path)).toEqual({ page: "missing" });
    }
  });
});

describe("arrow keys", () => {
  // Two rows of three, and a wider item below.
  const box = (left: number, top: number, width = 100): Box => ({ left, top, width, height: 100 });
  const boxes = [box(0, 0), box(120, 0), box(240, 0), box(0, 120), box(120, 120), box(240, 120), box(0, 240, 340)];

  it("move to the neighbour", () => {
    expect(neighbour(boxes[1]!, boxes, "ArrowLeft")).toBe(0);
    expect(neighbour(boxes[1]!, boxes, "ArrowRight")).toBe(2);
    expect(neighbour(boxes[1]!, boxes, "ArrowDown")).toBe(4);
    expect(neighbour(boxes[5]!, boxes, "ArrowUp")).toBe(2);
    expect(neighbour(boxes[3]!, boxes, "ArrowDown")).toBe(6);
  });
  it("stop at the edges", () => {
    expect(neighbour(boxes[2]!, boxes, "ArrowRight")).toBe(-1);
    expect(neighbour(boxes[0]!, boxes, "ArrowUp")).toBe(-1);
  });
});

describe("the colours of a cover", () => {
  const cover = (...colors: [number, number, number][]) => colors.flatMap(color => [...color, 255]);

  it("are its colourful ones", () => {
    const [main, second] = paletteOf(cover([200, 20, 20], [200, 20, 20], [20, 20, 200], [128, 128, 128], [128, 128, 128]));
    expect(main[0]).toBeGreaterThan(main[2] * 3);
    expect(second[2]).toBeGreaterThan(second[0] * 3);
  });
  it("are dark enough for white text", () => {
    for (const color of paletteOf(cover([255, 255, 255], [255, 255, 0], [250, 250, 240]))) {
      expect(lightness(color)).toBeLessThanOrEqual(0.361);
    }
  });
  it("are plain without a picture", () => {
    expect(paletteOf([])).toBe(PLAIN);
  });
});

describe("words", () => {
  it("say how long something is", () => {
    expect([0, 65.9, 3723].map(clock)).toEqual(["0:00", "1:05", "1:02:03"]);
    expect([47 * 60, 125 * 60].map(duration)).toEqual(["47 min", "2 hr 5 min"]);
  });
  it("describe an item", () => {
    const item: LibraryItem = {
      id: ID, kind: "album", name: "First", by: "Ann", artistId: null, year: 1998, genre: null, cover: null, count: 1, favorite: false, song: null,
    };
    expect(detailOf(item)).toBe("Ann · 1998");
    expect(detailOf({ ...item, year: null })).toBe("Ann");
    expect(detailOf({ ...item, kind: "playlist" })).toBe("1 song");
    expect(plural(2, "album")).toBe("2 albums");
  });
  it("ask for covers in a few sizes", () => {
    expect(coverUrl("/api/covers/a?tag=t", 48, 1)).toBe("/api/covers/a?tag=t&width=96");
    expect(coverUrl("/api/covers/a?tag=t", 240, 2)).toBe("/api/covers/a?tag=t&width=480");
    expect(coverUrl("/api/covers/a?tag=t", 900, 3)).toBe("/api/covers/a?tag=t&width=1280");
  });
});
