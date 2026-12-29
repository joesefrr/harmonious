/**
 * The three glass levels. Soft and Solid are plain CSS (see app.css). Liquid adds an SVG filter that
 * bends what is behind a pane near its edges, worked out for that pane's exact size.
 */
import type { Attachment } from "svelte/attachments";

export type Level = "liquid" | "soft" | "solid";

/** Only Chromium can bend a backdrop. Others claim support for the CSS but draw nothing. */
export const canBend = CSS.supports("backdrop-filter", "url(#x)") && "chrome" in window;

export function bestLevel(): Level {
  if (matchMedia("(prefers-reduced-transparency: reduce)").matches) return "solid";
  return canBend ? "liquid" : "soft";
}

let count = 0;

/** Makes an element a pane of glass: `{@attach glass(level, frost)}`, with frost from 0 to 100. */
export function glass(level: Level, frost: number): Attachment<HTMLElement> {
  return pane => {
    pane.classList.add("glass");
    pane.dataset.level = level;
    pane.style.setProperty("--blur", `${8 + frost * 0.4}px`);
    const shine = (event: PointerEvent) => {
      const { left, top } = pane.getBoundingClientRect();
      pane.style.setProperty("--mx", `${event.clientX - left}px`);
      pane.style.setProperty("--my", `${event.clientY - top}px`);
    };
    pane.addEventListener("pointermove", shine, { passive: true });
    if (level !== "liquid" || !canBend) return () => pane.removeEventListener("pointermove", shine);

    const id = `lens${++count}`;
    const dense = pane.classList.contains("dense");
    const holder = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    holder.setAttribute("aria-hidden", "true");
    holder.style.cssText = "position:absolute;width:0;height:0";
    document.body.append(holder);

    const watcher = new ResizeObserver(() => {
      const width = pane.offsetWidth, height = pane.offsetHeight;
      if (!width || !height) return;
      const radius = Math.min(parseFloat(getComputedStyle(pane).borderTopLeftRadius) || 0, width / 2, height / 2);
      const blur = Math.max(0.6 + frost * 0.14, dense ? 11 : 0);
      holder.innerHTML = lens(id, width, height, radius, blur, dense ? 0.4 : 0.55);
      pane.style.backdropFilter = `url(#${id})`;
    });
    watcher.observe(pane);
    return () => {
      pane.removeEventListener("pointermove", shine);
      watcher.disconnect();
      holder.remove();
      pane.style.backdropFilter = "";
    };
  };
}

function lens(id: string, width: number, height: number, radius: number, blur: number, light: number): string {
  const power = Math.min(80, height * 0.9);
  // Each colour bends a little differently, as in real glass.
  const colour = (name: string, amount: number, keep: string) =>
    `<feDisplacementMap in="soft" in2="map" scale="${power * 2 * amount}" xChannelSelector="R" yChannelSelector="G"/>
     <feColorMatrix values="${keep}" result="${name}"/>`;
  const dim = ["R", "G", "B"].map(c => `<feFunc${c} type="linear" slope="${light}"/>`).join("");
  return `<filter id="${id}" x="0" y="0" width="${width}" height="${height}" filterUnits="userSpaceOnUse" color-interpolation-filters="sRGB">
    <feImage href="${bendMap(width, height, radius)}" x="0" y="0" width="${width}" height="${height}" preserveAspectRatio="none" result="map"/>
    <feGaussianBlur in="SourceGraphic" stdDeviation="${blur}" result="soft"/>
    ${colour("r", 1.1, "1 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 1 0")}
    ${colour("g", 1, "0 0 0 0 0  0 1 0 0 0  0 0 0 0 0  0 0 0 1 0")}
    ${colour("b", 0.9, "0 0 0 0 0  0 0 0 0 0  0 0 1 0 0  0 0 0 1 0")}
    <feBlend in="r" in2="g" mode="screen" result="rg"/><feBlend in="rg" in2="b" mode="screen"/>
    <feColorMatrix type="saturate" values="1.5"/><feComponentTransfer>${dim}</feComponentTransfer></filter>`;
}

/** A picture whose red and green say how far to move each point sideways and up or down. */
function bendMap(width: number, height: number, radius: number): string {
  // Large panes make do with half the detail, as the bend is smooth.
  const scale = width * height > 60_000 ? 0.5 : 1;
  const canvas = document.createElement("canvas");
  canvas.width = Math.ceil(width * scale);
  canvas.height = Math.ceil(height * scale);
  const context = canvas.getContext("2d")!;
  const image = context.createImageData(canvas.width, canvas.height);
  const bevel = Math.min(46, height / 2);
  // How far a point is outside the rounded edge; negative inside.
  const outside = (x: number, y: number) => {
    const a = Math.abs(x) - width / 2 + radius, b = Math.abs(y) - height / 2 + radius;
    return Math.hypot(Math.max(a, 0), Math.max(b, 0)) + Math.min(Math.max(a, b), 0) - radius;
  };
  let at = 0;
  for (let row = 0; row < canvas.height; row++) {
    for (let column = 0; column < canvas.width; column++, at += 4) {
      const x = (column + 0.5) / scale - width / 2, y = (row + 0.5) / scale - height / 2;
      const edge = Math.min(Math.max(1 + outside(x, y) / bevel, 0), 1);
      let across = 0, down = 0;
      if (edge) {
        across = outside(x + 1, y) - outside(x - 1, y);
        down = outside(x, y + 1) - outside(x, y - 1);
        const length = Math.max(Math.hypot(across, down), 0.001);
        const bend = (edge ** 2.5 * 127) / length;
        across *= bend;
        down *= bend;
      }
      image.data[at] = 128 - across;
      image.data[at + 1] = 128 - down;
      image.data[at + 2] = 128;
      image.data[at + 3] = 255;
    }
  }
  context.putImageData(image, 0, 0);
  return canvas.toDataURL();
}
