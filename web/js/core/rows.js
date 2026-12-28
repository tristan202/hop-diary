// Turns the server's beers and tastings into what the screens show.

/** To the nearest half star, halves up: 3.25 → 3.5, 3.75 → 4. */
export const roundHalf = (x) => Math.round(x * 2) / 2;

/** avg over the votes given; score is the lodge's rating, avg rounded to half a star. */
const avgOf = (ts) => {
  const r = ts.filter((t) => !t.wish).map((t) => t.rating).filter((x) => x > 0);
  if (!r.length) return { avg: null, n: 0, score: null };
  const avg = r.reduce((a, b) => a + b, 0) / r.length;
  return { avg, n: r.length, score: roundHalf(avg) };
};

export function toRows(state) {
  const byBeer = new Map();
  for (const t of state.tastings.values()) {
    if (t.deleted) continue;
    if (!byBeer.has(t.beer_uid)) byBeer.set(t.beer_uid, []);
    byBeer.get(t.beer_uid).push(t);
  }
  const meId = state.me?.id;
  const rows = [];
  for (const b of state.beers.values()) {
    if (b.deleted) continue;
    const ts = byBeer.get(b.uid) ?? [];
    const others = ts.filter((t) => t.user_id !== meId).sort((a, c) => a.user_id - c.user_id)
      .map((t) => ({ ...t, display_name: (state.names ?? state.members)?.get(t.user_id) ?? null }));
    rows.push({ ...b, mine: ts.find((t) => t.user_id === meId) ?? null, others, tastings: ts, ...avgOf(ts) });
  }
  return rows;
}

const SHARED = ['uid', 'name', 'brewery', 'style', 'country', 'abv', 'ibu', 'blg', 'ebc', 'bottle_size', 'barcode', 'images'];
const shared = (r) => Object.fromEntries(SHARED.map((k) => [k, r[k]]));

/** Tasted beers in the phone app's Beer shape, for stats, achievements, calendar and map. */
export function tasted(rows, scope) {
  const out = [];
  for (const r of rows) {
    if (scope === 'mine') {
      const t = r.mine;
      if (!t || t.wish) continue;
      out.push({ ...shared(r), rating: t.rating, date: t.date ?? '', place: t.place ?? '', lat: t.lat, lng: t.lng, count: t.count || 1,
        price: t.price, currency: t.currency ?? '', notes: t.notes ?? '', created: 0, wish: false });
    } else {
      const ts = r.tastings.filter((t) => !t.wish);
      if (!ts.length) continue;
      const first = [...ts].sort((a, b) => (a.date || '9999').localeCompare(b.date || '9999'))[0];
      out.push({ ...shared(r), rating: avgOf(ts).score ?? 0, date: first.date ?? '', place: first.place ?? '', lat: first.lat, lng: first.lng,
        count: ts.reduce((s, t) => s + (t.count || 1), 0), price: null, currency: '', notes: '', created: 0, wish: false });
    }
  }
  return out;
}

/** Tastings for the flavor stats: mine, or every member's in the whole collection; wishes left out. */
export function tastes(rows, scope) {
  const pick = (t) => ({ tags: t.tags ?? '', buy_again: t.buy_again ?? null, rating: t.rating ?? 0 });
  const ts = scope === 'mine' ? rows.map((r) => r.mine).filter(Boolean) : rows.flatMap((r) => r.tastings);
  return ts.filter((t) => !t.wish).map(pick);
}
