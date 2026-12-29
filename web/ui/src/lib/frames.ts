export interface FrameStats {
  average: number;
  /** 95 of every 100 frames were at least this quick. */
  p95: number;
  /** Percentage of frames that came late enough to be seen. */
  slow: number;
}

/** From the times between frames, in milliseconds. */
export function frameStats(gaps: number[]): FrameStats {
  if (!gaps.length) return { average: 0, p95: 0, slow: 0 };
  const sorted = [...gaps].sort((a, b) => a - b);
  const at = (part: number) => sorted[Math.min(sorted.length - 1, Math.floor(sorted.length * part))]!;
  // Late means a frame was skipped. Judged against 60 a second at best, so that a 120 Hz screen
  // dropping to 60 doesn't count.
  const expected = Math.max(at(0.5), 1000 / 60);
  return {
    average: gaps.reduce((sum, gap) => sum + gap, 0) / gaps.length,
    p95: at(0.95),
    slow: (100 * gaps.filter(gap => gap > expected * 1.5).length) / gaps.length,
  };
}

/** Measures frames for a while; null if the page was hidden, as browsers then stop drawing. */
export function measureFrames(milliseconds: number): Promise<FrameStats | null> {
  return new Promise(done => {
    const gaps: number[] = [];
    let start = 0, last = 0;
    const finish = (stats: FrameStats | null) => {
      document.removeEventListener("visibilitychange", hidden);
      cancelAnimationFrame(next);
      done(stats);
    };
    const hidden = () => finish(null);
    const frame = (now: number) => {
      if (last) gaps.push(now - last);
      start ||= now;
      last = now;
      if (now - start >= milliseconds) finish(frameStats(gaps));
      else next = requestAnimationFrame(frame);
    };
    let next = requestAnimationFrame(frame);
    document.addEventListener("visibilitychange", hidden);
  });
}
