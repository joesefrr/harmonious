import { describe, expect, it } from "vitest";
import { fadeLevels, fadeSeconds } from "./fade";
import { mustConvert, playable } from "./formats";
import { volumeFor } from "./loudness";
import { Queue } from "./queue";
import { remedyFor, retryDelayMs } from "./reconnect";
import { Reporter } from "./reporter";
import type { Report, Song } from "./types";

const song = (id: string, albumId: string | null = "album"): Song => ({
  id, title: id, artist: "", album: "", albumId, cover: null, seconds: 200, direct: true, kbps: 900, trackGain: null, albumGain: null,
});
const songs = [..."abcd"].map(id => song(id));
const order = (queue: Queue) => queue.entries.map(entry => entry.song.id).join("");

describe("the queue", () => {
  it("plays in order and ends", () => {
    const queue = new Queue();
    queue.set(songs, 2);
    expect(queue.following()?.song.id).toBe("d");
    queue.index = 3;
    expect(queue.following()).toBeNull();
    expect(queue.step(1)).toBeNull();
  });
  it("repeats everything or one song", () => {
    const queue = new Queue();
    queue.set(songs, 3);
    queue.repeat = "all";
    expect(queue.following()?.song.id).toBe("a");
    queue.repeat = "one";
    expect(queue.following()).toBe(queue.current);
    // The button still goes on to another song.
    queue.index = 1;
    expect(queue.step(1)).toBe(2);
  });
  it("shuffles around the current song, and back", () => {
    const queue = new Queue(() => 0);
    queue.set(songs, 2);
    const { current } = queue;
    queue.shuffle(true);
    expect(queue.index).toBe(0);
    expect(queue.current).toBe(current);
    expect(order(queue)).not.toBe("abcd");
    queue.shuffle(false);
    expect(order(queue)).toBe("abcd");
    expect(queue.current).toBe(current);
  });
  it("keeps its place when edited", () => {
    const queue = new Queue();
    queue.set(songs, 1);
    queue.playNext([song("x")]);
    expect(order(queue)).toBe("abxcd");
    queue.move(1, 4);
    expect(order(queue)).toBe("axcdb");
    expect(queue.current?.song.id).toBe("b");
    queue.remove(0);
    expect(queue.current?.song.id).toBe("b");
    queue.remove(3);
    expect(queue.current).toBeNull();
  });
  it("puts the next song in place of a removed one", () => {
    const queue = new Queue();
    queue.set(songs, 1);
    queue.remove(1);
    expect(queue.current?.song.id).toBe("c");
  });
  it("knows songs among others of their album", () => {
    const queue = new Queue();
    queue.set([song("a"), song("b"), song("c", "other"), song("d", null), song("e", null)]);
    expect(queue.entries.map(entry => queue.partOfAlbum(entry))).toEqual([true, true, false, false, false]);
  });
});

describe("reconnecting", () => {
  it("tries further and further apart, then stops", () => {
    expect(retryDelayMs(0)).toBe(1000);
    expect(retryDelayMs(5)).toBe(30_000);
    expect(retryDelayMs(14)).toBeNull();
  });
  it("waits only for what gets better", () => {
    expect(remedyFor(0, false, false)).toBe("wait");
    expect(remedyFor(503, true, false)).toBe("wait");
    expect(remedyFor(404, false, false)).toBe("give-up");
    expect(remedyFor(401, false, false)).toBe("signed-out");
  });
  it("converts a file that the browser can't play after all", () => {
    expect(remedyFor(206, false, false)).toBe("reload");
    expect(remedyFor(206, true, false)).toBe("convert");
    expect(remedyFor(200, true, true)).toBe("give-up");
  });
});

it("tells the server only what the browser can play", () => {
  expect(playable(type => (type === "audio/mpeg" || type.includes("flac") ? "maybe" : ""))).toBe("mp3/mp3,mp4/flac,flac/flac,ogg/flac");
});

it("converts what the browser can't play, or what takes too much data", () => {
  const [one] = songs;
  expect(mustConvert(one!, null)).toBe(false);
  expect(mustConvert(one!, 320)).toBe(true);
  expect(mustConvert({ ...one!, kbps: 320 }, 320)).toBe(false);
  // Jellyfin doesn't always know.
  expect(mustConvert({ ...one!, kbps: null }, 128)).toBe(false);
  expect(mustConvert({ ...one!, direct: false }, null)).toBe(true);
});

it("evens out loudness the way it was chosen", () => {
  const levels = (partOfAlbum: boolean) => (["auto", "song", "album", "off"] as const).map(how => volumeFor(-20, -40, partOfAlbum, how).toFixed(2));
  expect(levels(false)).toEqual(["0.10", "0.10", "0.01", "1.00"]);
  expect(levels(true)).toEqual(["0.01", "0.10", "0.01", "1.00"]);
});

describe("fading", () => {
  it("leaves albums and short songs alone", () => {
    expect(fadeSeconds(song("a", "one"), song("b", "two"), 6)).toBe(6);
    expect(fadeSeconds(song("a", "one"), song("b", "one"), 6)).toBe(0);
    expect(fadeSeconds(song("a", null), song("b", null), 6)).toBe(6);
    expect(fadeSeconds(song("a", "one"), { ...song("b", "two"), seconds: 9 }, 6)).toBe(3);
    expect(fadeSeconds(song("a", "one"), song("b", "two"), 0)).toBe(0);
  });
  it("goes from one song to the other, equally loud", () => {
    expect(fadeLevels(0)).toEqual({ leaving: 1, coming: 0 });
    for (const part of [0.2, 0.5, 0.9]) {
      const { leaving, coming } = fadeLevels(part);
      expect(leaving ** 2 + coming ** 2).toBeCloseTo(1);
    }
    expect(fadeLevels(2).leaving).toBeCloseTo(0);
  });
});

describe("reporting", () => {
  function setup() {
    const sent: Report[] = [];
    const world = { now: 0, online: true };
    const reporter = new Reporter(async report => {
      if (!world.online) throw new Error("offline");
      sent.push(report);
    }, () => world.now);
    return { reporter, world, said: () => sent.map(({ moment, songId, seconds }) => `${moment} ${songId} ${seconds}`) };
  }

  it("counts a song once it is heard", async () => {
    const { reporter, world, said } = setup();
    reporter.update(1, "a", false, 0, "waiting");
    reporter.update(1, "a", false, 0, "playing");
    world.now = 5000;
    reporter.update(1, "a", false, 5, "playing");
    world.now = 10_000;
    reporter.update(1, "a", false, 10, "playing");
    reporter.update(1, "a", false, 10, "paused");
    await reporter.stop(200);
    expect(said()).toEqual(["start a 0", "progress a 10", "progress a 10", "stop a 200"]);
  });
  it("counts a song that repeats itself again", async () => {
    const { reporter, said } = setup();
    reporter.update(1, "a", false, 0, "playing");
    void reporter.stop(200);
    reporter.update(1, "a", false, 0, "playing");
    await reporter.stop();
    expect(said()).toEqual(["start a 0", "stop a 200", "start a 0", "stop a 0"]);
  });
  it("still counts a song that started without a connection, once", async () => {
    const { reporter, world, said } = setup();
    world.online = false;
    reporter.update(1, "a", false, 0, "playing");
    await new Promise(resolve => setTimeout(resolve));
    world.online = true;
    world.now = 10_000;
    reporter.update(1, "a", false, 10, "playing");
    await reporter.stop(200);
    expect(said()).toEqual(["start a 10", "stop a 200"]);
  });
});
