<script lang="ts">
  import { homeRow } from "../../lib/home.svelte";
  import Icon from "../../lib/Icon.svelte";
  import { getPage } from "../../lib/library.svelte";
  import { getGenres } from "../../lib/api";
  import { menu, say } from "../../lib/notices.svelte";
  import Option from "../../lib/Option.svelte";
  import Pick from "../../lib/Pick.svelte";
  import type { RowChoice } from "../../lib/preferences";
  import { settings } from "../../lib/settings.svelte";
  import Slide from "../../lib/Slide.svelte";
  import { explain } from "../../lib/text";
  import Toggle from "../../lib/Toggle.svelte";

  const { now } = $derived(settings);
  const listed = $derived(now.rows.map(row => ({ row, title: homeRow(row).title })));
  /** Which row is being dragged, and over which one it is. */
  let held = $state(-1), over = $state(-1);

  const rows = () => $state.snapshot(now.rows) as RowChoice[];

  function move(from: number, to: number) {
    const all = rows(), row = all[from];
    if (row && all[to]) settings.set("rows", all.toSpliced(from, 1).toSpliced(to, 0, row));
  }

  const show = (at: number, on: boolean) => settings.set("rows", rows().map((row, n) => (n === at ? { ...row, on } : row)));
  const remove = (at: number) => settings.set("rows", rows().toSpliced(at, 1));

  function drop() {
    if (held >= 0 && over >= 0 && held !== over) move(held, over);
    held = over = -1;
  }

  async function addRow(button: HTMLElement) {
    try {
      const [playlists, genres] = await Promise.all([getPage({ list: "playlists", limit: 500 }), getGenres()]);
      const choice = (kind: "playlist" | "genre", { id, name }: { id: string; name: string }) => {
        const row = { id: `${kind}:${id}`, on: true, title: name };
        return { row, label: `${kind === "playlist" ? "Playlist" : "Genre"}: ${name}`, act: () => settings.set("rows", [...rows(), row]) };
      };
      const choices = [...playlists.items.map(item => choice("playlist", item)), ...genres.map(item => choice("genre", item))]
        .filter(({ row }) => !now.rows.some(({ id }) => id === row.id));
      if (choices.length) menu.open(choices, button);
      else say("There are no more playlists or genres to add");
    } catch (failure) {
      say(explain(failure));
    }
  }
</script>

<h2>Home</h2>
<div class="box">
  <Option label="Banner" note="What the large banner picks songs from.">
    <Pick label="Banner" options={[["favorites", "Favorites"], ["added", "New"], ["off", "Hidden"]]} value={now.banner} onpick={value => settings.set("banner", value)} />
  </Option>
  <Option label="Rows" note="Drag to reorder, or use the arrows." wide>
    <ul>
      {#each listed as { row, title }, n (row.id)}
        <li class={{ off: !row.on, over: n === over && n !== held }} draggable="true"
          ondragstart={event => { held = n; event.dataTransfer?.setData("text/plain", title); }}
          ondragover={event => { if (held < 0) return; event.preventDefault(); over = n; }}
          ondrop={event => { event.preventDefault(); drop(); }} ondragend={() => { held = over = -1; }}>
          <span class="cut">{title}</span>
          {#if row.id.includes(":")}<button class="icon" aria-label={`Remove ${title}`} title="Remove" onclick={() => remove(n)}><Icon name="close" /></button>{/if}
          <button class="icon" aria-label={`Move ${title} up`} title="Move up" disabled={!n} onclick={() => move(n, n - 1)}><Icon name="up" /></button>
          <button class="icon" aria-label={`Move ${title} down`} title="Move down" disabled={n === now.rows.length - 1} onclick={() => move(n, n + 1)}><Icon name="down" /></button>
          <Toggle label={`Show ${title}`} on={row.on} onflip={on => show(n, on)} />
        </li>
      {/each}
    </ul>
  </Option>
  <Option label="Add a row" note="From one of your playlists or a genre.">
    <button class="btn" aria-haspopup="menu" onclick={event => addRow(event.currentTarget)}><Icon name="plus" />Add a row</button>
  </Option>
</div>

<h2>Library</h2>
<div class="box">
  <Option label="Show music as">
    <Pick label="Show music as" options={[["list", "List"], ["grid", "Covers"]]} value={now.library} onpick={value => settings.set("library", value)} />
  </Option>
  <Option label="Cover size" note="On the home page and in the library.">
    <Slide label="Cover size" min={140} max={280} step={10} value={now.cover} ends={["Small", "Large"]} onslide={value => settings.set("cover", value)} />
  </Option>
</div>

<style>
  ul { list-style: none; display: grid; gap: 6px; }
  li { display: flex; align-items: center; min-height: 48px; padding: 2px 12px 2px 16px; border-radius: calc(16px * var(--round)); background: rgba(255,255,255,.1); cursor: grab; }
  li span { flex: 1; min-width: 0; }
  li.off span { opacity: .72; }
  li.over { background: rgba(255,255,255,.3); }
  li .icon:disabled { opacity: .25; cursor: default; }
  li :global(.toggle) { margin-left: 8px; }
</style>
