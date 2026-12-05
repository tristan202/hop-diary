// Port of data/Achievements.kt: the old Beer Library app's 41 achievements (same ids, goals and points).
import { iso, continentOf } from './continents.js';

export const CONTINENT_IDS = ['africa', 'asia', 'australia', 'europe', 'north_america', 'south_america'];
export const CONTINENT_CODES = ['AF', 'AS', 'AU', 'EU', 'NA', 'SA'];

const localDate = (d) => [d.getFullYear(), d.getMonth() + 1, d.getDate()];
function parseIso(s) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(s ?? ''));
  return m ? [Number(m[1]), Number(m[2]), Number(m[3])] : null;
}
// whole months between two dates, like ChronoUnit.MONTHS.between
const monthsBetween = ([y1, m1, d1], [y2, m2, d2]) => (y2 - y1) * 12 + (m2 - m1) - (d2 < d1 ? 1 : 0);
const cmp = (a, b) => a[0] - b[0] || a[1] - b[1] || a[2] - b[2];

export function achievements(beers, today = new Date()) {
  const distinct = (f) => new Set(beers.map((b) => String(b[f] ?? '').trim().toLowerCase()).filter(Boolean)).size;
  const countries = new Set(beers.map((b) => String(b.country ?? '').trim()).filter(Boolean).map((c) => iso(c) ?? c.toLowerCase())).size;
  const continents = new Set(beers.map((b) => continentOf(b.country)).filter(Boolean));
  // the web has no creation time for a tasting, so a beer without a date does not count towards the age
  const dates = beers.map((b) => parseIso(b.date) ?? (b.created ? localDate(new Date(b.created)) : null)).filter(Boolean);
  const first = dates.length ? dates.reduce((a, b) => (cmp(a, b) <= 0 ? a : b)) : null;
  const months = first ? Math.max(0, monthsBetween(first, localDate(today))) : 0;

  const list = [];
  const add = (id, kind, n, points, progress, goal = 1) =>
    list.push({ id: `ach_${id}`, kind, n, points, progress: Math.min(progress, goal), goal, done: Math.min(progress, goal) >= goal });

  add('application_installed', 'INSTALLED', 0, 100, 1);
  for (const n of [1, 10, 50, 100, 200, 500, 1000]) add(n === 1 ? '1_beer' : `${n}_beers`, 'BEERS', n, n, beers.length, n);
  CONTINENT_IDS.forEach((id, i) => add(`${id}_beer`, 'CONTINENT', i, 50, continents.has(CONTINENT_CODES[i]) ? 1 : 0));
  add('world_beers', 'WORLD', 0, 300, CONTINENT_CODES.filter((c) => continents.has(c)).length, CONTINENT_CODES.length);
  for (const [n, p] of [[10, 20], [20, 40], [50, 100], [100, 200], [150, 300]]) add(`${n}_countries`, 'COUNTRIES', n, p, countries, n);
  const breweries = distinct('brewery');
  for (const [n, p] of [[10, 30], [20, 60], [50, 150], [100, 300], [150, 450]]) add(`${n}_breweries`, 'BREWERIES', n, p, breweries, n);
  add('best_beer', 'BEST', 5, 50, beers.some((b) => b.rating >= 5) ? 1 : 0);
  // the old app counted 0 stars; here 0 means "not rated", so the lowest rating is ½ star
  add('worst_beer', 'WORST', 0, 50, beers.some((b) => b.rating === 0.5) ? 1 : 0);
  const styles = distinct('style');
  for (const n of [5, 10, 20, 30, 40, 50, 75, 100]) add(`${n}_styles`, 'STYLES', n, n * 4, styles, n);
  for (const n of [1, 3, 6, 12, 18, 24]) add(n === 1 ? '1_month' : `${n}_months`, 'MONTHS', n, n * 10, months, n);
  return list;
}
