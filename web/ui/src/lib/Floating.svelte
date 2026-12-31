<!-- The menu and the short messages that float over every page: see notices.svelte.ts. -->
<script lang="ts">
  import { look } from "./look.svelte";
  import { menu, message, type Choice } from "./notices.svelte";

  const EDGE = 12;

  /** Puts the menu where it was opened, but always within the window. */
  function place(box: HTMLElement) {
    const { x, y, end } = menu.place;
    const within = (at: number, size: number, room: number) => Math.max(EDGE, Math.min(at, room - size - EDGE));
    box.style.left = `${within(end ? x - box.offsetWidth : x, box.offsetWidth, innerWidth)}px`;
    box.style.top = `${within(y, box.offsetHeight, innerHeight)}px`;
    box.querySelector("button")?.focus({ preventScroll: true });
  }

  function keys(event: KeyboardEvent & { currentTarget: HTMLElement }) {
    const buttons = [...event.currentTarget.querySelectorAll("button")];
    const at = buttons.indexOf(document.activeElement as HTMLButtonElement);
    const places: Record<string, number> = { ArrowDown: at + 1, ArrowUp: at - 1 + buttons.length, Home: 0, End: buttons.length - 1 };
    const to = places[event.key];
    if (to !== undefined) buttons[to % buttons.length]?.focus();
    else if (event.key === "Escape" || event.key === "Tab") menu.close(true);
    else return;
    event.preventDefault();
  }

  function choose(choice: Choice) {
    menu.close(true);
    choice.act();
  }

  function outside(event: PointerEvent) {
    if (!(event.target instanceof Element && event.target.closest("[role=menu]"))) menu.close();
  }
</script>

<svelte:window onpointerdown={outside} onresize={() => menu.close()} />

{#if menu.choices.length}
  {#key menu.choices}
    <div class="menu dense" role="menu" tabindex="-1" onkeydown={keys} {@attach look.pane} {@attach place}>
      {#each menu.choices as choice, n (n)}
        <button role="menuitem" onclick={() => choose(choice)}>{choice.label}</button>
      {/each}
    </div>
  {/key}
{/if}

<div role="status">{#if message.text}<div class="say">{message.text}</div>{/if}</div>

<style>
  .menu { position: fixed; z-index: 30; min-width: 220px; max-height: calc(100vh - 24px); max-height: calc(100dvh - 24px); overflow-y: auto; padding: 8px; border-radius: calc(24px * var(--round)); animation: pop .35s var(--spring); }
  .menu button { display: block; width: 100%; min-height: 42px; padding: 0 16px; text-align: left; border-radius: calc(17px * var(--round)); font-weight: 500; }
  .menu button:hover, .menu button:focus-visible { background: rgba(255,255,255,.2); outline: 0; }
  .say { position: fixed; z-index: 40; left: 50%; bottom: calc(112px + var(--safe-bottom)); translate: -50% 0; width: max-content; max-width: calc(100vw - 32px); padding: 12px 22px; border-radius: 24px; background: #fff; color: #0b0912; font-weight: 600; font-size: .93rem; text-align: center; animation: pop .35s var(--spring); }
  @keyframes pop { from { opacity: 0; transform: scale(.86); } }
  /* Clear of the seek bar in the full player. */
  :global(:root:has(.full)) .say { bottom: calc(156px + var(--safe-bottom)); }
  @media (max-width: 760px) { .say { bottom: calc(148px + var(--foot)); } :global(:root:has(.full)) .say { bottom: calc(196px + var(--foot)); } }
  @media (max-height: 500px) and (min-width: 560px) { .say, :global(:root:has(.full)) .say { bottom: calc(76px + var(--foot)); } }
</style>
