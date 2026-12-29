import { describe, expect, it } from "vitest";
import { frameStats } from "./frames";
import { GapMeter } from "./gapMeter";
import { normalizedVolume } from "./loudness";

describe("normalizedVolume", () => {
  it("turns loud songs down and never up", () => {
    expect(normalizedVolume(-6, null, false)).toBeCloseTo(0.501, 3);
    expect(normalizedVolume(4, null, false)).toBe(1);
    expect(normalizedVolume(null, null, true)).toBe(1);
  });
  it("uses the album's gain within an album, or the song's without one", () => {
    expect(normalizedVolume(-6, -20, true)).toBeCloseTo(0.1);
    expect(normalizedVolume(-20, null, true)).toBeCloseTo(0.1);
    expect(normalizedVolume(-20, -6, false)).toBeCloseTo(0.1);
  });
});

describe("GapMeter", () => {
  const quiet = (count: number) => new Float32Array(count);
  const loud = Float32Array.of(0.5, -0.5);

  it("finds a silence that spans two blocks", () => {
    const meter = new GapMeter();
    for (const part of [loud, quiet(6), quiet(4), loud]) meter.feed(part);
    expect(meter.longest(100)).toBe(10);
  });
  it("ignores silence before the first sound, and waves crossing zero", () => {
    const meter = new GapMeter();
    for (const part of [quiet(50), loud, quiet(3), loud]) meter.feed(part);
    expect(meter.longest(100)).toBe(0);
  });
  it("forgets what ended before the time asked about", () => {
    const meter = new GapMeter();
    for (const part of [loud, quiet(40), loud, new Float32Array(100).fill(0.5), quiet(8), loud]) meter.feed(part);
    expect(meter.longest(50)).toBe(8);
    expect(meter.longest(500)).toBe(40);
  });
  it("counts a silence that is still going on", () => {
    const meter = new GapMeter();
    for (const part of [loud, quiet(20)]) meter.feed(part);
    expect(meter.longest(100)).toBe(20);
  });
});

describe("frameStats", () => {
  it("counts frames that came late", () => {
    const stats = frameStats([...Array(98).fill(16.7), 50, 50]);
    expect(stats.slow).toBeCloseTo(2);
    expect(stats.average).toBeCloseTo(17.4, 1);
    expect(stats.p95).toBe(16.7);
  });
  it("doesn't call 60 a second slow on a faster screen", () => {
    expect(frameStats([...Array(90).fill(8.3), ...Array(10).fill(16.7)]).slow).toBe(0);
  });
  it("copes with nothing measured", () => {
    expect(frameStats([]).average).toBe(0);
  });
});
