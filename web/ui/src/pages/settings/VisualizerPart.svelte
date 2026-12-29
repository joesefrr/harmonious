<script lang="ts">
  import { look } from "../../lib/look.svelte";
  import Option from "../../lib/Option.svelte";
  import Pick from "../../lib/Pick.svelte";
  import { playback } from "../../lib/playback.svelte";
  import { settings } from "../../lib/settings.svelte";
  import Slide from "../../lib/Slide.svelte";
  import { visualizerStyles } from "../../lib/spectrum";
  import Preview from "./Preview.svelte";

  const { now } = $derived(settings);
  const styles = visualizerStyles.map(style => [style, style[0]!.toUpperCase() + style.slice(1)] as const);
</script>

<h2>Visualizer</h2>
<p class="soft">Moves with the music in the player, where a button also gives it the full screen. This preview uses invented sound.</p>
<div class="box">
  {#if !playback.canVisualize}<p class="note">iPhones and iPads don't let pages hear the music, so there is no visualizer on this device.</p>
  {:else if look.calm}<p class="note">Motion is reduced, so the visualizer stays off.</p>
  {:else if now.visualizer !== "off"}<Preview style={now.visualizer} />{/if}
  <Option label="Style">
    <Pick label="Style" options={styles} value={now.visualizer} onpick={value => settings.set("visualizer", value)} />
  </Option>
  {#if now.visualizer !== "off"}
    <Option label="Color" note="Automatic is white, or for Glow the colors of the cover.">
      <Pick label="Color" options={[["auto", "Automatic"], ["accent", "Accent"], ["cover", "Cover"]]} value={now.ink} onpick={value => settings.set("ink", value)} />
    </Option>
    <Option label="Sensitivity">
      <Slide label="Sensitivity" min={50} max={150} step={5} value={now.sensitivity} ends={["Calm", "Lively"]} says={`${now.sensitivity}%`} onslide={value => settings.set("sensitivity", value)} />
    </Option>
    {#if now.visualizer !== "glow"}
      <Option label="Bars" value={String(now.bands)}>
        <Slide label="Bars" min={16} max={96} step={8} value={now.bands} ends={["Few", "Many"]} onslide={value => settings.set("bands", value)} />
      </Option>
    {/if}
  {/if}
</div>

<style>
  .note { padding: 16px 0; }
</style>
