import { test } from 'node:test';
import assert from 'node:assert/strict';
import { byDay, activeYears, monthGrid, monthsShown } from '../js/core/calendar.js';

const beers = [{ uid: 'a', date: '2025-03-01' }, { uid: 'b', date: '2025-03-01' }, { uid: 'c', date: '2024-12-24' }, { uid: 'd', date: '' }, { uid: 'e', date: 'junk' }];

test('days group beers and skip those without a date', () => {
  const d = byDay(beers);
  assert.deepEqual([...d.keys()].sort(), ['2024-12-24', '2025-03-01']);
  assert.equal(d.get('2025-03-01').length, 2);
});

test('active years count days, newest first', () =>
  assert.deepEqual(activeYears(byDay(beers)), [{ year: 2025, days: 1 }, { year: 2024, days: 1 }]));

test('month grid is Monday first', () => {
  const g = monthGrid(2026, 2); // 1 February 2026 is a Sunday
  assert.equal(g[0].length, 7);
  assert.deepEqual(g[0].slice(0, 6), [null, null, null, null, null, null]);
  assert.equal(g[0][6], 1);
  assert.equal(g.flat().filter((x) => x !== null).length, 28);
  assert.ok(g.length === 4 || g.length === 5);
});

test('months from this month (or the last day) back to the first day, newest first', () => {
  const m = monthsShown(byDay(beers), new Date(2025, 4, 10));
  assert.deepEqual(m[0], [2025, 5]);
  assert.deepEqual(m.at(-1), [2024, 12]);
  assert.equal(m.length, 6);
  assert.deepEqual(monthsShown(new Map(), new Date()), []);
});
