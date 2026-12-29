<!-- Behind the sign-in: the logo's sound wave as ribbons of light, for the glass to bend. -->
<script lang="ts">
  let canvas: HTMLCanvasElement;

  $effect(() => {
    const context = canvas.getContext("2d")!;
    const calm = matchMedia("(prefers-reduced-motion: reduce)");
    let next = 0, last = 0, time = 0;

    function glow(x: number, y: number, radius: number, color: string, strength: number) {
      const light = context.createRadialGradient(x, y, 0, x, y, radius);
      light.addColorStop(0, `rgba(${color},${strength})`);
      light.addColorStop(1, `rgba(${color},0)`);
      context.fillStyle = light;
      context.fillRect(0, 0, canvas.width, canvas.height);
    }

    function draw() {
      const width = innerWidth, height = innerHeight, big = Math.max(width, height);
      if (canvas.width !== width || canvas.height !== height) {
        canvas.width = width;
        canvas.height = height;
      }
      context.globalCompositeOperation = "source-over";
      context.fillStyle = "#0b0716";
      context.fillRect(0, 0, width, height);
      glow(width * 0.12, height * 0.2, big * 0.5, "96,52,230", 0.55);
      glow(width * 0.92, height * 0.85, big * 0.5, "240,52,120", 0.45);
      glow(width * 0.85, height * 0.08, big * 0.3, "30,150,230", 0.35);

      const colors = context.createLinearGradient(0, 0, width, 0);
      colors.addColorStop(0, "#5fd0ff");
      colors.addColorStop(0.35, "#8f6bff");
      colors.addColorStop(0.7, "#ff6fa8");
      colors.addColorStop(1, "#ffb26b");
      context.strokeStyle = colors;
      context.lineWidth = 2;
      context.globalCompositeOperation = "lighter";
      const tall = Math.min(height * 0.24, 220), long = Math.max(width, 700);
      for (let line = 0; line < 30; line++) {
        const k = line / 29;
        context.globalAlpha = 0.12 + 0.7 * Math.sin(k * Math.PI) ** 2;
        context.beginPath();
        for (let x = -20; x <= width + 20; x += 14) {
          const u = x / long;
          const spread = (k - 0.5) * 130 * Math.cos(u * 4 + time * 0.25);
          context.lineTo(x, height * 0.52 + spread + tall * (0.5 + 0.5 * k) * Math.sin(u * 7 + time * 0.4 + k * 1.5));
        }
        context.stroke();
      }
      context.globalAlpha = 1;
    }

    // About 30 pictures a second is enough for something this slow.
    function step(now: number) {
      if (now - last >= 32) {
        time += Math.min(0.1, (now - last) / 1000);
        last = now;
        draw();
      }
      next = requestAnimationFrame(step);
    }
    function start() {
      cancelAnimationFrame(next);
      draw();
      if (!calm.matches) next = requestAnimationFrame(step);
    }

    start();
    calm.addEventListener("change", start);
    addEventListener("resize", draw);
    return () => {
      cancelAnimationFrame(next);
      calm.removeEventListener("change", start);
      removeEventListener("resize", draw);
    };
  });
</script>

<canvas bind:this={canvas} aria-hidden="true"></canvas>

<style>
  canvas { position: fixed; inset: 0; width: 100%; height: 100%; z-index: -1; }
</style>
