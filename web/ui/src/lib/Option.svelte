<!-- One setting: what it is called and does, and beside it what changes it. -->
<script lang="ts">
  import type { Snippet } from "svelte";

  interface Props {
    label: string;
    note?: string;
    /** What it is set to, where the control doesn't say so. */
    value?: string;
    /** Puts the control below, over the whole width. */
    wide?: boolean;
    children: Snippet;
  }
  const { label, note = "", value = "", wide = false, children }: Props = $props();
</script>

<div class={["option", { wide }]}>
  <div class="about">{label}{#if value}<output>{value}</output>{/if}{#if note}<small>{note}</small>{/if}</div>
  <div class="control">{@render children()}</div>
</div>

<style>
  .option { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 350px); gap: 8px 28px; align-items: center; min-height: 72px; padding: 16px 0; }
  .option + :global(.option) { border-top: 1px solid rgba(255,255,255,.12); }
  .wide { grid-template-columns: minmax(0, 1fr); }
  small { display: block; margin-top: 4px; font-size: .88rem; line-height: 1.4; color: rgba(255,255,255,.8); }
  output { margin-left: 8px; color: rgba(255,255,255,.8); }
  .control { display: flex; flex-wrap: wrap; justify-content: flex-end; min-width: 0; }
  .wide .control { display: block; }
  @media (max-width: 900px) { .option { grid-template-columns: minmax(0, 1fr); } .control { justify-content: flex-start; } }
</style>
