/**
 * Plays one song after another. It knows nothing of the queue: it asks what comes next, and says
 * when it has moved on.
 *
 * Usually two <audio> elements take turns, the next song being loaded shortly before it is needed.
 * With `exact` on, neighbouring songs of an album are decoded whole and joined to the sample.
 * iPhones get a single element, as they may not start a second one while locked.
 */
import { fadeLevels } from "./fade";
import { mustConvert } from "./formats";
import { Output } from "./output";
import type { Entry } from "./queue";
import { remedyFor, retryDelayMs } from "./reconnect";
import { StreamedVoice, WholeVoice, type Voice, type VoiceEvents } from "./voices";

export interface Host {
  /** What plays when the current song ends by itself. */
  following(): Entry | null;
  partOfAlbum(entry: Entry): boolean;
  volume(entry: Entry): number;
  /** The most data a song may take, in kilobits a second; null for no limit. */
  quality(): number | null;
  /** For how many seconds one song fades into another; 0 if it doesn't. */
  fade(from: Entry, to: Entry): number;
  /** The current song ended by itself, and `entry` is playing now; null at the end of the queue. */
  moved(entry: Entry | null): void;
  /** Something may have changed. Also called four times a second while there is a song. */
  changed(): void;
  /** Something to show, or null once it is over. */
  trouble(message: string | null): void;
}

const TICK_MS = 250;
/** How long before the end of a song the next one is loaded. */
const PREPARE_SECONDS = 30;
/** How long before the end to set a timer for the exact moment. */
const TIMER_SECONDS = 1.2;
/** How often the volumes change during a fade. */
const FADE_STEP_MS = 40;
/** Decoding a song this long would take over 200 MB. */
const LONGEST_WHOLE_SECONDS = 600;
/** Trouble this much further on is new trouble. */
const RECOVERED_SECONDS = 5;

/** Where the current song last had trouble, and what has been tried since. */
const noTrouble = () => ({ at: -Infinity, attempt: 0, reloaded: false });

interface Part {
  entry: Entry;
  voice: Voice;
}

export class Engine implements VoiceEvents {
  #elements: HTMLAudioElement[];
  /** Made once something needs it: exact gapless or the visualizer. */
  #output: Output | null = null;
  #volume = 1;
  #now: Part | null = null;
  #next: Part | null = null;
  /** The song before, while its end is still heard. */
  #leaving: Part | null = null;
  /** How far the current song has come in over the one before, from 0 to 1. */
  #fade: { part: number; timer: number } | null = null;
  #wanted = false;
  /** Safari lets an element start later by itself only if it was touched during a tap or click. */
  #unlocked = false;
  #exact = false;

  /** Songs that turned out not to play as they are. */
  #convert = new Set<string>();
  /** Entries that couldn't be decoded whole. */
  #streamOnly = new Set<number>();
  /** The entry that couldn't be loaded ahead of time. It gets another chance when its turn comes. */
  #unprepared: Entry | null = null;

  #tick = 0;
  #handover = 0;
  #retry = 0;
  /** Set while the current song is broken and waits to be loaded again. */
  #broken = false;
  #resumeAt = 0;
  #trouble = noTrouble();

  /** `canProcess` says whether sound may go through Web Audio, and two elements may take turns. */
  constructor(private host: Host, private canProcess: boolean) {
    this.#elements = Array.from({ length: canProcess ? 2 : 1 }, () => {
      const audio = new Audio();
      audio.preload = "auto";
      return audio;
    });
    addEventListener("online", () => {
      this.#unprepared = null;
      if (this.#broken) this.#reload();
    });
  }

  get playing() { return this.#wanted; }
  get sounding() { return this.#now?.voice.sounding ?? false; }
  get converted() { return this.#now?.voice.converted ?? false; }
  /** Whether the current song is decoded whole. */
  get whole() { return this.#now?.voice instanceof WholeVoice; }
  position() { return this.#broken ? this.#resumeAt : this.#now?.voice.position() ?? 0; }

  /** What the visualizer listens to; null until `listen` has worked. */
  get analyser() { return this.#output && this.#elements.every(audio => this.#output!.has(audio)) ? this.#output.analyser : null; }

  /** Lets the visualizer hear the music. Call it again after a click if there is still no analyser. */
  async listen() {
    if (!this.canProcess || this.analyser) return;
    const { context } = this.#output ??= new Output(this.#volume);
    // While a song that is decoded whole is paused, the clock stands still on purpose.
    if (context.state !== "running" && this.whole && !this.#wanted) return;
    // Before the first click browsers keep this from running, and elements sent through it would be
    // silent. The promise may then wait for a long time.
    await context.resume();
    if (context.state !== "running") return;
    for (const audio of this.#elements) this.#output.route(audio);
    this.#setVolumes();
  }

  /** From 0 to 1, on top of what evens out loudness. */
  setVolume(volume: number) {
    this.#volume = volume;
    this.#output?.setVolume(volume);
    this.#setVolumes();
  }

  #setVolumes() {
    for (const part of [this.#leaving, this.#now, this.#next]) if (part) this.#setVolumeOf(part);
  }

  #setVolumeOf(part: Part) {
    const { entry, voice } = part;
    const processed = voice instanceof WholeVoice || (voice instanceof StreamedVoice && this.#output?.has(voice.audio));
    voice.setVolume(this.host.volume(entry) * (processed ? 1 : this.#volume) * this.#levelOf(part));
  }

  #levelOf(part: Part): number {
    if (!this.#fade) return 1;
    const { leaving, coming } = fadeLevels(this.#fade.part);
    return part === this.#leaving ? leaving : part === this.#now ? coming : 1;
  }

  /** Sound that goes through Web Audio is silent while its clock stands still. */
  #play(voice: Voice) {
    void this.#output?.context.resume();
    voice.play();
  }

  /** Call from a tap or click when its song still has to be asked for, so that it may start then. */
  unlock() {
    if (!this.#unlocked) for (const audio of this.#elements) audio.load();
    this.#unlocked = true;
  }

  /** Call from a tap or click the first time, or browsers refuse to play. */
  play(entry: Entry) {
    this.unlock();
    this.#settle();
    this.#wanted = true;
    const ready = this.#next?.entry === entry ? this.#next : null;
    this.#now?.voice.dispose();
    if (ready) this.#next = null;
    else this.#dropNext();
    if (ready?.voice instanceof WholeVoice) ready.voice.unschedule();
    this.#start(ready ?? { entry, voice: this.#voice(entry, 0) });
    this.host.changed();
  }

  /** Goes on from a pause. */
  resume() {
    if (!this.#now) return;
    this.#wanted = true;
    if (this.#broken) {
      this.#trouble.attempt = 0;
      this.#reload();
    } else this.#play(this.#now.voice);
    this.host.changed();
  }

  pause() {
    this.#wanted = false;
    this.#endHandover();
    this.#now?.voice.pause();
    this.host.changed();
  }

  seek(seconds: number) {
    if (!this.#now) return;
    this.#endHandover();
    this.#trouble.at = -Infinity;
    if (this.#broken) this.#resumeAt = seconds;
    else {
      this.#now.voice.seek(seconds);
      this.#join();
    }
    this.host.changed();
  }

  stop() {
    this.#settle();
    this.#wanted = false;
    this.#now?.voice.dispose();
    this.#now = null;
    this.#dropNext();
    clearInterval(this.#tick);
    this.host.trouble(null);
    this.host.changed();
  }

  setExact(on: boolean) {
    this.#exact = on && this.canProcess;
    this.renew();
  }

  /** Call when it has changed how songs are to be loaded. The current one carries on as it is. */
  renew() {
    this.#dropNext();
    this.refresh();
  }

  /** Call when the queue or the levelling has changed. */
  refresh() {
    if (this.#next && this.#next.entry !== this.host.following()) this.#dropNext();
    this.#unprepared = null;
    this.#setVolumes();
  }

  // ---- Changing songs ----

  /** Ends whatever was going on around the current song. */
  #settle() {
    this.#endHandover();
    clearTimeout(this.#retry);
    this.#broken = false;
    this.#unprepared = null;
    this.#trouble = noTrouble();
  }

  #endHandover() {
    clearTimeout(this.#handover);
    this.#handover = 0;
    this.#leaving?.voice.dispose();
    this.#leaving = null;
    if (!this.#fade) return;
    clearInterval(this.#fade.timer);
    this.#fade = null;
    this.#setVolumes();
  }

  #startFade(seconds: number) {
    const started = performance.now();
    const step = () => {
      if (!this.#fade) return;
      this.#fade.part = (performance.now() - started) / 1000 / seconds;
      if (this.#fade.part >= 1) this.#endHandover();
      else this.#setVolumes();
    };
    this.#fade = { part: 0, timer: window.setInterval(step, FADE_STEP_MS) };
    this.#setVolumes();
  }

  /** For how long a song fades into `to`. That takes two sounds at once. */
  #fadeInto(from: Part, to: Entry) { return this.canProcess ? this.host.fade(from.entry, to) : 0; }

  /** Seconds until the end of a song. A converted one doesn't know, but Jellyfin does. */
  #left({ entry, voice }: Part) {
    const { seconds } = entry.song;
    return Math.min(voice.left(), seconds > 0 ? seconds - voice.position() : Infinity);
  }

  #start(part: Part) {
    this.#now = part;
    this.#setVolumeOf(part);
    if (this.#wanted) this.#play(part.voice);
    this.host.trouble(null);
    clearInterval(this.#tick);
    this.#tick = window.setInterval(() => this.#watch(), TICK_MS);
  }

  #dropNext() {
    clearTimeout(this.#handover);
    this.#handover = 0;
    this.#next?.voice.dispose();
    this.#next = null;
  }

  #fitsWhole({ key, song }: Entry) {
    return song.seconds > 0 && song.seconds <= LONGEST_WHOLE_SECONDS && !this.#streamOnly.has(key);
  }

  #voice(entry: Entry, at: number): Voice {
    const { song } = entry, quality = this.host.quality();
    const converted = mustConvert(song, quality) || this.#convert.has(song.id);
    // With a limit, songs are converted to MP3, which has a little silence at both ends.
    const whole = this.#exact && !(converted && quality !== null);
    if (whole && this.#fitsWhole(entry) && this.host.partOfAlbum(entry)) {
      const { context, input } = this.#output ??= new Output(this.#volume);
      const voice = new WholeVoice(context, input, song, converted, this);
      if (at) voice.seek(at);
      return voice;
    }
    const voice = new StreamedVoice(this.#freeElement()!, song, converted, quality, this);
    voice.load(at);
    return voice;
  }

  #freeElement(): HTMLAudioElement | undefined {
    const used = [this.#now, this.#next, this.#leaving].map(part => part?.voice).map(voice => voice instanceof StreamedVoice && voice.audio);
    // The current song has been disposed of by the time a new one needs its element.
    return this.#elements.find(audio => !used.includes(audio)) ?? this.#elements.find(audio => !audio.hasAttribute("src"));
  }

  #watch() {
    const now = this.#now;
    if (!now) return;
    this.host.changed();
    if (!this.#wanted || this.#broken) return;
    const { voice } = now;
    if (!this.#next && voice.sounding) this.#prepare(now);
    const next = this.#next;
    if (!next || this.#handover) return;
    const fade = this.#fadeInto(now, next.entry);
    if (!fade && voice instanceof WholeVoice && next.voice instanceof WholeVoice) return;
    /** Seconds until the next song starts. */
    const left = () => (fade ? this.#left(now) - fade : voice.left());
    if (left() < TIMER_SECONDS) {
      this.#handover = window.setTimeout(() => {
        this.#handover = 0;
        // If the song was held up meanwhile, the next look sets a new timer.
        if (this.#wanted && now === this.#now && left() < 0.15) this.#moveOn();
      }, Math.max(0, left() * 1000));
    }
  }

  #prepare({ entry: current, voice }: Part) {
    const entry = this.host.following();
    if (!entry || entry === this.#unprepared) return;
    // Decoding takes a while, so whole songs are fetched as soon as the one before plays.
    const early = voice instanceof WholeVoice;
    if (!early && current.song.seconds - voice.position() > PREPARE_SECONDS) return;
    if (!this.#freeElement()) return;
    this.#next = { entry, voice: this.#voice(entry, 0) };
    this.#setVolumeOf(this.#next);
  }

  /** Joins the next song to this one, when both are decoded. */
  #join() {
    if (!this.#now || !this.#next || this.#fadeInto(this.#now, this.#next.entry)) return;
    const now = this.#now.voice, next = this.#next.voice;
    if (now instanceof WholeVoice && next instanceof WholeVoice && now.scheduled && next.ready) next.schedule(now.endsAt);
  }

  /** The current song has ended, or is about to. */
  #moveOn() {
    const now = this.#now!, old = now.voice, next = this.#next;
    const fade = next ? Math.min(this.#fadeInto(now, next.entry), this.#left(now)) : 0;
    this.#settle();
    if (next) {
      this.#next = null;
      if (old.sounding && old.left() > 0) this.#leaving = now;
      else old.dispose();
      this.#start(next);
      if (this.#leaving && fade > 0) this.#startFade(fade);
      this.host.moved(next.entry);
      return;
    }
    const entry = this.host.following();
    old.dispose();
    if (entry) {
      this.#start({ entry, voice: this.#voice(entry, 0) });
      this.host.moved(entry);
      return;
    }
    this.#wanted = false;
    this.#now = null;
    clearInterval(this.#tick);
    this.host.moved(null);
  }

  // ---- What the voices say ----

  changed(voice: Voice) {
    if (voice === this.#now?.voice && voice.sounding) this.host.trouble(null);
    if (voice === this.#next?.voice) this.#join();
    if (voice === this.#now?.voice) this.host.changed();
  }

  ended(voice: Voice) {
    if (voice === this.#leaving?.voice) {
      voice.dispose();
      this.#leaving = null;
    }
    const now = this.#now;
    if (voice !== now?.voice) return;
    // A converted stream that breaks off looks as if it had ended.
    const at = voice.position();
    const early = voice.converted && voice instanceof StreamedVoice && at < now.entry.song.seconds - 3;
    if (early && at > this.#trouble.at + RECOVERED_SECONDS) void this.#recover(now);
    else this.#moveOn();
  }

  failed(voice: Voice) {
    if (voice === this.#leaving?.voice) {
      voice.dispose();
      this.#leaving = null;
      return;
    }
    const part = voice === this.#now?.voice ? this.#now : voice === this.#next?.voice ? this.#next : null;
    if (!part) return;
    if (voice instanceof WholeVoice) this.#streamOnly.add(part.entry.key);
    if (part === this.#next) {
      if (!(voice instanceof WholeVoice)) this.#unprepared = part.entry;
      this.#dropNext();
    } else if (voice instanceof WholeVoice) {
      // Streaming needs less, and knows what to do when the connection is the problem.
      const at = voice.position();
      voice.dispose();
      this.#start({ entry: part.entry, voice: this.#voice(part.entry, at) });
    } else void this.#recover(part);
  }

  pausedOutside(voice: Voice) {
    if (voice === this.#now?.voice) this.pause();
  }

  refused(voice: Voice) {
    if (voice !== this.#now?.voice) return;
    this.pause();
    this.host.trouble("Your browser wants you to press play.");
  }

  // ---- When the connection drops ----

  async #recover(part: Part) {
    const { entry, voice } = part, { song } = entry;
    const at = voice.position();
    this.#broken = true;
    this.#resumeAt = at;
    if (at > this.#trouble.at + RECOVERED_SECONDS) this.#trouble = { at, attempt: 0, reloaded: false };
    const status = await statusOf((voice as StreamedVoice).url);
    if (part !== this.#now || !this.#broken) return;
    switch (remedyFor(status, this.#trouble.reloaded, voice.converted)) {
      case "reload":
        this.#trouble.reloaded = true;
        return this.#reload();
      case "convert":
        this.#convert.add(song.id);
        return this.#reload();
      case "wait": {
        const wait = retryDelayMs(this.#trouble.attempt++);
        if (wait === null) return this.#giveUp("Lost the connection to the server.");
        this.host.trouble("Lost the connection to the server. Trying again…");
        clearTimeout(this.#retry);
        this.#retry = window.setTimeout(() => this.#reload(), wait);
        return;
      }
      case "signed-out":
        return this.#giveUp("You are signed out.");
      case "give-up":
        return this.#giveUp(`Couldn't play "${song.title}".`);
    }
  }

  /** Carries on from where the song stopped. */
  #reload() {
    const now = this.#now;
    if (!now) return;
    clearTimeout(this.#retry);
    this.#broken = false;
    this.#dropNext();
    now.voice.dispose();
    this.#now = { entry: now.entry, voice: this.#stream(now.entry, this.#resumeAt) };
    this.#setVolumeOf(this.#now);
    if (this.#wanted) this.#play(this.#now.voice);
  }

  #stream(entry: Entry, at: number) {
    this.#streamOnly.add(entry.key);
    return this.#voice(entry, at);
  }

  /** Leaves the song where it is; pressing play tries again. */
  #giveUp(message: string) {
    this.#wanted = false;
    this.host.trouble(message);
    this.host.changed();
  }
}

/** What the server answers when asked for a sound, or 0 if it doesn't. An <audio> element won't say. */
async function statusOf(url: string): Promise<number> {
  const asking = new AbortController();
  const late = setTimeout(() => asking.abort(), 15_000);
  try {
    return (await fetch(url, { headers: { Range: "bytes=0-1" }, signal: asking.signal })).status;
  } catch {
    return 0;
  } finally {
    clearTimeout(late);
    // The answer is enough; the sound itself isn't wanted.
    asking.abort();
  }
}
