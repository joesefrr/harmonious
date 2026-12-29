<!-- A choice between colours, with room for more of them at the end. -->
<script lang="ts">
  import type { Snippet } from "svelte";
  import Icon from "./Icon.svelte";
  import { isHex } from "./colors";

  interface Props {
    label: string;
    /** `fill` is what the dot looks like, as a CSS background. */
    options: readonly { value: string; name: string; fill: string }[];
    value: string;
    onpick: (value: string) => void;
    children?: Snippet;
  }
  const { label, options, value, onpick, children }: Props = $props();
  /** The colour is one of the person's own. */
  const own = $derived(isHex(value) && !options.some(option => option.value === value));
</script>

<div class="dots" role="group" aria-label={label}>
  {#each options as option (option.value)}
    <button type="button" aria-pressed={option.value === value} aria-label={option.name} title={option.name} style:background={option.fill} onclick={() => onpick(option.value)}></button>
  {/each}
  <label class={["any", { own }]} title="Your own color">
    <Icon name="plus" />
    <input type="color" aria-label="Your own color" value={own ? value : "#ff7a45"} oninput={event => onpick(event.currentTarget.value)} />
  </label>
  {@render children?.()}
</div>

<style>
  .dots { display: flex; flex-wrap: wrap; gap: 11px; }
  .dots > :global(button), .any { width: 36px; height: 36px; border-radius: 50%; box-shadow: inset 0 1px 2px rgba(255,255,255,.7), inset 0 0 0 1px rgba(255,255,255,.25); transition: transform .3s var(--spring); }
  .dots > :global(button:hover), .any:hover { transform: scale(1.12); }
  .dots > :global(button[aria-pressed=true]), .own { outline: 2.5px solid #fff; outline-offset: 3px; }
  .dots > :global(button:focus-visible), .any:focus-within { outline: 3px solid #fff; outline-offset: 5px; }
  .any { position: relative; overflow: hidden; display: grid; place-items: center; cursor: pointer; background: conic-gradient(#b03a3a, #a8842c, #2f9a55, #2f82a8, #6a3ab0, #b03a3a); }
  input { position: absolute; inset: 0; width: 100%; height: 100%; opacity: 0; cursor: pointer; }
</style>
