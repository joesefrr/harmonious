import { describe, expect, it } from "vitest";
import { lightness } from "./colors";
import { dropPlace, shiftOf } from "./dragging";
import { BANDS, glowColors, Levels, type Ear } from "./levels";
import { rowsOf } from "./pagedList.svelte";
import { Selection } from "./selection.svelte";
import type { LibraryItem } from "./types";

describe("dragging in the queue", () => {
  it("changes place halfway over a neighbour, and stays in the queue", () => {
    expect([0, 24, 26, 130, -26, -900, 900].map(moved => dropPlace(3, moved, 50, 6))).toEqual([3, 3, 4, 5, 2, 0, 5]);
  });
  it("makes the songs in between step aside", () => {
    const rows = [0, 1, 2, 3, 4];
    expect(rows.map(row => shiftOf(row, 1, 3))).toEqual([0, 0, -1, -1, 0]);
    expect(rows.map(row => shiftOf(row, 3, 1))).toEqual([0, 1, 1, 0, 0]);
    expect(rows.map(row => shiftOf(row, 2, 2)).every(shift => shift === 0)).toBe(true);
  });
});

describe("the levels of the visualizer", () => {
  const tone = (hz: number): Ear => ({
    context: { sampleRate: 44_100 },
    getFloatTimeDomainData: window => window.forEach((_, i) => { window[i] = 0.5 * Math.sin((2 * Math.PI * hz * i) / 44_100); }),
  });

  it("rise with the music, and come to rest without it", () => {
    const levels = new Levels();
    expect(levels.step(null)).toBe(false);
    for (let n = 0; n < 5; n++) expect(levels.step(tone(80))).toBe(true);
    expect(levels.shown).toHaveLength(BANDS);
    expect(Math.max(...levels.shown)).toBeGreaterThan(0.5);
    expect(levels.bass).toBeGreaterThan(0);
    let steps = 0;
    while (levels.step(null) && steps < 100) steps++;
    expect(steps).toBeLessThan(40);
    expect(levels.shown.every(level => level === 0)).toBe(true);
  });
  it("come in any number, and swing as far as wanted", () => {
    const few = new Levels(16), calm = new Levels(16);
    for (let n = 0; n < 5; n++) {
      few.step(tone(80));
      calm.step(tone(80), 0.5);
    }
    expect(few.shown).toHaveLength(16);
    expect(few.bass).toBeGreaterThan(0);
    expect(Math.max(...calm.shown)).toBeLessThan(Math.max(...few.shown));
  });
  it("glow in the cover's colours, dark enough for white text", () => {
    const [main] = glowColors([90, 20, 20]);
    expect(main![0]).toBeGreaterThan(main![2] * 2);
    for (const color of [...glowColors([255, 255, 0]), ...glowColors([200, 200, 200])]) expect(lightness(color)).toBeLessThanOrEqual(0.361);
  });
});

describe("selecting songs", () => {
  const item = (id: string, kind: "song" | "album" = "song"): LibraryItem => ({
    id, kind, name: id, by: "", artistId: null, year: null, genre: null, cover: null, count: null, favorite: false,
    song: kind === "song" ? { id, title: id, artist: "", album: "", albumId: null, cover: null, seconds: 1, direct: true, kbps: null, trackGain: null, albumGain: null } : null,
  });
  const list = rowsOf([item("a"), item("b"), item("x", "album"), item("c"), item("a")]);
  const chosen = (selection: Selection) => selection.items.map(({ id }) => id).join("");

  it("adds and takes away, in the order of the list", async () => {
    const selection = new Selection();
    for (const index of [3, 0, 4, 1, 0]) await selection.choose(list, index);
    // The same song twice in a list is two songs to choose from.
    expect(chosen(selection)).toBe("bca");
    expect([selection.has(list, 4), selection.has(list, 0)]).toEqual([true, false]);
  });
  it("adds everything up to a song", async () => {
    const selection = new Selection();
    await selection.choose(list, 4);
    await selection.choose(list, 1, true);
    expect(chosen(selection)).toBe("bca");
  });
  it("starts over in another list", async () => {
    const selection = new Selection();
    await selection.choose(list, 0);
    await selection.choose(rowsOf([item("z")]), 0);
    expect(chosen(selection)).toBe("z");
  });
});
