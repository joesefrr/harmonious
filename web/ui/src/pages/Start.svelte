<script lang="ts">
  import { getAlbums } from "../lib/api";
</script>

<svelte:head><title>Harmonious: prototype</title></svelte:head>

<main>
  <h1>Harmonious prototype</h1>
  <p class="soft">Two test pages, to settle the riskiest parts before the real screens are built.</p>
  {#await getAlbums()}
    <p class="note" role="status">Looking for your music…</p>
  {:then found}
    <p class={["note", { bad: found.problem }]} role="status">
      {#if found.problem}{found.problem}
      {:else if found.connected}Connected to Jellyfin.
      {:else}No Jellyfin server is set up, so the tests use invented covers and built-in sounds.{/if}
    </p>
  {:catch problem}
    <p class="note bad" role="status">Harmonious didn't answer: {problem.message}</p>
  {/await}
  <nav>
    <a class="btn main" href="/glass">Test the glass</a>
    <a class="btn main" href="/audio">Test the sound</a>
  </nav>
</main>

<style>
  main { max-width: 620px; margin: 0 auto; padding: 18vh var(--side) 40px; display: grid; gap: 18px; }
  h1 { font-size: 2.4rem; }
  .note { padding: 14px 18px; border-radius: 16px; background: rgba(255,255,255,.08); }
  .bad { background: rgba(255,90,90,.22); }
  nav { display: flex; flex-wrap: wrap; gap: 12px; }
</style>
