<script lang="ts">
  import { onMount } from "svelte";
  import { copy, getAlbums, getTracks, type Album, type Track } from "../lib/api";
  import Bars from "../lib/Bars.svelte";
  import { createPlayer, type Method, type Player } from "../lib/player";

  const methods: [Method, string, string][] = [
    ["simple", "Simple", "One player and untouched sound. No visualizer, levelling only on computers, and a short gap."],
    ["handover", "Handover", "Two players taking turns. The likely default."],
    ["exact", "Exact", "Whole songs decoded in memory and joined perfectly. Uses much more memory."],
  ];

  let albums = $state.raw<Album[]>([]);
  let problem = $state("");
  let search = $state("");
  let chosen = $state("chord");
  let method = $state<Method>("handover");
  let levelling = $state(true);
  let analyse = $state(true);
  let lead = $state(0);

  let player = $state.raw<Player | null>(null);
  let tracks = $state.raw<Track[]>([]);
  let song = $state(-1);
  let paused = $state(false);
  let position = $state(0);

  let log = $state<string[]>([]);
  let area = $state<HTMLTextAreaElement>();
  let copied = $state(false);

  const album = $derived(albums.find(a => a.id === chosen));

  function note(text: string) {
    const where = document.hidden ? " (locked or in the background)" : "";
    log.push(`${new Date().toLocaleTimeString([], { hour12: false })} ${text}${where}`);
    copied = false;
  }

  async function find() {
    try {
      const found = await getAlbums(search);
      albums = found.albums;
      problem = found.problem ?? "";
    } catch (e) {
      problem = (e as Error).message;
    }
    if (!albums.some(a => a.id === chosen)) chosen = albums[0]?.id ?? "";
  }

  // Loaded ahead of the tap on Play, as phones only allow sound that starts straight from a tap.
  $effect(() => {
    const id = chosen;
    tracks = [];
    if (!id) return;
    getTracks(id).then(
      found => { if (id === chosen) tracks = found; },
      e => { if (id === chosen) problem = e.message; },
    );
  });

  onMount(() => {
    note(navigator.userAgent);
    void find();
    // Tells iPhones that this is music, so that it plays on when locked or muted.
    const session = (navigator as { audioSession?: { type: string } }).audioSession;
    if (session) session.type = "playback";

    const seen = () => { if (player) note(document.hidden ? "Left the page" : "Came back to the page"); };
    document.addEventListener("visibilitychange", seen);
    const clock = setInterval(() => (position = player?.position() ?? 0), 500);
    return () => {
      document.removeEventListener("visibilitychange", seen);
      clearInterval(clock);
      player?.stop();
    };
  });

  function play() {
    player?.stop();
    const list = tracks, name = album?.name ?? "";
    const settings = [levelling && "levelling", analyse && method !== "simple" && "visualizer", method === "handover" && `lead ${lead} ms`].filter(Boolean).join(", ");
    note(`— ${name}: ${method}${settings ? ` (${settings})` : ""}`);
    const made = createPlayer(list, { method, levelling, analyse, lead }, note, status => {
      if (status.song !== song && status.song >= 0) {
        note(`Song ${status.song + 1} started`);
        if ("mediaSession" in navigator) {
          navigator.mediaSession.metadata = new MediaMetadata({
            title: list[status.song]!.title, artist: album?.by ?? "", album: name,
            artwork: album?.cover ? [{ src: album.cover }] : [],
          });
        }
      }
      song = status.song;
      paused = status.paused;
      if ("mediaSession" in navigator) navigator.mediaSession.playbackState = song < 0 ? "none" : paused ? "paused" : "playing";
      if (song < 0) player = null;
    });
    player = made;
    if ("mediaSession" in navigator) {
      navigator.mediaSession.setActionHandler("play", () => made.pause(false));
      navigator.mediaSession.setActionHandler("pause", () => made.pause(true));
      navigator.mediaSession.setActionHandler("nexttrack", () => made.next());
    }
    made.start();
  }

  const clockTime = (s: number) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, "0")}`;
</script>

<svelte:head><title>Sound test: Harmonious</title></svelte:head>

<main>
  <p><a href="/">Prototype</a></p>
  <h1>Sound test</h1>
  {#if problem}<p class="bad" role="alert">{problem}</p>{/if}

  <section>
    <h2>Album</h2>
    <form onsubmit={e => { e.preventDefault(); void find(); }}>
      <input type="search" bind:value={search} placeholder="Find an album" aria-label="Find an album" />
      <button class="btn">Search</button>
    </form>
    <select bind:value={chosen} disabled={!!player} aria-label="Album">
      {#each albums as a (a.id)}<option value={a.id}>{a.name} · {a.by}</option>{/each}
    </select>
  </section>

  <section>
    <fieldset class="choice" disabled={!!player}>
      <legend><h2>Method</h2></legend>
      {#each methods as [id, name] (id)}
        <label><input type="radio" name="method" value={id} bind:group={method} />{name}</label>
      {/each}
    </fieldset>
    <p class="soft">{methods.find(m => m[0] === method)![2]}</p>
    <label class="flip"><input type="checkbox" bind:checked={levelling} disabled={!!player} /> Even out loudness</label>
    <label class="flip"><input type="checkbox" bind:checked={analyse} disabled={!!player || method === "simple"} /> Visualizer</label>
    {#if method === "handover"}
      <label class="lead">Start the next song early by {lead} ms
        <input type="range" min="0" max="200" step="10" bind:value={lead} disabled={!!player} /></label>
    {/if}
  </section>

  <section class="now">
    <div>
      <strong>{tracks[song]?.title ?? "Nothing playing"}</strong>
      <div class="soft">{song < 0 ? `${tracks.length} songs` : `Song ${song + 1} of ${tracks.length} · ${clockTime(position)} of ${clockTime(tracks[song]?.seconds ?? 0)}`}</div>
    </div>
    <div class="buttons">
      {#if player}
        <button class="btn main" onclick={() => player?.pause(!paused)}>{paused ? "Resume" : "Pause"}</button>
        <button class="btn" onclick={() => player?.nearEnd()}>Go to the last 6 seconds</button>
        <button class="btn" onclick={() => player?.next()}>Next song</button>
        <button class="btn" onclick={() => player?.stop()}>Stop</button>
      {:else}
        <button class="btn main" onclick={play} disabled={!tracks.length}>Play</button>
      {/if}
    </div>
    {#if player?.analyser}<Bars analyser={player.analyser} />{/if}
  </section>

  <section>
    <h2>What happened</h2>
    <textarea readonly rows="12" bind:this={area} value={log.join("\n")} aria-label="Log"></textarea>
    <div class="buttons">
      <button class="btn" onclick={() => (copied = copy(area!))}>{copied ? "Copied" : "Copy"}</button>
      <button class="btn" onclick={() => (log = [])}>Clear</button>
    </div>
  </section>
</main>

<style>
  main { max-width: 720px; margin: 0 auto; padding: 32px var(--side) 60px; display: grid; gap: 18px; }
  section { display: grid; gap: 12px; padding: 20px; border-radius: 22px; background: rgba(255,255,255,.07); min-width: 0; }
  form, .buttons { display: flex; flex-wrap: wrap; gap: 10px; }
  form input { flex: 1; min-width: 0; }
  form input, select { min-height: 46px; padding: 0 16px; border-radius: 14px; border: 1px solid rgba(255,255,255,.2); background: #1c1926; width: 100%; }
  form input { width: auto; }
  legend { margin-bottom: 12px; }
  .lead { display: grid; gap: 6px; }
  .bad { padding: 14px 18px; border-radius: 16px; background: rgba(255,90,90,.22); }
  textarea { width: 100%; padding: 12px; border-radius: 14px; border: 1px solid rgba(255,255,255,.2); background: rgba(0,0,0,.35); color: #fff; font: .85rem/1.5 ui-monospace, monospace; resize: vertical; }
</style>
