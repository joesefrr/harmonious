<!-- Ready-made and saved themes, which can also be kept as files. -->
<script lang="ts">
  import { css, PLAIN, paletteFor } from "../../lib/colors";
  import Icon from "../../lib/Icon.svelte";
  import { say } from "../../lib/notices.svelte";
  import { fromFile, isSameLook, LONGEST_THEME_NAME, lookOf, readyMade, toFile, type Theme, type ThemeLook } from "../../lib/preferences";
  import { settings } from "../../lib/settings.svelte";

  /** No theme comes near this, and reading a film by accident would take a while. */
  const LARGEST_FILE = 100_000;

  const { now } = $derived(settings);
  let name = $state("");
  let input: HTMLInputElement;
  let files: HTMLInputElement;

  /** The look as it is, without what can't be shared. */
  function current(): ThemeLook {
    const look = lookOf(now);
    return look.background === "picture" ? { ...look, background: "cover" } : look;
  }

  const pour = ({ background }: ThemeLook) => `linear-gradient(140deg, ${(paletteFor(background) ?? PLAIN).map(css).join()})`;

  /** One with the same name is replaced. */
  const keep = (theme: Theme) => settings.set("themes", [...$state.snapshot(now.themes).filter(other => other.name !== theme.name), theme]);

  function save() {
    const wanted = name.trim();
    if (!wanted) {
      say("Give the theme a name first");
      input.focus();
      return;
    }
    keep({ name: wanted, look: current() });
    name = "";
    say(`Saved “${wanted}”`);
  }

  function remove(theme: Theme) {
    settings.set("themes", $state.snapshot(now.themes).filter(other => other.name !== theme.name));
    say(`Deleted “${theme.name}”`);
  }

  function exportTheme() {
    const look = current();
    const known = [...now.themes, ...readyMade].find(theme => isSameLook(theme.look, look));
    const theme = { name: name.trim() || known?.name || "My theme", look };
    const link = document.createElement("a");
    link.href = URL.createObjectURL(new Blob([toFile(theme)], { type: "application/json" }));
    link.download = `${theme.name.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") || "theme"}.harmonious.json`;
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
  }

  const chooseFile = () => files.click();

  async function importTheme() {
    const file = files.files?.[0];
    files.value = "";
    if (!file) return;
    const theme = file.size <= LARGEST_FILE ? fromFile(await file.text().catch(() => "")) : null;
    if (!theme) return say("That file isn't a Harmonious theme");
    keep(theme);
    settings.setAll(theme.look);
    say(`Imported “${theme.name}”`);
  }
</script>

{#snippet card(theme: Theme, own: boolean)}
  <div class="theme">
    <button class="use" aria-pressed={isSameLook(theme.look, now)} onclick={() => settings.setAll(lookOf(theme.look))}>
      <i style:background={pour(theme.look)} style:--r={`${theme.look.round * 0.16}px`} style:--a={theme.look.accent === "cover" ? "#fff" : theme.look.accent}></i>
      <span class="cut">{theme.name}</span>
    </button>
    {#if own}<button class="icon" aria-label={`Delete ${theme.name}`} title="Delete" onclick={() => remove(theme)}><Icon name="close" /></button>{/if}
  </div>
{/snippet}

<div class="themes">
  {#each readyMade as theme (theme.name)}{@render card(theme, false)}{/each}
  {#each now.themes as theme (theme.name)}{@render card(theme, true)}{/each}
</div>
<div class="actions">
  <input class="field" type="text" maxlength={LONGEST_THEME_NAME} placeholder="Name this look" aria-label="Name for the current look" autocomplete="off"
    bind:this={input} bind:value={name} onkeydown={event => { if (event.key === "Enter") save(); }} />
  <button class="btn" onclick={save}>Save theme</button>
  <button class="btn" onclick={exportTheme}>Export</button>
  <button class="btn" onclick={chooseFile}>Import</button>
  <input type="file" accept=".json,application/json" hidden bind:this={files} onchange={importTheme} />
</div>

<style>
  .themes { display: grid; grid-template-columns: repeat(auto-fill, minmax(136px, 1fr)); gap: 14px; margin-bottom: 16px; }
  .theme { position: relative; min-width: 0; }
  .use { width: 100%; text-align: left; font-weight: 600; font-size: .93rem; border-radius: 20px; }
  .use span { display: block; }
  i { display: block; position: relative; height: 88px; margin-bottom: 8px; border-radius: 20px; box-shadow: inset 0 0 0 1px rgba(255,255,255,.2); }
  .use[aria-pressed=true] i { box-shadow: 0 0 0 3px #fff; }
  /* A small pane of glass with a line in the accent colour. */
  i::before { content: ""; position: absolute; left: 12px; right: 12px; bottom: 12px; height: 26px; border-radius: var(--r); background: rgba(255,255,255,.2); box-shadow: inset 0 1px 1px rgba(255,255,255,.6); }
  i::after { content: ""; position: absolute; left: 22px; bottom: 22px; width: 46%; height: 6px; border-radius: 6px; background: var(--a); }
  .theme .icon { position: absolute; top: 6px; right: 6px; width: 32px; height: 32px; background: rgba(10,8,18,.62); }
  .field { flex: 1 1 180px; height: 42px; }
</style>
