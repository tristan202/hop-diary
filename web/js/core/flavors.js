// The fixed flavor words. A tasting stores their keys comma-separated ("citrus,coffee"), never the translated word.
export const FLAVORS = ['citrus', 'tropical', 'pine', 'bitter', 'caramel', 'roast', 'chocolate', 'coffee',
  'vanilla', 'sour', 'berry', 'spicy', 'floral', 'bready', 'dry', 'creamy'];

export const parseTags = (s) => String(s ?? '').split(',').map((k) => k.trim()).filter(Boolean);

/** On or off; keys this version does not know (from a newer one) are kept as they are. */
export function toggleTag(s, key) {
  const tags = parseTags(s);
  return (tags.includes(key) ? tags.filter((k) => k !== key) : [...tags, key]).join(',');
}
