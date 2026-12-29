/** Someone's own picture, for behind the pages. */

const WIDEST = 1920;
/** The server takes 2 MB at most. */
const LARGEST = 1_900_000;

/** Makes a picture small enough to keep. Throws if it can't be read. */
export async function shrink(file: Blob): Promise<Blob> {
  let picture: ImageBitmap;
  try {
    picture = await createImageBitmap(file);
  } catch {
    throw new Error("Your browser can't read that picture.");
  }
  const scale = Math.min(1, WIDEST / Math.max(picture.width, picture.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.max(1, Math.round(picture.width * scale));
  canvas.height = Math.max(1, Math.round(picture.height * scale));
  const context = canvas.getContext("2d")!;
  // JPEG has no see-through parts, and would make them black.
  context.fillStyle = "#17131f";
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.drawImage(picture, 0, 0, canvas.width, canvas.height);
  picture.close();
  for (const quality of [0.85, 0.65, 0.4]) {
    const small = await new Promise<Blob | null>(done => canvas.toBlob(done, "image/jpeg", quality));
    if (small && small.size <= LARGEST) return small;
  }
  throw new Error("That picture is too large.");
}
