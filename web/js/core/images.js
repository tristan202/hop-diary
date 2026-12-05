// Photos are scaled in the browser like on the phone: at most 1600 px, JPEG. The server only checks and stores them.
const MAX = 1600;

export async function sha256Hex(bytes) {
  const d = await crypto.subtle.digest('SHA-256', bytes);
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/** A File or Blob → {name: '<sha256>.jpg', bytes, url}. Throws if the browser cannot read it as an image. */
export async function prepareImage(file) {
  const bmp = await createImageBitmap(file);
  const k = Math.min(1, MAX / Math.max(bmp.width, bmp.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(bmp.width * k);
  canvas.height = Math.round(bmp.height * k);
  canvas.getContext('2d').drawImage(bmp, 0, 0, canvas.width, canvas.height);
  bmp.close?.();
  const blob = await new Promise((ok, bad) => canvas.toBlob((b) => (b ? ok(b) : bad(new Error('encode'))), 'image/jpeg', 0.85));
  const bytes = new Uint8Array(await blob.arrayBuffer());
  return { name: `${await sha256Hex(bytes)}.jpg`, bytes, url: URL.createObjectURL(blob) };
}
