<!-- A slider that takes effect while it is moved. -->
<script lang="ts">
  interface Props {
    label: string;
    min: number;
    max: number;
    step: number;
    value: number;
    /** What its ends stand for. */
    ends: readonly [string, string];
    /** What the value means, for screen readers. */
    says?: string;
    onslide: (value: number) => void;
  }
  const { label, min, max, step, value, ends, says, onslide }: Props = $props();
</script>

<div class="slide">
  <input class="seek" type="range" {min} {max} {step} {value} aria-label={label} aria-valuetext={says} style:--at={`${((value - min) / (max - min)) * 100}%`}
    oninput={event => onslide(event.currentTarget.valueAsNumber)} />
  <div class="ends soft"><span>{ends[0]}</span><span>{ends[1]}</span></div>
</div>

<style>
  .slide { width: 100%; }
  .ends { display: flex; justify-content: space-between; font-size: .84rem; }
</style>
