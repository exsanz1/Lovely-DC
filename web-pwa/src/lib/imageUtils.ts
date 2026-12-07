/**
 * Compresses a browser File (Camera / Photo Library) on an offscreen `<canvas>`
 * to at most `maxDimension` px on the longest side, JPEG quality 78%.
 * Uses `createImageBitmap` when available so EXIF rotation on iPhone photos is honored.
 */
export async function compressImageFile(
  file: File,
  maxDimension = 800,
  quality = 0.78,
): Promise<Blob> {
  let width = 0;
  let height = 0;
  let drawSource: CanvasImageSource;
  let cleanup: (() => void) | null = null;

  if (typeof createImageBitmap === "function") {
    try {
      const bitmap = await createImageBitmap(file, { imageOrientation: "from-image" });
      width = bitmap.width;
      height = bitmap.height;
      drawSource = bitmap;
      cleanup = () => bitmap.close();
    } catch {
      const img = await loadHtmlImage(file);
      width = img.naturalWidth;
      height = img.naturalHeight;
      drawSource = img;
      cleanup = () => URL.revokeObjectURL(img.src);
    }
  } else {
    const img = await loadHtmlImage(file);
    width = img.naturalWidth;
    height = img.naturalHeight;
    drawSource = img;
    cleanup = () => URL.revokeObjectURL(img.src);
  }

  try {
    const longest = Math.max(width, height, 1);
    const scale = longest > maxDimension ? maxDimension / longest : 1;
    const targetW = Math.max(1, Math.round(width * scale));
    const targetH = Math.max(1, Math.round(height * scale));

    const canvas = document.createElement("canvas");
    canvas.width = targetW;
    canvas.height = targetH;

    const ctx = canvas.getContext("2d");
    if (!ctx) throw new Error("Canvas 2D tidak tersedia di browser ini");

    ctx.fillStyle = "#FFFFFF";
    ctx.fillRect(0, 0, targetW, targetH);
    ctx.drawImage(drawSource, 0, 0, targetW, targetH);

    return await canvasToJpegBlob(canvas, quality);
  } finally {
    cleanup?.();
  }
}

export function canvasToJpegBlob(canvas: HTMLCanvasElement, quality = 0.78): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (blob) => {
        if (blob) resolve(blob);
        else reject(new Error("Gagal mengompresi gambar ke JPEG"));
      },
      "image/jpeg",
      quality,
    );
  });
}

function loadHtmlImage(file: File): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error("Gagal membaca file gambar"));
    };
    img.src = url;
  });
}
