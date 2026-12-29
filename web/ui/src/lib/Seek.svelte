<!-- Where the song is, and going elsewhere in it. -->
<script lang="ts">
  import { playback } from "./playback.svelte";
  import { clock } from "./text";
  import type { Song } from "./types";

  /** `note` is said beside the times. */
  const { song, note = "" }: { song: Song; note?: string } = $props();
  /** Where the slider is being dragged to. */
  let dragged = $state<number | null>(null);
  const position = $derived(Math.min(dragged ?? playback.position, song.seconds));
</script>

<div class="time">
  <span>{clock(position)}</span>
  <input class="seek" type="range" min="0" max={song.seconds} step="0.1" value={position} aria-label="Position in the song" aria-valuetext={clock(position)}
    style:--at={`${song.seconds ? (position / song.seconds) * 100 : 0}%`}
    oninput={event => (dragged = event.currentTarget.valueAsNumber)}
    onchange={event => { playback.seek(event.currentTarget.valueAsNumber); dragged = null; }} />
  {#if note}<span class="soft">{note}</span>{/if}
  <span>{clock(song.seconds)}</span>
</div>

<style>
  .time { width: 100%; display: flex; align-items: center; gap: 12px; font-size: .85rem; font-variant-numeric: tabular-nums; }
  input { flex: 1; min-width: 0; }
</style>
