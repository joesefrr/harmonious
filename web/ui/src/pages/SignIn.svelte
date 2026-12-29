<script lang="ts">
  import { onMount } from "svelte";
  import { findServer, signIn, type Account, type ServerInfo } from "../lib/api";
  import { bestLevel, glass } from "../lib/glass";
  import Logo from "../lib/Logo.svelte";
  import QuickConnect from "../lib/QuickConnect.svelte";
  import Waves from "../lib/Waves.svelte";

  const { fixedServer, onsignedin }: { fixedServer: boolean; onsignedin: (account: Account) => void } = $props();
  const REMEMBERED = "harmonious-server";
  const level = bestLevel();

  let server = $state<ServerInfo | null>(null);
  let typed = $state(localStorage.getItem(REMEMBERED) ?? "");
  let way = $state<"quick" | "password">("quick");
  let user = $state("");
  let password = $state("");
  let busy = $state(false);
  let problem = $state("");

  onMount(() => {
    if (fixedServer) void connect();
  });

  /** Runs one request, showing that it is busy and what went wrong. */
  async function attempt(action: () => Promise<void>) {
    if (busy) return;
    busy = true;
    problem = "";
    try {
      await action();
    } catch (failure) {
      problem = failure instanceof Error ? failure.message : String(failure);
    } finally {
      busy = false;
    }
  }

  const connect = () =>
    attempt(async () => {
      const found = await findServer(fixedServer ? null : typed);
      if (found.address) localStorage.setItem(REMEMBERED, found.address);
      way = found.quickConnect ? "quick" : "password";
      server = found;
    });

  const usePassword = () =>
    attempt(async () => {
      try {
        onsignedin(await signIn({ address: server!.address, userName: user, password }));
      } finally {
        password = "";
      }
    });

  function choose(next: typeof way) {
    way = next;
    problem = "";
  }

  function submit(event: SubmitEvent, action: () => Promise<void>) {
    event.preventDefault();
    void action();
  }

  /** Puts the cursor in a field as it appears. */
  const focus = (field: HTMLInputElement) => field.focus();
</script>

<svelte:head><title>Sign in: Harmonious</title></svelte:head>

<Waves />
<main>
  <Logo />
  <div class="card" {@attach glass(level, 10)}>
    {#if server}
      <div class="pane entering">
        <h1>Sign in to {server.name}</h1>
        {#if server.quickConnect}
          <div class="tabs" role="group" aria-label="How to sign in">
            <i class={{ second: way === "password" }}></i>
            <button aria-pressed={way === "quick"} onclick={() => choose("quick")}>Quick Connect</button>
            <button aria-pressed={way === "password"} onclick={() => choose("password")}>Password</button>
          </div>
        {/if}
        {#if way === "quick"}
          <QuickConnect address={server.address} {onsignedin} />
        {:else}
          <form class="pane" onsubmit={event => submit(event, usePassword)}>
            <label>Username<input class="field" name="username" autocomplete="username" autocapitalize="none" spellcheck="false" required bind:value={user} {@attach focus} /></label>
            <label>Password<input class="field" name="password" type="password" autocomplete="current-password" bind:value={password} /></label>
            {#if problem}<p class="error" role="alert">{problem}</p>{/if}
            <button class="btn main" disabled={busy}>{busy ? "Signing in…" : "Sign in"}</button>
          </form>
        {/if}
        {#if !server.encrypted}
          <p class="warn">The connection to Jellyfin isn't encrypted. Use it only on a network you trust.</p>
        {/if}
        {#if !fixedServer}
          <div class="server">
            <span class="soft">{server.address?.replace(/^https?:\/\//, "")}</span>
            <button class="link" onclick={() => { server = null; problem = ""; }}>Change server</button>
          </div>
        {/if}
      </div>
    {:else if fixedServer}
      <div class="pane">
        <h1>{problem ? "Something is wrong" : "Connecting…"}</h1>
        {#if problem}
          <p class="error" role="alert">{problem}</p>
          <button class="btn main" onclick={connect}>Try again</button>
        {/if}
      </div>
    {:else}
      <form class="pane entering" onsubmit={event => submit(event, connect)}>
        <h1>Find your music</h1>
        <p class="soft">Enter the address of your Jellyfin server.</p>
        <label>Server address<input class="field" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="192.168.1.20 or music.example.com" required bind:value={typed} {@attach focus} /></label>
        {#if problem}<p class="error" role="alert">{problem}</p>{/if}
        <button class="btn main" disabled={busy}>{busy ? "Connecting…" : "Connect"}</button>
      </form>
    {/if}
  </div>
</main>

<style>
  main { min-height: 100vh; min-height: 100svh; display: grid; align-content: center; justify-items: center; gap: 30px; padding: 32px 16px 88px; }
  .card { width: min(430px, 100%); padding: 30px; border-radius: calc(38px * var(--round)); }
  h1 { font-size: 1.7rem; font-weight: 650; letter-spacing: -.015em; overflow-wrap: anywhere; }
  .entering { animation: enter .6s cubic-bezier(.2, .7, .2, 1); }
  @keyframes enter { from { opacity: 0; transform: translateY(14px) scale(.985); } }

  label { display: grid; gap: 8px; font-size: .9rem; font-weight: 600; }
  .field { width: 100%; height: 52px; padding: 0 18px; border: 0; border-radius: calc(18px * var(--round)); background: rgba(0,0,0,.3); box-shadow: inset 0 0 0 1px rgba(255,255,255,.2), inset 0 2px 8px rgba(0,0,0,.25); font-size: 1rem; font-weight: 400; transition: box-shadow .2s; }
  .field::placeholder { color: rgba(255,255,255,.6); }
  .field:focus { outline: 0; box-shadow: inset 0 0 0 2px #fff; }

  /* Tabs with a drop of glass that slides to the chosen one */
  .tabs { display: flex; position: relative; padding: 5px; border-radius: 99px; background: rgba(0,0,0,.25); }
  .tabs i { position: absolute; inset: 5px auto 5px 5px; width: calc(50% - 5px); border-radius: 99px; background: rgba(255,255,255,.22); box-shadow: inset 0 1px 1px rgba(255,255,255,.5), inset 0 0 0 1px rgba(255,255,255,.12), 0 4px 12px rgba(0,0,0,.2); transition: transform .55s var(--spring); }
  .tabs i.second { transform: translateX(100%); }
  .tabs button { position: relative; flex: 1 1 0; min-height: 40px; border-radius: 99px; font-weight: 600; font-size: .95rem; color: rgba(255,255,255,.82); white-space: nowrap; }
  .tabs button:hover, .tabs button[aria-pressed=true] { color: #fff; }

  .server { display: flex; justify-content: space-between; align-items: center; gap: 12px; font-size: .9rem; }
  .server span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .server button { flex: none; }
  .warn { color: #ffe39a; font-size: .87rem; }
</style>
