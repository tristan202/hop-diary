// Whether I tasted a beer privately, with the lodge, or 'both'; '' = not marked.
export const OCCASIONS = ['private', 'lodge'];
export const parseOccasion = (v) => (OCCASIONS.includes(v) || v === 'both' ? v : '');
/** Whether [v] says the beer was tasted as [o] ('private' or 'lodge'). */
export const hasOccasion = (v, o) => v === o || v === 'both';
/** [v] with [o] switched on or off. */
export function toggleOccasion(v, o) {
  const on = OCCASIONS.filter((x) => hasOccasion(v, x) !== (x === o));
  return on.length === 2 ? 'both' : on[0] ?? '';
}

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
    for (const o of OCCASIONS) if (hasOccasion(occasion, o)) g[o]++;
  }
  return [...groups.values()].sort((a, b) => b.tastings.length - a.tastings.length);
}

/** Pushes that mark every tasting of [group] as [value], leaving out those already so (or tasted both ways). */
export function occasionPayloads(collection, group, value, size = 200) {
  const tastings = group.tastings.filter((x) => !hasOccasion(x.occasion, value)).map((x) => ({ beer_uid: x.uid, set: { occasion: value } }));
  const out = [];
  for (let i = 0; i < tastings.length; i += size) out.push({ collection, beers: [], tastings: tastings.slice(i, i + size) });
  return out;
}
