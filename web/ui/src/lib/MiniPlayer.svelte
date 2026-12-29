<!-- What is playing, at the bottom of every page. -->
<script lang="ts">
  import { coverUrl, clock } from "./text";
  import { glass } from "./glass";
  import Icon from "./Icon.svelte";
  import { look } from "./look.svelte";
  import { playback } from "./playback.svelte";
  import type { Song } from "./types";

  const { song }: { song: Song } = $props();
  /** Where the slider is being dragged to. */
  let dragged = $state<number | null>(null);
  const position = $derived(Math.min(dragged ?? playback.position, song.seconds));
  const below = $derived(playback.trouble ?? (playback.waiting ? "Loading…" : song.artist));
</script>

<section class="player capsule" aria-label="Player" {@attach glass(look.glass, look.frost)}>
  <a class="title" href="/listen" aria-label={`Open the queue: ${song.title}, ${song.artist}`}>
    <span class={["disc", { paused: !playback.playing }]}>{#if song.cover}<img src={coverUrl(song.cover, 56)} alt="" />{/if}</span>
    <span class="info">
      <span class="name cut">{song.title}</span>
      <span class={["by cut", playback.trouble ? "error" : "soft"]} role={playback.trouble ? "alert" : undefined}>{below}</span>
    </span>
  </a>
  <div class="controls">
    <button class="icon far" aria-label="Previous" onclick={() => playback.previous()}><Icon name="prev" /></button>
    <button class="icon toggle" aria-label={playback.playing ? "Pause" : "Play"} onclick={() => playback.toggle()}><Icon name={playback.playing ? "pause" : "play"} /></button>
    <button class="icon" aria-label="Next" onclick={() => playback.next()}><Icon name="next" /></button>
  </div>
  <div class="time">
    <span>{clock(position)}</span>
    <input class="seek" type="range" min="0" max={song.seconds} step="0.1" value={position} aria-label="Position in the song" aria-valuetext={clock(position)}
      style:--at={`${song.seconds ? (position / song.seconds) * 100 : 0}%`}
      oninput={event => (dragged = event.currentTarget.valueAsNumber)}
      onchange={event => { playback.seek(event.currentTarget.valueAsNumber); dragged = null; }} />
    <span>{clock(song.seconds)}</span>
  </div>
</section>

<style>
  .player { position: fixed; z-index: 10; left: 50%; bottom: 20px; width: min(900px, calc(100vw - var(--side) * 2)); translate: -50% 0; height: 76px; padding: 0 20px 0 10px; display: flex; align-items: center; gap: 16px; animation: rise .7s var(--spring); }
  @keyframes rise { from { transform: translateY(120px); } }
  .title { flex: 1 1 226px; min-width: 0; display: flex; align-items: center; gap: 16px; border-radius: 99px; text-decoration: none; }
  .title span { display: block; }
  .disc { width: 56px; height: 56px; border-radius: 50%; overflow: hidden; flex: none; background: rgba(255,255,255,.12); box-shadow: 0 0 0 1px rgba(255,255,255,.3); animation: turn 16s linear infinite; }
  .disc.paused { animation-play-state: paused; }
  .disc img { display: block; width: 100%; height: 100%; object-fit: cover; }
  @keyframes turn { to { transform: rotate(1turn); } }
  .info { flex: 1; min-width: 0; }
  .controls { display: flex; align-items: center; gap: 2px; }
  .toggle { width: 52px; height: 52px; background: #fff; color: #0b0912; }
  .toggle:hover { background: #fff; }
  .time { flex: 1.5 1 220px; display: flex; align-items: center; gap: 12px; font-size: .85rem; font-variant-numeric: tabular-nums; }
  .time input { flex: 1; min-width: 0; }
  @media (max-width: 980px) { .time { display: none; } .player { width: min(560px, calc(100vw - 24px)); padding-right: 14px; } }
  /* The navigation is at the bottom there, and the player sits on top of it. */
  @media (max-width: 760px) {
    .player { bottom: 80px; height: 66px; width: calc(100vw - 24px); }
    .disc { width: 48px; height: 48px; }
    .far { display: none; }
    .toggle { width: 46px; height: 46px; }
  }
</style>
