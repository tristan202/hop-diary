// Whether I tasted a beer privately or with the lodge; '' = not marked.
export const OCCASIONS = ['private', 'lodge'];
export const parseOccasion = (v) => (OCCASIONS.includes(v) ? v : '');

/** My own tastings (no wishes) by place, case and spaces ignored: [{place, tastings: [{uid, occasion}], private, lodge}], most beers first. */
export function placeGroups(rows) {
  const groups = new Map();
  for (const { uid, mine } of rows) {
    if (!mine || mine.wish) continue;
    const place = String(mine.place ?? '').trim();
    const k = place.toLowerCase();
    if (!groups.has(k)) groups.set(k, { place, tastings: [], private: 0, lodge: 0 });
    const g = groups.get(k);
    const occasion = parseOccasion(mine.occasion);
    g.tastings.push({ uid, occasion });
    if (occasion) g[occasion]++;
  }
  return [...groups.values()].sort((a, b) => b.tastings.length - a.tastings.length);
}

/** Pushes that mark every tasting of [group] as [value], leaving out those already so. */
export function occasionPayloads(collection, group, value, size = 200) {
  const tastings = group.tastings.filter((x) => x.occasion !== value).map((x) => ({ beer_uid: x.uid, set: { occasion: value } }));
  const out = [];
  for (let i = 0; i < tastings.length; i += size) out.push({ collection, beers: [], tastings: tastings.slice(i, i + size) });
  return out;
}
