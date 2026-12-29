<script lang="ts">
  import type { Account } from "../../lib/api";
  import { look } from "../../lib/look.svelte";
  import { menu, say } from "../../lib/notices.svelte";
  import Option from "../../lib/Option.svelte";
  import { session } from "../../lib/session.svelte";
  import { settings } from "../../lib/settings.svelte";
  import { explain } from "../../lib/text";

  const { account }: { account: Account } = $props();

  const signOut = () => void session.end().catch(failure => say(explain(failure)));

  function reset(button: HTMLElement) {
    menu.open([
      {
        label: "Yes, reset everything",
        act: () => {
          settings.reset();
          look.resetGlass();
          say("Everything is as it was at first");
        },
      },
      { label: "Cancel", act: () => {} },
    ], button);
  }
</script>

<h2>Account</h2>
<div class="box">
  <div class="who">
    <b>{(account.userName[0] ?? "?").toUpperCase()}</b>
    <div><div class="name cut">{account.userName}</div><div class="by soft cut">{account.serverName}</div></div>
    <button class="btn" onclick={signOut}>Sign out</button>
  </div>
</div>
<h2>Your settings</h2>
<p class="soft">Changes are saved as you make them. They belong to your account on this server, so they follow you to other browsers.</p>
<div class="box">
  <Option label="Reset everything" note="Brings back the original look, layout, playback and shortcuts. Saved themes are kept.">
    <button class="btn" aria-haspopup="menu" onclick={event => reset(event.currentTarget)}>Reset…</button>
  </Option>
</div>

<style>
  .who { display: flex; align-items: center; gap: 18px; padding: 16px 0; }
  .who > div { flex: 1; min-width: 0; }
  b { flex: none; width: 60px; height: 60px; border-radius: 50%; display: grid; place-items: center; font-size: 1.5rem; background: linear-gradient(140deg, #8f6bff, #ff5d94); }
</style>
