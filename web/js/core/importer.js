// Import of a Beer Library backup into a shared collection, by the spec's rule:
// a beer is matched on name + brewery; only the importer's own tasting is added; an existing beer's shared facts are left alone, except that one without photos gets the backup's.
import { normKey } from './edit.js';
import { parseOccasion } from './occasion.js';

const cut = (s, n) => [...String(s ?? '').trim()].slice(0, n).join('');
const finite = (v) => (typeof v === 'number' && Number.isFinite(v) ? v : null);
const inRange = (v, lim) => (finite(v) !== null && Math.abs(v) <= lim ? v : null);
function isoOrEmpty(d) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(d ?? '');
  if (!m) return '';
  const dt = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3]));
  return dt.getUTCDate() === +m[3] && dt.getUTCMonth() === +m[2] - 1 ? d : '';
}

// values the server would refuse are made valid, so one odd row cannot stop the whole import; overlong texts are cut
// and the preview names those beers ([tooLong])
const LIMITS = { name: 200, brewery: 200, style: 100, country: 100, ebc: 50, bottle_size: 50, notes: 10000, place: 200, currency: 10, tags: 500 };
const tooLong = (b) => Object.entries(LIMITS).some(([k, n]) => [...String(b[k] ?? '').trim()].length > n);
const shared = (b) => ({
  name: cut(b.name, 200), brewery: cut(b.brewery, 200), style: cut(b.style, 100), country: cut(b.country, 100),
  abv: finite(b.abv), ibu: finite(b.ibu), blg: finite(b.blg), ebc: cut(b.ebc, 50), bottle_size: cut(b.bottle_size, 50),
  barcode: /^\d{1,20}$/.test(String(b.barcode ?? '').trim()) ? String(b.barcode).trim() : '',
});
const tasting = (b, count) => ({
  rating: Math.min(5, Math.max(0, Math.round((finite(b.rating) ?? 0) * 2) / 2)),
  notes: [...String(b.notes ?? '')].slice(0, 10000).join(''), date: isoOrEmpty(b.date), place: cut(b.place, 200),
  lat: inRange(b.lat, 90), lng: inRange(b.lng, 180), count: Math.min(100000, Math.max(1, Math.trunc(count) || 1)),
  price: finite(b.price), currency: cut(b.currency, 10), wish: Boolean(b.wish),
  tags: cut(b.tags, 500), buy_again: typeof b.buy_again === 'boolean' ? b.buy_again : null, occasion: parseOccasion(b.occasion),
});

/** entries from legacy.parse; rows from toRows. Returns the plan the preview shows and the import sends. */
export function planImport(entries, rows, meId) {
  const existing = new Map(rows.map((r) => [normKey(r.name, r.brewery), r]));
  const groups = new Map();
  for (const e of entries) {
    const k = normKey(e.beer.name, e.beer.brewery);
    if (!groups.has(k)) groups.set(k, []);
    groups.get(k).push(e);
  }
  const items = [];
  const stats = { newBeers: 0, matched: 0, tastings: 0 };
  const cutNames = [];
  for (const [k, group] of groups) {
    // the same beer several times in one backup: one tasting, from the earliest date, with the counts added up
    const first = [...group].sort((a, b) => (a.beer.date || '9999').localeCompare(b.beer.date || '9999'))[0].beer;
    const count = group.reduce((s, e) => s + (e.beer.count || 1), 0);
    const imageNames = [...new Set(group.flatMap((e) => e.imageNames))];
    const row = existing.get(k);
    let item;
    if (row) {
      const mine = row.mine ?? row.tastings?.find((t) => t.user_id === meId);
      item = { uid: row.uid, isNew: false, beerSet: {}, tastingSet: mine ? {} : tasting(first, count), imageNames: row.images?.length ? [] : imageNames };
      stats.matched++;
    } else {
      item = { uid: crypto.randomUUID(), isNew: true, beerSet: shared(first), tastingSet: tasting(first, count), imageNames };
      stats.newBeers++;
    }
    if (Object.keys(item.tastingSet).length) stats.tastings++;
    if (group.some((e) => tooLong(e.beer))) cutNames.push(cut(first.name, 60));
    items.push(item);
  }
  return { items, stats, cut: cutNames };
}

/** imageMap: backup file name → uploaded '<sha256>.jpg'. Photos that could not be read are simply missing from it. */
export function buildPayloads(items, imageMap, collection, size = 200) {
  const out = [];
  for (let i = 0; i < items.length; i += size) {
    const beers = [], tastings = [];
    for (const it of items.slice(i, i + size)) {
      const add = [...new Set(it.imageNames.map((n) => imageMap.get(n)).filter(Boolean))];
      if (it.isNew || add.length) beers.push({ uid: it.uid, set: it.beerSet, ...(add.length ? { images_add: add } : {}) });
      if (Object.keys(it.tastingSet).length) tastings.push({ beer_uid: it.uid, set: it.tastingSet });
    }
    if (beers.length || tastings.length) out.push({ collection, beers, tastings });
  }
  return out;
}

/** My beers (tasted or wished) in the backup's shape: shared facts plus my own tasting. */
export function exportRows(rows) {
  return rows.filter((r) => r.mine).map((r) => {
    const t = r.mine;
    return { name: r.name, brewery: r.brewery, style: r.style, country: r.country, abv: r.abv, ibu: r.ibu, blg: r.blg, ebc: r.ebc,
      bottle_size: r.bottle_size, barcode: r.barcode, images: r.images, uid: r.uid, updated: null,
      rating: t.rating ?? 0, date: t.date ?? '', place: t.place ?? '', lat: t.lat ?? null, lng: t.lng ?? null, count: t.count || 1,
      price: t.price ?? null, currency: t.currency ?? '', notes: t.notes ?? '', wish: Boolean(t.wish),
      tags: t.tags ?? '', buy_again: t.buy_again ?? null, occasion: t.occasion ?? '' };
  });
}
