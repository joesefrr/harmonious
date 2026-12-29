<script lang="ts">
  const { analyser }: { analyser: AnalyserNode } = $props();
  const COUNT = 32;
  let canvas: HTMLCanvasElement;

  // The browser stops calling this while the tab is hidden, so it costs nothing then.
  $effect(() => {
    const context = canvas.getContext("2d")!;
    const levels = new Uint8Array(analyser.frequencyBinCount);
    let next = requestAnimationFrame(function draw() {
      analyser.getByteFrequencyData(levels);
      context.clearRect(0, 0, canvas.width, canvas.height);
      context.fillStyle = "#fff";
      const width = canvas.width / COUNT;
      for (let bar = 0; bar < COUNT; bar++) {
        // Each bar covers a wider band than the last, closer to how we hear.
        const from = Math.floor(levels.length ** (bar / COUNT)), to = Math.max(from + 1, Math.floor(levels.length ** ((bar + 1) / COUNT)));
        const height = Math.max(3, (Math.max(...levels.subarray(from, to)) / 255) * canvas.height);
        context.fillRect(bar * width + 2, canvas.height - height, width - 4, height);
      }
      next = requestAnimationFrame(draw);
    });
    return () => cancelAnimationFrame(next);
  });
</script>

<canvas bind:this={canvas} width="640" height="120" aria-hidden="true"></canvas>

<style>
  canvas { width: 100%; height: 90px; }
</style>
