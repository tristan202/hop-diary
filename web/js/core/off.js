// Barcode lookup in Open Food Facts (free, no key, allows browsers), as the phone's data/OpenFoodFacts.kt.

/** OFF's answer → {name, brewery, abv, size} for fillFromLabel; null when the barcode is unknown. */
export function parseOff(json) {
  if (json?.status !== 1 || !json.product) return null;
  const p = json.product;
  const s = (k) => String(p[k] ?? '').trim();
  const abv = Number(p.nutriments?.alcohol);
  return { name: s('product_name_da') || s('product_name'), brewery: s('brands').split(',')[0].trim(), abv: abv > 0 ? abv : null, size: s('quantity') };
}

export async function lookupOff(barcode) {
  if (!/^\d+$/.test(barcode)) throw new Error('Invalid barcode');
  const res = await fetch(`https://world.openfoodfacts.org/api/v2/product/${barcode}.json?fields=product_name,product_name_da,brands,quantity,nutriments`);
  return parseOff(await res.json()); // OFF answers 404 with the usual JSON for an unknown product
}
