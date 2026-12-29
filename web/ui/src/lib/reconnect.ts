/** Waits between tries, in seconds: quick at first, then every half minute, about five minutes in all. */
const RETRY_SECONDS = [1, 2, 4, 8, 15, ...Array<number>(9).fill(30)];

/** How long to wait before try number `attempt`, counting from 0; null once it is time to give up. */
export function retryDelayMs(attempt: number): number | null {
  const seconds = RETRY_SECONDS[attempt];
  return seconds === undefined ? null : seconds * 1000;
}

export type Remedy = "wait" | "reload" | "convert" | "signed-out" | "give-up";

/**
 * What to do about a song that stopped. `status` is what the server answers when asked for it now,
 * or 0 if it doesn't: one that is restarting gets better, a missing file doesn't.
 */
export function remedyFor(status: number, reloaded: boolean, converted: boolean): Remedy {
  if (status === 0 || status >= 500) return "wait";
  if (status === 401) return "signed-out";
  if (status >= 400) return "give-up";
  // The server is fine, so it was a passing problem, or the browser can't play this file after all.
  if (!reloaded) return "reload";
  return converted ? "give-up" : "convert";
}
