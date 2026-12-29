<script lang="ts">
  import { keepPicture, pictureUrl } from "../../lib/api";
  import { SCENES } from "../../lib/colors";
  import Dots from "../../lib/Dots.svelte";
  import { canBend, type Level } from "../../lib/glass";
  import Icon from "../../lib/Icon.svelte";
  import { look } from "../../lib/look.svelte";
  import { say } from "../../lib/notices.svelte";
  import Option from "../../lib/Option.svelte";
  import Pick from "../../lib/Pick.svelte";
  import { shrink } from "../../lib/picture";
  import { settings } from "../../lib/settings.svelte";
  import Slide from "../../lib/Slide.svelte";
  import { explain } from "../../lib/text";
  import Themes from "./Themes.svelte";

  const RAINBOW = "conic-gradient(#ff5d94, #ffb26b, #3fe0a0, #5fa8ff, #8f6bff, #ff5d94)";
  const pour = (colors: readonly string[]) => `linear-gradient(140deg, ${colors.join()})`;
  const BACKGROUNDS = [
    { value: "cover", name: "From the cover", fill: RAINBOW },
    { value: "aurora", name: "Aurora", fill: pour(SCENES.aurora) },
    { value: "sea", name: "Sea", fill: pour(SCENES.sea) },
    { value: "ember", name: "Ember", fill: pour(SCENES.ember) },
    { value: "night", name: "Night", fill: pour(SCENES.night) },
  ];
  const ACCENTS = [
    { value: "#ffffff", name: "White", fill: "#ffffff" },
    { value: "#8fd0ff", name: "Sky", fill: "#8fd0ff" },
    { value: "#c9b0ff", name: "Lilac", fill: "#c9b0ff" },
    { value: "#ffabc9", name: "Rose", fill: "#ffabc9" },
    { value: "#ffd08a", name: "Honey", fill: "#ffd08a" },
    { value: "#92f2c8", name: "Mint", fill: "#92f2c8" },
    { value: "cover", name: "From the cover", fill: RAINBOW },
  ];
  const LEVELS: readonly (readonly [Level, string])[] = [["liquid", "Liquid"], ["soft", "Soft"], ["solid", "Solid"]];

  const { now } = $derived(settings);
  let files: HTMLInputElement;
  let busy = $state(false);

  /** The first press chooses a picture; later ones go back to it, or replace it. */
  function pickPicture() {
    if (now.picture && now.background !== "picture") settings.set("background", "picture");
    else files.click();
  }

  async function usePicture() {
    const file = files.files?.[0];
    // Otherwise choosing the same file again would change nothing.
    files.value = "";
    if (!file) return;
    busy = true;
    try {
      await keepPicture(await shrink(file));
      settings.setAll({ picture: Date.now().toString(36), background: "picture" });
    } catch (failure) {
      say(explain(failure));
    }
    busy = false;
  }
</script>

<h2>Themes</h2>
<p class="soft">A theme sets the background, accent, frosting, corners and spacing.</p>
<Themes />

<h2>Details</h2>
<div class="box">
  <Option label="Glass" note={look.glass === "liquid" && !canBend ? "This browser can't bend light, so Liquid looks like Soft." : "Remembered for this browser only. Solid is the lightest for slow devices."}>
    <Pick label="Glass" options={LEVELS} value={look.glass} onpick={level => look.setGlass(level)} />
  </Option>
  {#if look.glass !== "solid"}
    <Option label="Frosting">
      <Slide label="Frosting" min={0} max={100} step={5} value={now.frost} ends={["Clear", "Frosted"]} onslide={value => settings.set("frost", value)} />
    </Option>
  {/if}
  <Option label="Background" note="Pictures and bright colors are darkened so that text stays readable.">
    <Dots label="Background" options={BACKGROUNDS} value={now.background} onpick={value => settings.set("background", value)}>
      <button type="button" class="picture" disabled={busy} aria-pressed={now.background === "picture"} aria-label="Your own picture" title={now.background === "picture" ? "Choose another picture" : "Your own picture"}
        style:background-image={now.picture ? `url(${pictureUrl(now.picture)})` : undefined} onclick={pickPicture}>
        {#if !now.picture}<Icon name="picture" />{/if}
      </button>
    </Dots>
    <input type="file" accept="image/*" hidden bind:this={files} onchange={usePicture} />
  </Option>
  <Option label="Accent" note="For the current song, lyric and seek bar.">
    <Dots label="Accent" options={ACCENTS} value={now.accent} onpick={value => settings.set("accent", value)} />
  </Option>
  <Option label="Corners">
    <Slide label="Corners" min={25} max={115} step={5} value={now.round} ends={["Crisp", "Round"]} onslide={value => settings.set("round", value)} />
  </Option>
  <Option label="Text size" value={`${now.text}%`}>
    <Slide label="Text size" min={90} max={130} step={5} value={now.text} ends={["Small", "Large"]} says={`${now.text}%`} onslide={value => settings.set("text", value)} />
  </Option>
  <Option label="Spacing">
    <Pick label="Spacing" options={[["roomy", "Roomy"], ["compact", "Compact"]]} value={now.space} onpick={value => settings.set("space", value)} />
  </Option>
  <Option label="Motion" note="Reduced also turns the visualizer off. If your device asks for less motion, it is always reduced.">
    <Pick label="Motion" options={[["full", "Full"], ["less", "Reduced"]]} value={now.motion} onpick={value => settings.set("motion", value)} />
  </Option>
</div>

<style>
  .picture { display: grid; place-items: center; background: rgba(255,255,255,.16) center / cover; }
  .picture:disabled { opacity: .5; }
</style>
