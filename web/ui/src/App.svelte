<script lang="ts">
  import type { Component } from "svelte";
  import Audio from "./pages/Audio.svelte";
  import Glass from "./pages/Glass.svelte";
  import Home from "./pages/Home.svelte";

  // Links load the page afresh for now, so that each test starts with clean memory.
  const pages: Record<string, Component> = { "/": Home, "/glass": Glass, "/audio": Audio };
  const Page = pages[location.pathname.replace(/(.)\/$/, "$1")] ?? Home;
</script>

<Page />
