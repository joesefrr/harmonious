<!-- The full player: the cover, the lyrics and the queue beside each other, or one of them on phones. -->
<script lang="ts">
  import { MediaQuery } from "svelte/reactivity";
  import Heart from "../lib/Heart.svelte";
  import Icon from "../lib/Icon.svelte";
  import { itemOf, saveQueue } from "../lib/library.svelte";
  import { look } from "../lib/look.svelte";
  import { menu, say } from "../lib/notices.svelte";
  import { playback } from "../lib/playback.svelte";
  import { PARTS, type Part } from "../lib/preferences";
  import { router } from "../lib/router.svelte";
  import Seek from "../lib/Seek.svelte";
  import { settings } from "../lib/settings.svelte";
  import { coverUrl } from "../lib/text";
  import UpNext from "../lib/UpNext.svelte";
  import Visualizer from "../lib/Visualizer.svelte";
  import Words from "../lib/Words.svelte";

  const NAMES: Record<Part, string> = { cover: "Cover", lyrics: "Lyrics", queue: "Queue" };
  const REPEATS = { off: "Repeat off", all: "Repeat the queue", one: "Repeat this song" } as const;

  // The same as in the styles below.
  const phone = new MediaQuery("(max-width: 760px), (max-height: 500px) and (min-width: 560px)");

  const song = $derived(playback.current?.song ?? null);
  const item = $derived(song && itemOf(song));
  const showing = $derived((part: Part) => (phone.current ? look.part === part : settings.now.parts.includes(part)));
  const canVisualize = $derived(playback.canVisualize && !look.calm);
  const style = $derived(canVisualize ? settings.now.visualizer : "off");
  const styleName = $derived(`Visualizer: ${settings.now.visualizer}`);
  const note = $derived(playback.waiting ? "Loading…" : playback.converted ? "Converted by Jellyfin" : "");
  const loudness = $derived(playback.muted ? 0 : playback.volume);

  let sleeve = $state<HTMLElement | null>(null);
  let stage = $state<HTMLElement>();
  let deck = $state<HTMLElement>();
  /** Whether the visualizer has the window to itself. */
  let alone = $state(false);

  const close = () => router.back("/");

  function keys(event: KeyboardEvent) {
    // A menu that is open, or a song being dragged, is let go of first.
    if (event.key !== "Escape" || event.defaultPrevented) return;
    if (alone) void leaveAlone();
    else close();
  }

  function choose(part: Part) {
    if (phone.current) look.part = part;
    else look.togglePart(part);
  }

  function changeVisualizer() {
    look.nextVisualizer();
    // Said, as nothing moves to show the change while the music is paused.
    say(styleName);
  }

  function goAlone() {
    alone = true;
    // Where the browser won't, it still fills the window.
    document.documentElement.requestFullscreen?.().catch(() => {});
  }

  async function leaveAlone() {
    alone = false;
    if (document.fullscreenElement) await document.exitFullscreen().catch(() => {});
  }

  $effect(() => {
    // Without the visualizer or a song there would be nothing left on screen.
    if (alone && (style === "off" || !song)) void leaveAlone();
  });
  $effect(() => () => {
    if (document.fullscreenElement) void document.exitFullscreen().catch(() => {});
  });

  function openOptions(button: HTMLElement) {
    const choices = [{ label: "Playback settings", act: () => router.go("/settings/playback") }];
    if (canVisualize) choices.push({ label: "Visualizer settings", act: () => router.go("/settings/visualizer") });
    if (song) choices.push({ label: "Save the queue as a playlist…", act: saveQueue });
    choices.push({ label: "Stop and empty the queue", act: () => { void playback.stop(); close(); } });
    menu.open(choices, button);
  }
</script>

<svelte:window onkeydown={keys} />
<svelte:document onfullscreenchange={() => { if (!document.fullscreenElement) alone = false; }} />
<svelte:head><title>{song && playback.playing ? `${song.title}: Harmonious` : "Player: Harmonious"}</title></svelte:head>

<section class={["full", { ring: style === "ring", alone }]} aria-label="Player">
  {#if song && style !== "off" && stage && deck}
    <Visualizer {style} cover={song.cover} {alone} faint={showing("lyrics")} {sleeve} {stage} {deck} />
  {/if}

  <header>
    <div class="capsule tools" {@attach look.pane}>
      <button class="icon" aria-label="Close the player" title="Close the player" onclick={close}><Icon name="down" /></button>
    </div>
    <div class="parts capsule" role="group" aria-label="Show" {@attach look.pane}>
      {#each PARTS as part (part)}<button aria-pressed={showing(part)} onclick={() => choose(part)}>{NAMES[part]}</button>{/each}
    </div>
    <div class="capsule tools" {@attach look.pane}>
      {#if canVisualize}<button class="icon" aria-label={styleName} title={styleName} onclick={changeVisualizer}><Icon name="visualizer" /></button>{/if}
      {#if song && style !== "off"}<button class="icon wide" aria-label="Only the visualizer, on the full screen" title="Only the visualizer" onclick={goAlone}><Icon name="full" /></button>{/if}
      <button class="icon" aria-label="Playback options" title="Playback options" aria-haspopup="menu" onclick={event => openOptions(event.currentTarget)}><Icon name="tune" /></button>
    </div>
  </header>

  {#if song}
    <div class="stage" bind:this={stage}>
      {#if showing("cover")}
        <div class="sleeve">
          <div class="pic" bind:this={sleeve}>{#if song.cover}<img src={coverUrl(song.cover, 520)} alt="" />{/if}</div>
          <div class="what">
            <h1>{song.title}</h1>
            <p class="soft">
              {#if item?.artistId}<a class="link" href={`/artist/${item.artistId}`} data-key="artist">{song.artist}</a>{:else}{song.artist}{/if}
              {#if song.album}·
                {#if song.albumId}<a class="link" href={`/album/${song.albumId}`} data-key="album">{song.album}</a>{:else}{song.album}{/if}
              {/if}
            </p>
          </div>
        </div>
      {/if}
      {#if showing("lyrics")}
        <div class="lyrics">{#key song.id}<Words id={song.id} centered={!phone.current && !showing("cover")} />{/key}</div>
      {/if}
      {#if showing("queue")}<div class="queue"><UpNext /></div>{/if}
    </div>

    <div class="deck" bind:this={deck} {@attach look.pane}>
      {#if playback.trouble}<p class="error" role="alert">{playback.trouble}</p>{/if}
      <Seek {song} {note} />
      <div class="keys">
        <div>
          {#if phone.current || !showing("cover")}
            <div class="mini"><div class="name cut">{song.title}</div><div class="by soft cut">{song.artist}</div></div>
          {/if}
          {#if item}<Heart {item} />{/if}
        </div>
        <div>
          <button class="icon mode" aria-pressed={playback.shuffled} aria-label="Shuffle" title={playback.shuffled ? "Shuffle on" : "Shuffle off"} onclick={() => playback.toggleShuffle()}><Icon name="shuffle" /></button>
          <button class="icon" aria-label="Previous" title="Previous" onclick={() => playback.previous()}><Icon name="prev" /></button>
          <button class="icon toggle" aria-label={playback.playing ? "Pause" : "Play"} onclick={() => playback.toggle()}><Icon name={playback.playing ? "pause" : "play"} /></button>
          <button class="icon" aria-label="Next" title="Next" onclick={() => playback.next()}><Icon name="next" /></button>
          <button class={["icon mode", { one: playback.repeat === "one" }]} aria-pressed={playback.repeat !== "off"} aria-label={REPEATS[playback.repeat]} title={REPEATS[playback.repeat]} onclick={() => playback.cycleRepeat()}><Icon name="repeat" /></button>
        </div>
        <div>
          {#if playback.hasVolume}
            <button class="icon" aria-label={loudness ? "Mute" : "Unmute"} title={loudness ? "Mute" : "Unmute"} onclick={() => playback.toggleMute()}><Icon name={loudness ? "sound" : "mute"} /></button>
            <input class="seek volume" type="range" min="0" max="1" step="0.01" value={loudness} aria-label="Volume" aria-valuetext={`${Math.round(loudness * 100)}%`}
              style:--at={`${loudness * 100}%`} oninput={event => playback.setVolume(event.currentTarget.valueAsNumber)} />
          {/if}
        </div>
      </div>
    </div>
  {:else}
    <div class="empty"><h1>Nothing is playing</h1><a class="btn main" href="/library/albums">Find something to play</a></div>
  {/if}
  {#if alone}<button class="leave" aria-label="Back to the player" title="Back to the player" onclick={leaveAlone}></button>{/if}
</section>

<style>
  .full { position: fixed; inset: 0; z-index: 15; display: flex; flex-direction: column; gap: 18px; padding: calc(18px + var(--safe-top)) var(--side) calc(22px + var(--safe-bottom)); background: rgba(8,6,16,.38); animation: up .55s var(--ease); }
  /* What has a place on screen keeps it, as the ring goes around the cover. */
  .alone header, .alone .deck, .alone .lyrics, .alone .queue, .alone .what { visibility: hidden; }
  .leave { position: absolute; inset: 0; z-index: 2; cursor: default; }
  .leave:focus-visible { outline-offset: -4px; }
  @keyframes up { from { opacity: 0; transform: translateY(50px); } }

  header { display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; }
  .tools { display: flex; padding: 3px; justify-self: start; }
  .tools:last-child { justify-self: end; }
  .parts { display: flex; gap: 4px; padding: 5px; }
  .parts button { min-height: 40px; padding: 0 18px; border-radius: 99px; font-weight: 600; font-size: .95rem; color: rgba(255,255,255,.85); transition: background .2s; }
  .parts button:hover { background: rgba(255,255,255,.12); }
  .parts button[aria-pressed=true] { background: rgba(255,255,255,.24); color: #fff; box-shadow: inset 0 1px 1px rgba(255,255,255,.45); }

  .stage { flex: 1; min-height: 0; display: flex; gap: 44px; align-items: stretch; justify-content: center; }
  .sleeve { flex: 1 1 0; min-width: 0; display: flex; flex-direction: column; justify-content: center; align-items: center; gap: 22px; text-align: center; }
  .sleeve .pic { width: min(100%, 50vh, 520px); aspect-ratio: 1; flex: 0 1 auto; min-height: 0; transition: border-radius .5s var(--ease), scale .5s var(--ease); }
  /* Makes room for the bars around it. */
  .ring .sleeve .pic { border-radius: 50%; scale: .74; }
  .what { max-width: 100%; }
  h1 { font-size: clamp(1.7rem, 2.8vw, 2.7rem); font-weight: 700; letter-spacing: -.025em; line-height: 1.08; margin-bottom: 8px; text-wrap: balance; overflow-wrap: anywhere; }
  .what h1 { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; line-clamp: 2; overflow: hidden; padding-bottom: .08em; }
  .lyrics { flex: 1.15 1 0; min-width: 0; }
  .queue { flex: 0 1 390px; min-width: 0; }

  .deck { display: grid; gap: 4px; padding: 14px 22px 12px; border-radius: calc(34px * var(--round)); }
  .keys { display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; gap: 16px; }
  .keys > div { display: flex; align-items: center; gap: 6px; min-width: 0; }
  .keys > :last-child { justify-content: flex-end; }
  .mini { min-width: 0; margin-right: 8px; }
  .toggle { width: 60px; height: 60px; margin: 0 6px; background: #fff; color: #0b0912; }
  .toggle:hover { background: #fff; }
  .mode[aria-pressed=false] { opacity: .72; }
  .mode[aria-pressed=true] { background: rgba(255,255,255,.24); }
  .one { position: relative; }
  .one::after { content: "1"; position: absolute; font-size: .62rem; font-weight: 800; }
  .volume { width: 110px; }
  .empty { flex: 1; display: grid; place-content: center; justify-items: center; gap: 20px; text-align: center; }

  @media (max-width: 1100px) { .stage { gap: 24px; } .queue { flex-basis: 320px; } }
  /* One part at a time, with the controls always under the thumb. */
  @media (max-width: 760px), (max-height: 500px) and (min-width: 560px) {
    .full { padding: calc(12px + var(--safe-top)) max(14px, var(--safe-side)) var(--foot); gap: 12px; }
    header { display: flex; justify-content: space-between; gap: 6px; }
    .tools .icon { width: 40px; }
    .tools .wide { display: none; }
    .parts { gap: 0; }
    .parts button { padding: 0 clamp(5px, 5vw - 10.5px, 11px); font-size: min(.86rem, 3.8vw); }
    .sleeve .pic { width: min(84vw, 42vh); }
    .what { display: none; }
    .queue { flex: 1 1 100%; }
    .deck { padding: 16px 16px 10px; gap: 8px; }
    .keys { grid-template-columns: minmax(0, 1fr); gap: 6px; }
    .keys > :nth-child(2) { justify-content: space-between; }
    .keys > :last-child { display: none; }
    .mini { flex: 1; }
  }
  /* On its side, the controls go beside the cover, lyrics or queue. */
  @media (max-height: 500px) and (min-width: 560px) {
    .full { display: grid; grid-template: auto minmax(0, 1fr) / minmax(0, 1fr) minmax(290px, 44%); gap: 10px 16px; }
    header, .empty { grid-column: 1 / -1; }
    .stage { min-width: 0; }
    .sleeve .pic { width: min(100%, 100vh - 100px); }
    .deck { align-self: center; }
  }
  /* The narrowest phones. */
  @media (max-width: 340px) { header { gap: 3px; } .tools .icon { width: 34px; } }
</style>
