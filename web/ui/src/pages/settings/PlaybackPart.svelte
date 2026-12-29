<script lang="ts">
  import Option from "../../lib/Option.svelte";
  import Pick from "../../lib/Pick.svelte";
  import { playback } from "../../lib/playback.svelte";
  import { QUALITIES, SIMILAR } from "../../lib/preferences";
  import { settings } from "../../lib/settings.svelte";
  import Slide from "../../lib/Slide.svelte";
  import { plural } from "../../lib/text";
  import Toggle from "../../lib/Toggle.svelte";

  const { now } = $derived(settings);
  const fade = $derived(now.crossfade ? plural(now.crossfade, "second") : "Off");
  const quality = $derived(now.quality
    ? `Anything above ${now.quality} kbps is converted by Jellyfin, which uses less data.`
    : "Files play as they are, and are converted only if this browser can't play them.");
</script>

<h2>Sound</h2>
<div class="box">
  <Option label="Volume levelling" note="Keeps quiet and loud music at a similar volume. Automatic goes by album when one plays in order.">
    <Pick label="Volume levelling" options={[["auto", "Automatic"], ["song", "Song"], ["album", "Album"], ["off", "Off"]]} value={now.levelling} onpick={value => settings.set("levelling", value)} />
  </Option>
  {#if playback.canExact}
    <Option label="Crossfade" value={fade} note="Songs that follow each other on an album are never faded.">
      <Slide label="Crossfade" min={0} max={12} step={1} value={now.crossfade} ends={["Off", "12 seconds"]} says={fade} onslide={value => settings.set("crossfade", value)} />
    </Option>
    <Option label="Exact gapless" note="Removes the last trace of a gap between album songs. Uses about 90 MB more memory per song, and starts with the next one.">
      <Toggle label="Exact gapless" on={now.exact} onflip={on => settings.set("exact", on)} />
    </Option>
  {:else}
    <Option label="Crossfade and exact gapless" note="iPhones and iPads allow only one song at a time.">Not on this device</Option>
  {/if}
</div>

<h2>Streaming</h2>
<div class="box">
  <Option label="Highest quality (kbps)" note={quality}>
    <Pick label="Highest quality" options={QUALITIES.map(kbps => [kbps, kbps ? String(kbps) : "Original"] as const)} value={now.quality} onpick={value => settings.set("quality", value)} />
  </Option>
  <Option label="Similar songs to add" note="How many each press of Add similar songs puts in the queue.">
    <Pick label="Similar songs to add" options={SIMILAR.map(count => [count, String(count)] as const)} value={now.similar} onpick={value => settings.set("similar", value)} />
  </Option>
</div>
