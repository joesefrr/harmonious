/** The TV app's tests for the logic that was carried over from it. */
import { describe, expect, it } from "vitest";
import { firstIndexAtOrAfter, letterOf } from "./alphaIndex";
import { isSynced, lineAt } from "./lyrics";
import { notQueued, shuffledFrom, songsOf } from "./playQueue";
import { restoreOrder } from "./queueOrder";
import { nextStyle, SIZE, Spectrum, styleNamed } from "./spectrum";

const same = <T>(item: T) => item;

describe("restoreOrder", () => {
  const original = ["a", "b", "c", "d"];

  it("restores the order when shuffle is turned off", () => {
    expect(restoreOrder(["c", "a", "d", "b"], original)).toEqual(original);
  });
  it("leaves out removed songs, and keeps added ones by their neighbour", () => {
    expect(restoreOrder(["d", "c", "new", "a"], original)).toEqual(["a", "c", "new", "d"]);
  });
  it("keeps both of a song queued twice", () => {
    expect(restoreOrder(["a", "a", "b"], ["a", "b", "a"])).toEqual(["a", "b", "a"]);
  });
});

describe("the play queue", () => {
  const twenty = Array.from({ length: 20 }, (_, n) => n + 1);

  it("puts the chosen song first, and only once", () => {
    const queue = shuffledFrom("c", ["a", "b", "c", "a", "d"], 10, same);
    expect(queue[0]).toBe("c");
    expect([...queue].sort()).toEqual(["a", "b", "c", "d"]);
  });
  it("counts the chosen song towards the limit", () => {
    expect(shuffledFrom(0, twenty, 3, same)).toHaveLength(3);
    expect(shuffledFrom(null, twenty, 3, same)).toHaveLength(3);
  });
  it("adds only similar songs that aren't queued yet", () => {
    expect(notQueued(["a", "b", "b", "c", "d"], new Set(["a"]), 2, same)).toEqual(["b", "c"]);
  });
  it("keeps songs in order and stops at the limit", async () => {
    const asked: number[] = [];
    const songs = await songsOf([...Array(40).keys()], 5, async album => {
      asked.push(album);
      return [`${album}a`, `${album}b`];
    });
    expect(songs).toEqual(["0a", "0b", "1a", "1b", "2a"]);
    // The rest of a long list is left alone.
    expect(asked).toHaveLength(6);
  });
});

describe("the letter index", () => {
  const names = ["21", "apple", "Banana", "cherry", "Cocoa", "melon"];
  const indexOf = (letter: string) => firstIndexAtOrAfter(letter, names.length, async n => names[n]!);

  it("finds the first name at or after a letter", async () => {
    expect(await Promise.all(["#", "A", "C", "D", "Z"].map(indexOf))).toEqual([0, 1, 3, 5, names.length]);
  });
  it("looks past a leading article", () => {
    expect(["The Beatles", "a day", "Another", "99 Luftballons", "Élan", ""].map(letterOf)).toEqual(["B", "D", "A", "#", "#", "#"]);
  });
});

describe("lyrics", () => {
  const timed = [{ text: "one", startMs: 1_000 }, { text: "two", startMs: 5_000 }, { text: "", startMs: 9_000 }];

  it("follow the song", () => {
    expect(isSynced(timed)).toBe(true);
    expect([0, 1_000, 4_999, 5_000, 60_000].map(at => lineAt(timed, at))).toEqual([-1, 0, 0, 1, 2]);
  });
  it("have no current line when they aren't timed", () => {
    const plain = [{ text: "one", startMs: null }, { text: "two", startMs: null }];
    expect(isSynced(plain)).toBe(false);
    expect(lineAt(plain, 5_000)).toBe(-1);
    expect(isSynced([])).toBe(false);
  });
});

describe("the visualizer", () => {
  const rate = 44_100;
  const levels = (window: Float32Array) => {
    const out = new Float32Array(48);
    new Spectrum(48).analyze(window, rate, out);
    return out;
  };
  const loudest = (hz: number) => {
    const heard = levels(Float32Array.from({ length: SIZE }, (_, i) => 0.5 * Math.sin((2 * Math.PI * hz * i) / rate)));
    return heard.indexOf(Math.max(...heard));
  };

  it("steps through the styles and back to off", () => {
    expect(nextStyle("off")).toBe("bars");
    expect(nextStyle("glow")).toBe("off");
  });
  it("is off when the remembered style is unknown", () => {
    expect([null, "waves", "glow"].map(styleNamed)).toEqual(["off", "off", "glow"]);
  });
  it("shows nothing for silence", () => {
    expect(levels(new Float32Array(SIZE)).every(level => level === 0)).toBe(true);
  });
  it("shows higher tones further along", () => {
    expect(loudest(80)).toBeLessThan(11);
    expect(loudest(1_000)).toBeGreaterThanOrEqual(20);
    expect(loudest(1_000)).toBeLessThanOrEqual(34);
    expect(loudest(8_000)).toBeGreaterThan(38);
  });
});
