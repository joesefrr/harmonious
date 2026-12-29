import { describe, expect, it } from "vitest";
import { css, lightness, paletteFor, readable } from "./colors";
import { changesFor, defaults, fromFile, homeRowNames, isSameLook, names, preferencesFrom, readyMade, toFile } from "./preferences";
import { actionFor, actions, ACTIONS, canBeShortcut, keyName } from "./shortcuts";

const ID = "0123456789abcdef0123456789abcdef";

describe("what someone has chosen", () => {
  it("is the default where nothing was kept", () => {
    for (const nothing of [{}, null, "text", []]) expect(preferencesFrom(nothing)).toEqual(defaults());
  });
  it("comes back as it was kept", () => {
    const chosen = {
      ...defaults(), frost: 40, background: "#123456", accent: "cover", space: "compact" as const, themes: [...readyMade], picture: "abc123", crossfade: 5, quality: 192,
      rows: [{ id: `genre:${ID}`, on: true, title: "Jazz" }, ...defaults().rows],
    };
    expect(preferencesFrom(JSON.parse(JSON.stringify(changesFor(chosen, names))))).toEqual(chosen);
  });
  it("does without values that make no sense", () => {
    const { frost, background, accent, quality, exact, visualizer, picture } = preferencesFrom({
      frost: "much", background: "url(x)", accent: "red", quality: 111, exact: "yes", visualizer: "lasers", picture: "../x", unknown: 1,
    });
    expect({ frost, background, accent, quality, exact, visualizer, picture }).toEqual({
      frost: 10, background: "cover", accent: "#ffffff", quality: 0, exact: false, visualizer: "off", picture: "",
    });
    const near = preferencesFrom({ frost: 400, round: -3, text: 1000, crossfade: 5.4, bands: 50 });
    expect([near.frost, near.round, near.text, near.crossfade, near.bands]).toEqual([100, 25, 130, 5, 48]);
  });
  it("keeps every built-in row, and only rows that lead somewhere", () => {
    const { rows } = preferencesFrom({
      rows: [{ id: "added", on: true }, { id: "added", on: false }, { id: "nothing", on: true }, { id: `playlist:${ID}`, on: true, title: "Late drive" }, { id: "playlist:1", on: true, title: "x" }],
    });
    expect(rows.slice(0, 2)).toEqual([{ id: "added", on: true }, { id: `playlist:${ID}`, on: true, title: "Late drive" }]);
    expect(rows).toHaveLength(homeRowNames.length + 1);
    expect(rows.slice(2).every(({ on }) => !on)).toBe(true);
  });
  it("is sent as null where it is the default again", () => {
    expect(changesFor({ ...defaults(), frost: 40 }, ["frost", "round"])).toEqual({ frost: 40, round: null });
  });
});

describe("themes", () => {
  it("can be kept as files", () => {
    for (const theme of readyMade) expect(fromFile(toFile(theme))).toEqual(theme);
  });
  it("are checked before they are used", () => {
    const file = (change: object) => JSON.stringify({ ...JSON.parse(toFile(readyMade[0]!)), ...change });
    expect(fromFile(file({ name: "  Mine  " }))?.name).toBe("Mine");
    for (const wrong of ["", "{}", "null", file({ type: "other" }), file({ name: " " }), file({ look: { frost: 1 } })]) expect(fromFile(wrong)).toBeNull();
  });
  it("don't take someone's picture along", () => {
    const [theme] = readyMade;
    expect(fromFile(toFile({ name: "Mine", look: { ...theme!.look, background: "picture" } }))?.look.background).toBe("cover");
  });
  it("are the same when they look the same", () => {
    expect(isSameLook(defaults(), readyMade[0]!.look)).toBe(true);
    expect(isSameLook(defaults(), readyMade[1]!.look)).toBe(false);
  });
});

describe("chosen colours", () => {
  it("leave text readable", () => {
    for (const background of ["#ffffff", "#ffff00", "aurora", "sea", "ember", "night"]) {
      for (const color of paletteFor(background)!) expect(lightness(color)).toBeLessThanOrEqual(0.361);
    }
    for (const accent of [[0, 0, 0], [0, 0, 255], [120, 20, 20]] as const) expect(lightness(readable(accent))).toBeGreaterThanOrEqual(0.68);
    expect(readable([255, 255, 255])).toEqual([255, 255, 255]);
    expect(css([1.4, 2.6, 3])).toBe("rgb(1,3,3)");
  });
  it("come from the cover otherwise", () => {
    expect([paletteFor("cover"), paletteFor("picture"), paletteFor("toString")]).toEqual([null, null, null]);
  });
});

describe("shortcuts", () => {
  const press = (key: string, held: object = {}) => ({ key, ctrlKey: false, metaKey: false, altKey: false, ...held });
  const { keys } = defaults();

  it("each have a key of their own", () => {
    expect(new Set(actions.map(action => ACTIONS[action].key)).size).toBe(actions.length);
    expect(actions.every(action => canBeShortcut(press(ACTIONS[action].key)))).toBe(true);
  });
  it("do what was chosen", () => {
    expect(actionFor(press(" "), keys)).toBe("toggle");
    expect(actionFor(press("N"), keys)).toBe("next");
    expect(actionFor(press("x"), { ...keys, next: "x" })).toBe("next");
    expect(actionFor(press("n"), { ...keys, next: "x" })).toBeNull();
  });
  it("leave the browser its own", () => {
    for (const held of [{ ctrlKey: true }, { metaKey: true }, { altKey: true }]) expect(actionFor(press("r", held), keys)).toBeNull();
    expect(actionFor(press("Enter"), { ...keys, next: "Enter" })).toBeNull();
    expect(preferencesFrom({ keys: { next: "Enter", previous: "j", mute: 5 } }).keys).toEqual({ ...keys, previous: "j" });
  });
  it("are written so that they can be read", () => {
    expect([" ", "ArrowLeft", "n", "F2"].map(keyName)).toEqual(["Space", "←", "N", "F2"]);
  });
});
