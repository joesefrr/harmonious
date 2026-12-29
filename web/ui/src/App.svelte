<script lang="ts">
  import { untrack } from "svelte";
  import { bestLevel, glass } from "./lib/glass";
  import Logo from "./lib/Logo.svelte";
  import { router } from "./lib/router.svelte";
  import { session } from "./lib/session.svelte";
  import { isTestPage } from "./lib/views";
  import Waves from "./lib/Waves.svelte";
  import Audio from "./pages/Audio.svelte";
  import Glass from "./pages/Glass.svelte";
  import SignIn from "./pages/SignIn.svelte";
  import Shell from "./Shell.svelte";

  const testing = $derived(isTestPage(router.path));
  $effect(() => {
    if (!testing) untrack(() => void session.load());
  });
</script>

{#if testing}
  {#if router.path === "/glass"}<Glass />{:else}<Audio />{/if}
{:else if session.status?.account}
  <Shell account={session.status.account} />
{:else if session.status}
  <SignIn fixedServer={session.status.fixedServer} onsignedin={account => session.start(account)} />
{:else}
  <Waves />
  <main>
    <Logo />
    {#if session.problem}
      <div class="card pane" {@attach glass(bestLevel(), 10)}>
        <p class="error" role="alert">{session.problem}</p>
        <button class="btn main" onclick={() => session.load()}>Try again</button>
      </div>
    {/if}
  </main>
{/if}

<svelte:head>{#if !testing && session.status && !session.status.account}<title>Sign in: Harmonious</title>{/if}</svelte:head>

<style>
  main { min-height: 100vh; min-height: 100svh; display: grid; align-content: center; justify-items: center; gap: 30px; padding: 32px 16px 88px; }
  .card { width: min(430px, 100%); padding: 30px; border-radius: calc(38px * var(--round)); }
</style>
