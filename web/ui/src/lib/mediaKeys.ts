/** The browser's own controls: media keys, the lock screen and headphones. */
import type { Song } from "./types";

export interface Controls {
  resume(): void;
  pause(): void;
  next(): void;
  previous(): void;
  seek(seconds: number): void;
  seekBy(seconds: number): void;
}

const session = "mediaSession" in navigator ? navigator.mediaSession : null;

/**
 * Browsers offer their controls to pages with an <audio> element that plays. Songs decoded whole
 * have none, so while one is playing, an element with silence plays beside it.
 */
let silence: HTMLAudioElement | null = null;

export function connectMediaKeys(controls: Controls) {
  // Tells iPhones that this is music, so that it plays on when locked or muted.
  const { audioSession } = navigator as { audioSession?: { type: string } };
  if (audioSession) audioSession.type = "playback";

  silence = new Audio("/silence.wav");
  silence.loop = true;
  silence.preload = "none";
  silence.onpause = () => { if (silence!.paused && silence!.dataset.on) controls.pause(); };

  const handle = (action: MediaSessionAction, handler: MediaSessionActionHandler) => {
    try {
      session?.setActionHandler(action, handler);
    } catch {
      // This browser doesn't know this one.
    }
  };
  handle("play", () => controls.resume());
  handle("pause", () => controls.pause());
  handle("nexttrack", () => controls.next());
  handle("previoustrack", () => controls.previous());
  handle("seekto", ({ seekTime }) => { if (seekTime !== undefined) controls.seek(seekTime); });
  handle("seekforward", ({ seekOffset }) => controls.seekBy(seekOffset ?? 10));
  handle("seekbackward", ({ seekOffset }) => controls.seekBy(-(seekOffset ?? 10)));
}

export function showSong(song: Song | null) {
  if (!session) return;
  session.metadata = song && new MediaMetadata({
    title: song.title,
    artist: song.artist,
    album: song.album,
    artwork: song.cover ? [{ src: `${song.cover}&width=512` }] : [],
  });
}

/** `whole` says that no <audio> element plays the song itself. */
export function showState(state: "none" | "paused" | "playing", whole: boolean, position: number, duration: number) {
  const on = state === "playing" && whole;
  if (silence && on !== !!silence.dataset.on) {
    if (on) {
      silence.dataset.on = "yes";
      silence.play().catch(() => {});
    } else {
      delete silence.dataset.on;
      silence.pause();
    }
  }
  if (!session) return;
  session.playbackState = state;
  if (state === "none" || !(duration > 0)) session.setPositionState?.();
  else session.setPositionState?.({ duration, position: Math.min(Math.max(position, 0), duration), playbackRate: 1 });
}
