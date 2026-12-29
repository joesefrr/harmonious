<!-- Something that is on or off. -->
<script lang="ts">
  const { label, on, onflip }: { label: string; on: boolean; onflip: (on: boolean) => void } = $props();
</script>

<button class="toggle" type="button" role="switch" aria-checked={on} aria-label={label} onclick={() => onflip(!on)}></button>

<style>
  .toggle { flex: none; width: 46px; height: 28px; padding: 3px; border-radius: 28px; background: rgba(255,255,255,.2); box-shadow: inset 0 0 0 1px rgba(255,255,255,.35); transition: background .25s; }
  .toggle::before { content: ""; display: block; width: 22px; height: 22px; border-radius: 50%; background: #fff; transition: transform .4s var(--spring); }
  .toggle[aria-checked=true] { background: rgba(255,255,255,.62); }
  .toggle[aria-checked=true]::before { transform: translateX(18px); }
</style>
