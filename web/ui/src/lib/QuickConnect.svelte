<!-- Shows a code, and waits for it to be approved in Jellyfin on another device. -->
<script lang="ts">
  import { ApiError, checkQuickConnect, startQuickConnect, type Account } from "./api";

  const { address, onsignedin }: { address: string | null; onsignedin: (account: Account) => void } = $props();
  const SECONDS_BETWEEN = 3;

  let round = $state(0);
  let code = $state("");
  let problem = $state("");

  // Runs again for every new code, and stops when another way to sign in is chosen.
  $effect(() => {
    void round;
    const leaving = new AbortController();
    void wait(address, leaving.signal);
    return () => leaving.abort();
  });

  async function wait(server: string | null, signal: AbortSignal) {
    code = "";
    problem = "";
    try {
      const started = await startQuickConnect(server, signal);
      code = started.code;
      for (;;) {
        await new Promise(done => setTimeout(done, SECONDS_BETWEEN * 1000));
        if (signal.aborted) return;
        const account = await checkQuickConnect(started.id, signal).catch((failure: unknown) => {
          // A short loss of the network is no reason to give up on the code.
          if (failure instanceof ApiError && (failure.status === 0 || failure.status >= 500)) return null;
          throw failure;
        });
        if (account) return onsignedin(account);
      }
    } catch (failure) {
      if (signal.aborted) return;
      code = "";
      problem = failure instanceof Error ? failure.message : String(failure);
    }
  }
</script>

<div class="pane">
  {#if problem}
    <p class="error" role="alert">{problem}</p>
    <button class="btn main" onclick={() => round++}>Get a new code</button>
  {:else}
    <p class="soft">In Jellyfin on your phone or computer, open Quick Connect and enter this code.</p>
    <div class="code" role="img" aria-label={code ? `Code ${[...code].join(" ")}` : "Getting a code"}>
      {#each (code || "      ").split("") as digit, n (n)}<span>{digit}</span>{/each}
    </div>
    <div class="waiting">
      <span role="status">{code ? "Waiting for approval…" : "Getting a code…"}</span>
      <button class="link" onclick={() => round++} disabled={!code}>New code</button>
    </div>
  {/if}
</div>

<style>
  .code { display: grid; grid-template-columns: repeat(6, 1fr); gap: 7px; }
  .code span { display: grid; place-items: center; height: 62px; font-size: 1.75rem; font-weight: 600; border-radius: calc(16px * var(--round)); background: rgba(255,255,255,.13); box-shadow: inset 0 1px 1px rgba(255,255,255,.4), inset 0 0 0 1px rgba(255,255,255,.1); }
  .code span:nth-child(3) { margin-right: 5px; }
  .code span:nth-child(4) { margin-left: 5px; }
  .waiting { display: flex; align-items: center; justify-content: space-between; gap: 10px; font-size: .92rem; }
</style>
