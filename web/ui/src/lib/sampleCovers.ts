/** Invented covers, for when there is no Jellyfin server to take real ones from. */
const looks: [string, string, string][] = [
  ["#ff5f6d", "#ffc371", "#5b1a4a"], ["#2193b0", "#6dd5ed", "#0b2447"], ["#c471f5", "#fa71cd", "#2b1055"],
  ["#11998e", "#38ef7d", "#0b3d3a"], ["#fc4a1a", "#f7b733", "#3a0d0d"], ["#e8e6df", "#cfcabd", "#8c8676"],
  ["#4568dc", "#b06ab3", "#10142e"], ["#f953c6", "#b91d73", "#1a0b1f"],
];

export const sampleCovers = Array.from({ length: 24 }, (_, n) => {
  const [a, b, dark] = looks[n % looks.length]!;
  const x = (n * 53) % 100, y = (n * 31) % 100, size = 18 + ((n * 17) % 30);
  const shape = n % 3 === 0
    ? `<circle cx="${x}" cy="${y}" r="${size}" fill="${dark}"/><circle cx="${100 - x}" cy="${100 - y}" r="${size / 2}" fill="#fff" opacity=".8"/>`
    : n % 3 === 1
      ? Array.from({ length: 7 }, (_, i) => `<rect x="${i * 16 - 4}" width="7" height="100" fill="${dark}" opacity="${0.3 + i * 0.1}" transform="rotate(${x / 3} 50 50)"/>`).join("")
      : `<path d="M0 ${y} Q 30 ${y - 40} 55 ${y} T 100 ${y - 10} V100 H0Z" fill="${dark}"/><circle cx="${x}" cy="22" r="11" fill="#fff"/>`;
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="480" height="480"><defs><linearGradient id="g" x2="1" y2="1"><stop stop-color="${a}"/><stop offset="1" stop-color="${b}"/></linearGradient></defs><rect width="100" height="100" fill="url(#g)"/>${shape}</svg>`;
  return `data:image/svg+xml,${encodeURIComponent(svg)}`;
});
