<!-- The queue and the player's options on a plain page, until W4 brings the real player. -->
<script lang="ts">
  import { onMount } from "svelte";
  import { getAlbums, getSongs, type Album, type Song } from "../lib/api";
  import { playback } from "../lib/playback.svelte";

  let albums = $state.raw<Album[]>([]);
  let songs = $state.raw<Song[]>([]);
  let search = $state("");
  let chosen = $state("");
  let problem = $state("");
  let signedOut = $state(false);
  /** Where the slider is being dragged to. */
  let dragged = $state<number | null>(null);

  const song = $derived(playback.current?.song ?? null);
  const position = $derived(dragged ?? playback.position);
  const repeats = { off: "Repeat: off", all: "Repeat: all", one: "Repeat: this song" };
  const explain = (failure: unknown) => (failure instanceof Error ? failure.message : String(failure));
  const clock = (s: number) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, "0")}`;

  async function find() {
    problem = "";
    try {
      const found = await getAlbums(search);
      signedOut = !found.connected;
      problem = found.problem ?? "";
      // The built-in test sounds are for the test page only.
      albums = found.albums.filter(album => album.id.length === 32);
      chosen = albums[0]?.id ?? "";
    } catch (failure) {
      problem = explain(failure);
    }
  }
  onMount(find);

  // Loaded ahead of the click on Play, as some browsers only allow sound straight after one.
  $effect(() => {
    const album = chosen;
    songs = [];
    if (!album) return;
    getSongs(album, playback.can).then(
      found => { if (album === chosen) songs = found; },
      failure => { if (album === chosen) problem = explain(failure); },
    );
  });
</script>

<svelte:head><title>{song && playback.playing ? `${song.title}: Harmonious` : "Queue and playback: Harmonious"}</title></svelte:head>

<div class="listen">
  <h1>Queue and playback</h1>
  {#if signedOut}<p class="bad" role="alert">You are signed out. <a href="/">Sign in</a></p>{/if}
  {#if problem}<p class="bad" role="alert">{problem}</p>{/if}

  <section>
    <h2>Album</h2>
    <form onsubmit={e => { e.preventDefault(); void find(); }}>
      <input type="search" bind:value={search} placeholder="Find an album" aria-label="Find an album" />
      <button class="btn">Search</button>
    </form>
    <select bind:value={chosen} aria-label="Album">
      {#each albums as album (album.id)}<option value={album.id}>{album.name} · {album.by}</option>{/each}
    </select>
    <div class="buttons">
      <button class="btn main" disabled={!songs.length} onclick={() => playback.play(songs, 0, false)}>Play</button>
      <button class="btn" disabled={!songs.length} onclick={() => playback.play(songs, Math.floor(Math.random() * songs.length), true)}>Shuffle</button>
      <button class="btn" disabled={!songs.length} onclick={() => playback.playNext(songs)}>Play next</button>
      <button class="btn" disabled={!songs.length} onclick={() => playback.add(songs)}>Add to queue</button>
    </div>
  </section>

  <section>
    <div class="now">
      {#if song?.cover}<img src={`${song.cover}&width=192`} alt="" />{/if}
      <div>
        <strong>{song?.title ?? "Nothing playing"}</strong>
        {#if song}
          <div class="soft">{[song.artist, song.album].filter(Boolean).join(" · ")}</div>
          <div class="soft">{playback.waiting ? "Loading…" : playback.converted ? "Converted by Jellyfin" : "Original file"}</div>
        {/if}
      </div>
    </div>
    {#if playback.trouble}<p class="bad" role="alert">{playback.trouble}</p>{/if}
    {#if song}
      <div class="time">
        <span>{clock(position)}</span>
        <input type="range" min="0" max={song.seconds} step="0.1" value={position} aria-label="Position" aria-valuetext={clock(position)}
          oninput={e => (dragged = e.currentTarget.valueAsNumber)}
          onchange={e => { playback.seek(e.currentTarget.valueAsNumber); dragged = null; }} />
        <span>{clock(song.seconds)}</span>
      </div>
      <div class="buttons">
        <button class="btn" onclick={() => playback.previous()}>Previous</button>
        <button class="btn main" onclick={() => playback.toggle()}>{playback.playing ? "Pause" : "Play"}</button>
        <button class="btn" onclick={() => playback.next()}>Next</button>
        <button class="btn" aria-pressed={playback.shuffled} onclick={() => playback.toggleShuffle()}>Shuffle: {playback.shuffled ? "on" : "off"}</button>
        <button class="btn" onclick={() => playback.cycleRepeat()}>{repeats[playback.repeat]}</button>
        <button class="btn" onclick={() => playback.stop()}>Stop</button>
      </div>
    {/if}
    <label class="flip"><input type="checkbox" checked={playback.levelling} onchange={e => playback.setLevelling(e.currentTarget.checked)} /> Even out loudness</label>
    {#if playback.canExact}
      <label class="flip"><input type="checkbox" checked={playback.exact} onchange={e => playback.setExact(e.currentTarget.checked)} /> Exact gapless, from the next song on (uses more memory)</label>
    {/if}
  </section>

  {#if playback.entries.length}
    <section>
      <h2>Queue</h2>
      <ol>
        {#each playback.entries as entry, n (entry.key)}
          <li class={{ current: entry === playback.current }}>
            <button class="song" aria-current={entry === playback.current} onclick={() => playback.playAt(n)}>{entry.song.title}</button>
            <button class="small" aria-label={`Move ${entry.song.title} up`} disabled={!n} onclick={() => playback.move(n, n - 1)}>↑</button>
            <button class="small" aria-label={`Move ${entry.song.title} down`} disabled={n === playback.entries.length - 1} onclick={() => playback.move(n, n + 1)}>↓</button>
            <button class="small" aria-label={`Remove ${entry.song.title}`} onclick={() => playback.remove(n)}>×</button>
          </li>
        {/each}
      </ol>
    </section>
  {/if}
</div>

<style>
  .listen { max-width: 720px; margin: 0 auto; padding: 112px var(--side) 120px; display: grid; gap: 18px; grid-template-columns: minmax(0, 1fr); }
  section { display: grid; gap: 14px; padding: 20px; border-radius: 22px; background: rgba(255,255,255,.07); min-width: 0; }
  form, .buttons { display: flex; flex-wrap: wrap; gap: 10px; }
  form input, select { min-height: 46px; padding: 0 16px; border-radius: 14px; border: 1px solid rgba(255,255,255,.2); background: #1c1926; min-width: 0; }
  form input { flex: 1; }
  select { width: 100%; }
  .now { display: flex; gap: 16px; align-items: center; overflow-wrap: anywhere; }
  .now img { width: 96px; height: 96px; object-fit: cover; border-radius: 16px; flex: none; }
  .time { display: flex; gap: 12px; align-items: center; font-variant-numeric: tabular-nums; }
  .time input { flex: 1; min-width: 0; min-height: 32px; }
  ol { list-style: none; display: grid; gap: 4px; }
  li { display: flex; align-items: center; border-radius: 14px; }
  .current { background: rgba(255,255,255,.14); font-weight: 650; }
  .song { flex: 1; min-width: 0; min-height: 44px; padding: 0 14px; text-align: left; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .small { width: 44px; height: 44px; border-radius: 50%; flex: none; }
  .small:hover { background: rgba(255,255,255,.14); }
  .small:disabled { opacity: .3; cursor: default; }
  .bad { padding: 14px 18px; border-radius: 16px; background: rgba(255,90,90,.22); }
</style>
