// The calendar's rules, from ui/CalendarScreen.kt: Monday first, months newest first, from now back to the first day with beer.
const ISO = /^\d{4}-\d{2}-\d{2}$/;

export function byDay(beers) {
  const m = new Map();
  for (const b of beers) {
    if (!ISO.test(b.date ?? '')) continue;
    if (!m.has(b.date)) m.set(b.date, []);
    m.get(b.date).push(b);
  }
  return m;
}

export function activeYears(days) {
  const c = new Map();
  for (const d of days.keys()) { const y = Number(d.slice(0, 4)); c.set(y, (c.get(y) ?? 0) + 1); }
  return [...c].sort((a, b) => b[0] - a[0]).map(([year, n]) => ({ year, days: n }));
}

/** Weeks as rows of 7 day numbers (null for blanks), Monday first. month is 1–12. */
export function monthGrid(year, month) {
  const blanks = (new Date(Date.UTC(year, month - 1, 1)).getUTCDay() + 6) % 7;
  const len = new Date(Date.UTC(year, month, 0)).getUTCDate();
  const cells = [...Array(blanks).fill(null), ...Array.from({ length: len }, (_, i) => i + 1)];
  while (cells.length % 7) cells.push(null);
  const weeks = [];
  for (let i = 0; i < cells.length; i += 7) weeks.push(cells.slice(i, i + 7));
  return weeks;
}

export function monthsShown(days, today = new Date()) {
  if (!days.size) return [];
  const keys = [...days.keys()].sort();
  const [fy, fm] = keys[0].split('-').map(Number);
  const [ly, lm] = keys.at(-1).split('-').map(Number);
  let [y, m] = [today.getFullYear(), today.getMonth() + 1];
  if (ly * 12 + lm > y * 12 + m) [y, m] = [ly, lm];
  const out = [];
  while (y * 12 + m >= fy * 12 + fm) {
    out.push([y, m]);
    if (--m === 0) { m = 12; y--; }
  }
  return out;
}

export const iso = (y, m, d) => `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
