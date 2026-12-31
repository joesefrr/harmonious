<!-- The queue. Songs are dragged by their grip, or moved with the arrow keys on it. -->
<script lang="ts">
  import { tick, untrack } from "svelte";
  import Cover from "./Cover.svelte";
  import { dropPlace, shiftOf } from "./dragging";
  import Icon from "./Icon.svelte";
  import { aboutItem, addSimilar, itemOf, saveQueue } from "./library.svelte";
  import { look } from "./look.svelte";
  import { menu, type Choice } from "./notices.svelte";
  import { playback } from "./playback.svelte";
  import type { Entry } from "./queue";
  import { plural } from "./text";

  /** How near an edge a dragged song makes the queue scroll, and how far per picture. */
  const EDGE = 40, SCROLL = 9;
  /** How much of the songs before the current one stays in view. */
  const ABOVE = 60;

  let list: HTMLElement;
  let drag = $state.raw<{ key: number; from: number; to: number; moved: number; pitch: number } | null>(null);
  let pointer = 0, grabbed = 0, frame = 0;

  const { entries, current } = $derived(playback);
  const place = $derived(current ? entries.indexOf(current) : -1);

  // Also when this appears.
  $effect(() => {
    if (current && !untrack(() => drag)) untrack(() => (list.scrollTop = (rowAt(place)?.offsetTop ?? 0) - ABOVE));
  });
  $effect(() => () => cancelAnimationFrame(frame));

  const rowAt = (index: number) => list.children[index] as HTMLElement | undefined;

  function lift(event: PointerEvent & { currentTarget: HTMLElement }, entry: Entry, from: number) {
    if (event.button) return;
    event.preventDefault();
    event.currentTarget.setPointerCapture(event.pointerId);
    pointer = event.clientY;
    // From the top of the list's content, so that scrolling counts as moving.
    grabbed = pointer + list.scrollTop;
    drag = { key: entry.key, from, to: from, moved: 0, pitch: rowAt(from)!.offsetHeight };
    cancelAnimationFrame(frame);
    frame = requestAnimationFrame(follow);
  }

  function follow() {
    if (!drag) return;
    const { top, bottom } = list.getBoundingClientRect();
    if (pointer < top + EDGE) list.scrollTop -= SCROLL;
    else if (pointer > bottom - EDGE) list.scrollTop += SCROLL;
    // Kept within the queue, or dragging past its end would make it longer.
    const { from, pitch } = drag, last = entries.length - 1;
    const moved = Math.min(Math.max(pointer + list.scrollTop - grabbed, -from * pitch), (last - from) * pitch);
    if (moved !== drag.moved) drag = { ...drag, moved, to: dropPlace(from, moved, pitch, entries.length) };
    frame = requestAnimationFrame(follow);
  }

  function drop(keep: boolean) {
    const held = drag;
    drag = null;
    cancelAnimationFrame(frame);
    // The queue may have changed under the finger.
    if (keep && held && held.to !== held.from && entries[held.from]?.key === held.key) playback.move(held.from, held.to);
  }

  /** Puts the keyboard on a button of a row, which may just have moved. */
  async function focusOn(index: number, button: ".grip" | ".more") {
    await tick();
    const row = rowAt(index);
    row?.querySelector<HTMLElement>(button)?.focus({ preventScroll: true });
    row?.scrollIntoView({ block: "nearest" });
  }

  function shift(from: number, to: number, button: ".grip" | ".more") {
    if (!entries[to]) return;
    playback.move(from, to);
    void focusOn(to, button);
  }

  function keys(event: KeyboardEvent, index: number) {
    if (event.key === "ArrowUp") shift(index, index - 1, ".grip");
    else if (event.key === "ArrowDown") shift(index, index + 1, ".grip");
    else return;
    event.preventDefault();
  }

  /** Escape lets go of a dragged song. Without one, it is for others. */
  function escape(event: KeyboardEvent) {
    if (event.key !== "Escape" || !drag) return;
    event.preventDefault();
    drop(false);
  }

  function openMenu(entry: Entry, at: HTMLElement | MouseEvent) {
    // Looked up when chosen, as the song may have ended or moved while the menu was open.
    const now = () => playback.entries.indexOf(entry), index = now(), item = itemOf(entry.song);
    const choices: Choice[] = [{ label: "Play", act: () => playback.playAt(now()) }];
    if (index > 0) choices.push({ label: "Move up", act: () => shift(now(), now() - 1, ".more") });
    if (index < entries.length - 1) choices.push({ label: "Move down", act: () => shift(now(), now() + 1, ".more") });
    choices.push({
      label: "Remove from queue",
      act: () => {
        const from = now();
        if (from < 0) return;
        playback.remove(from);
        void focusOn(Math.min(from, playback.entries.length - 1), ".more");
      },
    });
    menu.open([...choices, ...(item ? aboutItem(item) : [])], at);
  }
</script>

<svelte:window onkeydowncapture={escape} />

<aside class="dense" aria-label="Queue" {@attach look.pane}>
  <header>
    <h2>Queue · {plural(entries.length, "song")}</h2>
    <button class="icon" aria-label="Add similar songs" title="Add similar songs" onclick={addSimilar}><Icon name="similar" /></button>
    <button class="icon" aria-label="Save the queue as a playlist" title="Save the queue as a playlist" onclick={saveQueue}><Icon name="playlistAdd" /></button>
  </header>
  <ol class={{ dragging: drag }} bind:this={list}>
    {#each entries as entry, n (entry.key)}
      <li class={["item", { now: n === place, gone: n < place, held: drag?.key === entry.key }]}
        style:transform={drag ? `translateY(${n === drag.from ? drag.moved : shiftOf(n, drag.from, drag.to) * drag.pitch}px)` : undefined}
        oncontextmenu={event => { event.preventDefault(); openMenu(entry, event); }}>
        <button class="open" data-key={`queue ${entry.key}`} aria-label={`Play ${entry.song.title}, ${entry.song.artist}`} aria-current={n === place ? "true" : undefined} onclick={() => playback.playAt(n)}></button>
        <Cover cover={entry.song.cover} width={44} now={n === place} />
        <div class="text"><div class="name cut">{entry.song.title}</div><div class="by soft cut">{entry.song.artist}</div></div>
        <button class="icon more" aria-label={`More for ${entry.song.title}`} aria-haspopup="menu" onclick={event => openMenu(entry, event.currentTarget)}><Icon name="more" /></button>
        <button class="icon grip" aria-label={`Move ${entry.song.title}, with the up and down arrows`} title="Drag to move"
          onpointerdown={event => lift(event, entry, n)} onpointermove={event => (pointer = event.clientY)} onpointerup={() => drop(true)} onpointercancel={() => drop(false)}
          onkeydown={event => keys(event, n)}><Icon name="grip" /></button>
      </li>
    {/each}
  </ol>
</aside>

<style>
  aside { height: 100%; display: flex; flex-direction: column; border-radius: calc(32px * var(--round)); }
  header { display: flex; align-items: center; padding: 12px 10px 6px 22px; }
  h2 { flex: 1; font-weight: 650; }
  ol { position: relative; flex: 1; min-height: 0; overflow-y: auto; list-style: none; padding: 0 8px 12px; scrollbar-width: thin; scrollbar-color: rgba(255,255,255,.35) transparent; }
  /* Rows that are out of sight cost next to nothing this way, however long the queue is. */
  li { height: calc(max(44px, 2.8rem) + 12px); display: flex; align-items: center; gap: 12px; padding: 6px 4px 6px 8px; border-radius: calc(18px * var(--round)); content-visibility: auto; }
  li:focus-within { background: rgba(255,255,255,.12); }
  @media (hover: hover) { li:hover { background: rgba(255,255,255,.12); } }
  li.now { background: rgba(255,255,255,.17); }
  li.gone { opacity: .72; }
  .dragging li { transition: transform .18s var(--ease); }
  .dragging .held { z-index: 3; opacity: 1; background: rgb(110,106,124); transition: none; }
  li > :global(.pic) { width: 44px; height: 44px; flex: none; border-radius: calc(11px * var(--round)); box-shadow: none; }
  .open { border-radius: calc(18px * var(--round)); outline-offset: -3px; }
  .text { flex: 1; min-width: 0; }
  li .icon { position: relative; z-index: 2; width: 38px; }
  li .icon:focus-visible { outline-offset: -3px; }
  li .more { background: none; opacity: 1; }
  li .more:hover { background: rgba(255,255,255,.16); }
  .grip { cursor: grab; touch-action: none; }
  .dragging .grip { cursor: grabbing; }
</style>
