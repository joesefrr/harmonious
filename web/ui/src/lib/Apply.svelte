<!-- Shows nothing itself: it makes what was chosen in the settings take effect. -->
<script lang="ts">
  import { untrack } from "svelte";
  import { scene } from "./backdrop.svelte";
  import { colorsOf, css, fromHex, PLAIN, readable } from "./colors";
  import { look } from "./look.svelte";
  import { playback } from "./playback.svelte";
  import { settings } from "./settings.svelte";

  const root = document.documentElement;

  $effect(() => {
    const { text, round, cover } = settings.now;
    root.style.setProperty("--text", String(text / 100));
    root.style.setProperty("--round", String(round / 100));
    root.style.setProperty("--size", String(cover / 200));
  });
  $effect(() => { root.dataset.space = settings.now.space; });
  $effect(() => { root.dataset.motion = look.calm ? "less" : "full"; });
  $effect(() => root.style.setProperty("--accent", css(look.accent)));
  // The sign-in page belongs to nobody, and has the original look.
  $effect(() => () => {
    for (const name of ["--text", "--round", "--size", "--accent"]) root.style.removeProperty(name);
    delete root.dataset.space;
    delete root.dataset.motion;
  });

  $effect(() => {
    const { accent } = settings.now;
    if (accent !== "cover") {
      look.accent = readable(fromHex(accent));
      return;
    }
    const { shown } = scene;
    let late = false;
    void (shown ? colorsOf(shown) : Promise.resolve(PLAIN)).then(([main]) => {
      if (!late) look.accent = readable(main);
    });
    return () => { late = true; };
  });

  $effect(() => {
    const { levelling, exact, crossfade, quality } = settings.now;
    untrack(() => playback.setSound({ levelling, exact, crossfade, quality }));
  });
</script>
