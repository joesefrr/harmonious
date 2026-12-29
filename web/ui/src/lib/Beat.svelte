<script lang="ts">
  import { playback } from "./playback.svelte";
</script>

<span class={["beat", { paused: !playback.playing }]} aria-hidden="true"><i></i><i></i><i></i></span>
