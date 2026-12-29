<script lang="ts">
  import { say } from "../../lib/notices.svelte";
  import Option from "../../lib/Option.svelte";
  import { defaults } from "../../lib/preferences";
  import { settings } from "../../lib/settings.svelte";
  import { ACTIONS, actions, canBeShortcut, keyName, plainKey, type Action, type Keys } from "../../lib/shortcuts";
  import Toggle from "../../lib/Toggle.svelte";

  const { now } = $derived(settings);
  const listed = actions.map(action => ({ action, label: ACTIONS[action].label }));
  /** Which one waits for its new key. */
  let waiting = $state<Action | null>(null);
  /** Space was just taken as the new key. Some browsers would still press the button with it. */
  let spaceTaken = false;

  /** While a new key is awaited, it must not do its old job as well. */
  function listen(event: KeyboardEvent) {
    const action = waiting;
    if (!action || ["Shift", "Control", "Alt", "Meta"].includes(event.key)) return;
    if (event.key === "Tab") {
      waiting = null;
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    if (event.key === "Escape") {
      waiting = null;
      return;
    }
    if (!canBeShortcut(event)) return say("Choose a single key other than Enter");
    const key = plainKey(event.key), other = actions.find(name => name !== action && now.keys[name] === key);
    if (other) return say(`${keyName(key)} is already used for “${ACTIONS[other].label}”`);
    settings.set("keys", { ...($state.snapshot(now.keys) as Keys), [action]: key });
    waiting = null;
    spaceTaken = key === " ";
  }

  function release(event: KeyboardEvent) {
    if (spaceTaken && event.key === " ") event.preventDefault();
    spaceTaken = false;
  }

  function restore() {
    waiting = null;
    settings.set("keys", defaults().keys);
    say("The original shortcuts are back");
  }
</script>

<svelte:window onkeydowncapture={listen} onkeyupcapture={release} />

<h2>Shortcuts</h2>
<p class="soft">Press a key's button, then the new key. Escape cancels.</p>
<div class="box">
  <Option label="Use keyboard shortcuts" note="Media keys work either way.">
    <Toggle label="Use keyboard shortcuts" on={now.useKeys} onflip={on => settings.set("useKeys", on)} />
  </Option>
  <div class={["keys", { off: !now.useKeys }]}>
    {#each listed as { action, label } (action)}
      <div>
        <span>{label}</span>
        <button class={{ waits: waiting === action }} aria-label={`${label}: ${waiting === action ? "press a key" : keyName(now.keys[action])}`}
          onclick={() => (waiting = waiting === action ? null : action)} onblur={() => { if (waiting === action) waiting = null; }}>
          {waiting === action ? "Press a key…" : keyName(now.keys[action])}
        </button>
      </div>
    {/each}
  </div>
  <div class="restore"><button class="btn" onclick={restore}>Restore the original shortcuts</button></div>
</div>

<style>
  .keys { display: grid; grid-template-columns: 1fr 1fr; column-gap: 36px; border-top: 1px solid rgba(255,255,255,.12); }
  .keys > div { display: flex; align-items: center; justify-content: space-between; gap: 12px; min-height: 58px; border-bottom: 1px solid rgba(255,255,255,.12); }
  .keys.off { opacity: .55; }
  .keys button { min-width: 58px; height: 38px; padding: 0 14px; border-radius: 12px; font-weight: 600; background: rgba(255,255,255,.16); box-shadow: inset 0 1px 1px rgba(255,255,255,.4), 0 2px 0 rgba(0,0,0,.3); }
  .keys button:hover { background: rgba(255,255,255,.26); }
  .keys .waits, .keys .waits:hover { background: #fff; color: #0b0912; }
  .restore { padding: 16px 0; }
  @media (max-width: 900px) { .keys { grid-template-columns: minmax(0, 1fr); } }
</style>
