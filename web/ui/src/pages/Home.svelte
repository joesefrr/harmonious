<!-- Signs people in, and shows who is signed in. The real home screen comes with W3. -->
<script lang="ts">
  import { getStatus, signOut, type Status } from "../lib/api";
  import { bestLevel, glass } from "../lib/glass";
  import Logo from "../lib/Logo.svelte";
  import Waves from "../lib/Waves.svelte";
  import SignIn from "./SignIn.svelte";

  const level = bestLevel();
  let status = $state<Status | null>(null);
  let problem = $state("");
  let busy = $state(false);

  const explain = (failure: unknown) => (failure instanceof Error ? failure.message : String(failure));

  async function load() {
    problem = "";
    try {
      status = await getStatus();
    } catch (failure) {
      problem = explain(failure);
    }
  }
  void load();

  async function leave() {
    busy = true;
    problem = "";
    try {
      await signOut();
      status!.account = null;
    } catch (failure) {
      problem = explain(failure);
    }
    busy = false;
  }
</script>

<svelte:head><title>{status && !status.account ? "Sign in: Harmonious" : "Harmonious"}</title></svelte:head>

{#if status && !status.account}
  <SignIn fixedServer={status.fixedServer} onsignedin={account => (status!.account = account)} />
{:else}
  <Waves />
  <main>
    <Logo />
    {#if status?.account}
      <div class="card pane" {@attach glass(level, 10)}>
        <h1>Hello, {status.account.userName}</h1>
        <p class="soft">You are signed in to {status.account.serverName}. You can play albums already; browsing your whole library comes in a later version. The two test pages are still here.</p>
        <a class="btn main" href="/listen">Play an album</a>
        <a class="btn" href="/glass">Test the glass</a>
        <a class="btn" href="/audio">Test the sound</a>
        {#if problem}<p class="error" role="alert">{problem}</p>{/if}
        <button class="btn" onclick={leave} disabled={busy}>{busy ? "Signing out…" : "Sign out"}</button>
      </div>
    {:else if problem}
      <div class="card pane" {@attach glass(level, 10)}>
        <p class="error" role="alert">{problem}</p>
        <button class="btn main" onclick={load}>Try again</button>
      </div>
    {/if}
  </main>
{/if}

<style>
  main { min-height: 100vh; min-height: 100svh; display: grid; align-content: center; justify-items: center; gap: 30px; padding: 32px 16px 88px; }
  .card { width: min(430px, 100%); padding: 30px; border-radius: calc(38px * var(--round)); }
  h1 { font-size: 1.7rem; font-weight: 650; letter-spacing: -.015em; overflow-wrap: anywhere; }
</style>
