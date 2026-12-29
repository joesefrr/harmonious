<!-- A choice between a few things. -->
<script lang="ts" generics="T extends string | number">
  interface Props {
    label: string;
    options: readonly (readonly [value: T, name: string])[];
    value: T;
    onpick: (value: T) => void;
  }
  const { label, options, value, onpick }: Props = $props();
  const id = $props.id();
</script>

<fieldset class="choice" aria-label={label}>
  {#each options as [option, name] (option)}
    <label><input type="radio" name={id} checked={option === value} onchange={() => onpick(option)} />{name}</label>
  {/each}
</fieldset>
