// Port of data/CollectionStats.kt.
import { FLAVORS, parseTags } from './flavors.js';
const ABV_BUCKETS = [['< 4', 4], ['4–5', 5], ['5–6', 6], ['6–7', 7], ['7–8', 8], ['8–10', 10], ['10+', Infinity]];

export function collectionStats(beers, top = 8) {
  const years = new Map();
  for (const b of beers) {
    const y = Number.parseInt(String(b.date ?? '').slice(0, 4), 10);
    if (Number.isInteger(y) && /^\d{4}/.test(b.date)) years.set(y, (years.get(y) ?? 0) + 1);
  }
  const perYear = [];
  if (years.size) {
    const ys = [...years.keys()];
    // every year from first to last, gaps as 0, so the time axis stays honest
    for (let y = Math.min(...ys); y <= Math.max(...ys); y++) perYear.push({ label: String(y), value: years.get(y) ?? 0 });
  }

  const rated = beers.filter((b) => b.rating > 0);
  const ratings = [];
  for (let h = 1; h <= 10; h++) {
    const label = h % 2 === 1 ? `${Math.floor(h / 2)}½`.replace(/^0/, '') : `${h / 2}`;
    ratings.push({ label, value: rated.filter((b) => b.rating === h / 2).length });
  }
  const abv = ABV_BUCKETS.map(([label, upper], i) => {
    const lower = i === 0 ? 0 : ABV_BUCKETS[i - 1][1];
    return { label, value: beers.filter((b) => b.abv !== null && b.abv !== undefined && b.abv >= lower && b.abv < upper).length };
  });

  // case-insensitive grouping; the most common spelling becomes the label
  const topBy = (field) => {
    const groups = new Map();
    for (const b of beers) {
      const v = String(b[field] ?? '').trim();
      if (!v) continue;
      const k = v.toLowerCase();
      if (!groups.has(k)) groups.set(k, []);
      groups.get(k).push(v);
    }
    return [...groups.values()].map((names) => {
      const counts = new Map();
      for (const n of names) counts.set(n, (counts.get(n) ?? 0) + 1);
      let best = null;
      for (const [n, c] of counts) if (!best || c > best[1]) best = [n, c];
      return { label: best[0], value: names.length };
    }).sort((a, b) => b.value - a.value || (a.label < b.label ? -1 : a.label > b.label ? 1 : 0));
  };

  const countries = topBy('country');
  const breweries = topBy('brewery');
  return {
    beers: beers.length,
    tastings: beers.reduce((s, b) => s + (b.count ?? 1), 0),
    countries: countries.length,
    breweries: breweries.length,
    avgRating: rated.length ? rated.reduce((s, b) => s + b.rating, 0) / rated.length : null,
    perYear, ratings, abv,
    topCountries: countries.slice(0, top),
    topBreweries: breweries.slice(0, top),
    topStyles: topBy('style').slice(0, top),
  };
}

/**
 * The [top] most used flavor words with how many tastings have them and their average rating (rated tastings only, else null),
 * and "would buy again": yes out of those who answered. Keys this version does not know are not counted.
 */
export function flavorStats(tastes, top = 8) {
  const by = new Map(FLAVORS.map((k) => [k, { count: 0, sum: 0, rated: 0 }]));
  let yes = 0, answers = 0;
  for (const t of tastes) {
    for (const k of new Set(parseTags(t.tags))) {
      const s = by.get(k);
      if (!s) continue;
      s.count++;
      if (t.rating > 0) { s.sum += t.rating; s.rated++; }
    }
    if (t.buy_again === true || t.buy_again === false) { answers++; if (t.buy_again) yes++; }
  }
  const tags = FLAVORS.map((key) => ({ key, ...by.get(key) })).filter((s) => s.count)
    .map((s) => ({ key: s.key, count: s.count, avg: s.rated ? s.sum / s.rated : null }))
    .sort((a, b) => b.count - a.count || (b.avg ?? -1) - (a.avg ?? -1) || FLAVORS.indexOf(a.key) - FLAVORS.indexOf(b.key));
  return { tags: tags.slice(0, top), yes, answers };
}
