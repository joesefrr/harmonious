<!-- A cover, with moving bars on it while its song plays. `width` is about how wide it is shown. -->
<script lang="ts">
  import type { Snippet } from "svelte";
  import Beat from "./Beat.svelte";
  import { coverUrl } from "./text";

  const { cover, width, now = false, children }: { cover: string | null | undefined; width: number; now?: boolean; children?: Snippet } = $props();
</script>

<div class="pic">
  {#if cover}<img src={coverUrl(cover, width)} alt="" loading="lazy" decoding="async" draggable="false" />{/if}
  {#if now}<Beat />{/if}
  {@render children?.()}
</div>
