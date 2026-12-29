import type { Report } from "./types";

const REPORT_EVERY_MS = 10_000;

interface Told {
  key: number;
  songId: string;
  converted: boolean;
  seconds: number;
  paused: boolean;
  /** Whether Jellyfin heard that it started, which is what counts as a play. */
  heard: boolean;
  at: number;
}

/** Tells Jellyfin what is playing, so that play counts and recently played stay right. */
export class Reporter {
  #now: Told | null = null;
  /** Reports go one at a time and in order. */
  #outbox: Promise<void> = Promise.resolve();

  constructor(private send: (report: Report) => Promise<void>, private clock = Date.now) {}

  /** Call often while a song is current. It counts as started once it is first heard. */
  update(key: number, songId: string, converted: boolean, seconds: number, state: "playing" | "waiting" | "paused") {
    const paused = state === "paused";
    if (this.#now?.key !== key) {
      if (state !== "playing") return;
      void this.stop();
      this.#now = { key, songId, converted, seconds, paused, heard: false, at: this.clock() };
      this.#start(this.#now);
      return;
    }
    const now = this.#now;
    const changed = now.paused !== paused || Math.abs(seconds - now.seconds) > 5;
    Object.assign(now, { converted, seconds, paused });
    if (!changed && this.clock() - now.at < REPORT_EVERY_MS) return;
    now.at = this.clock();
    if (now.heard) this.#post(now, "progress");
    else this.#start(now);
  }

  /** The song is over, at `seconds` or wherever it was last. */
  stop(seconds?: number): Promise<void> {
    const now = this.#now;
    this.#now = null;
    if (now) {
      now.seconds = seconds ?? now.seconds;
      this.#post(now, "stop");
    }
    return this.#outbox;
  }

  /** The page is closing, so nothing can be waited for. */
  leave() {
    const now = this.#now;
    this.#now = null;
    if (now) this.send(this.#report(now, "stop")).catch(() => {});
  }

  #start(now: Told) {
    this.#post(now, "start", () => (now.heard = true));
  }

  #post(now: Told, moment: Report["moment"], sent?: () => void) {
    const report = this.#report(now, moment);
    this.#outbox = this.#outbox.then(async () => {
      // A start asked for again while the first one was still on its way.
      if (moment === "start" && now.heard) report.moment = "progress";
      try {
        // Jellyfin was out of reach when the song started, so it hasn't counted yet.
        if (moment === "stop" && !now.heard) await this.send({ ...report, moment: "start" });
        await this.send(report);
        sent?.();
      } catch {
        // Music matters more than counting it. A lost start is tried again with the next report.
      }
    });
  }

  #report({ songId, converted, seconds, paused }: Told, moment: Report["moment"]): Report {
    return { moment, songId, converted, seconds, paused };
  }
}
