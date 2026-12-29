import type { Song } from "./types";

/** What to ask the browser about, by the name our server knows it by: see formats.rs. */
const FORMATS: Record<string, string> = {
  "mp3/mp3": "audio/mpeg",
  "aac/aac": "audio/aac",
  "mp4/aac": 'audio/mp4; codecs="mp4a.40.2"',
  "mp4/alac": 'audio/mp4; codecs="alac"',
  "mp4/flac": 'audio/mp4; codecs="flac"',
  "flac/flac": "audio/flac",
  "ogg/opus": 'audio/ogg; codecs="opus"',
  "ogg/vorbis": 'audio/ogg; codecs="vorbis"',
  "ogg/flac": 'audio/ogg; codecs="flac"',
  "webm/opus": 'audio/webm; codecs="opus"',
  "webm/vorbis": 'audio/webm; codecs="vorbis"',
  "wav/pcm": 'audio/wav; codecs="1"',
};

/**
 * Whether Jellyfin has to convert a song: the browser can't play it, or it takes more data than
 * `quality` allows, in kilobits a second. Null is for no limit.
 */
export const mustConvert = ({ direct, kbps }: Song, quality: number | null) => !direct || (quality !== null && (kbps ?? 0) > quality);

/** The formats this browser can play, for the server to decide which songs need converting. */
export function playable(canPlayType: (type: string) => string): string {
  return Object.keys(FORMATS).filter(name => canPlayType(FORMATS[name]!) !== "").join(",");
}
