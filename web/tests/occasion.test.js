import { test } from 'node:test';
import assert from 'node:assert/strict';
import { placeGroups, occasionPayloads } from '../js/core/occasion.js';
import { diffTasting, filterMatches, buildVote } from '../js/core/edit.js';
import { planImport, exportRows } from '../js/core/importer.js';
import { parse, write } from '../js/core/legacy.js';

const row = (uid, place, occasion = '', o = {}) => ({ uid, name: uid, brewery: '', images: [], tastings: [], mine: { user_id: 1, place, occasion, wish: false, ...o } });

test('my places with counts, most beers first, wishes and other members left out', () => {
  const rows = [row('a', 'Hjemme', 'private'), row('b', ' hjemme '), row('c', 'Puddi', 'lodge'), row('d', ''), row('e', 'Hjemme', '', { wish: true }),
    { uid: 'f', mine: null, tastings: [{ user_id: 2, place: 'Hjemme' }] }, row('g', 'Hjemme')];
  const g = placeGroups(rows);
  assert.deepEqual(g.map((x) => [x.place, x.tastings.length, x.private, x.lodge]), [['Hjemme', 3, 1, 0], ['Puddi', 1, 0, 1], ['', 1, 0, 0]]);
});

test('marking a place sends only the occasion, only where it changes, in chunks', () => {
  const [g] = placeGroups([row('a', 'Hjemme', 'private'), ...Array.from({ length: 450 }, (_, i) => row(`b${i}`, 'Hjemme'))]);
  const p = occasionPayloads(7, g, 'private');
  assert.deepEqual(p.map((x) => x.tastings.length), [200, 200, 50]);
  assert.deepEqual(p[0], { collection: 7, beers: [], tastings: p[0].tastings });
  assert.deepEqual(p[0].tastings[0], { beer_uid: 'b0', set: { occasion: 'private' } });
});

test('the form sends a changed occasion only', () => {
  assert.deepEqual(diffTasting({ rating: 3 }, { occasion: '' }), {}); // an old row without the field
  assert.deepEqual(diffTasting({ rating: 3, occasion: 'lodge' }, { occasion: 'private' }), { occasion: 'private' });
  assert.deepEqual(diffTasting({ rating: 3, occasion: 'lodge' }, { occasion: '' }), { occasion: '' });
});

test('the filter looks at my own tasting', () => {
  assert.ok(filterMatches(row('a', '', 'lodge'), { occasion: 'lodge' }));
  assert.ok(!filterMatches(row('a', '', 'private'), { occasion: 'lodge' }));
  assert.ok(!filterMatches({ mine: null }, { occasion: 'lodge' }));
  assert.ok(filterMatches({ mine: null }, { occasion: '' }));
});

test('removing a vote keeps a tasting that has an occasion', () => {
  assert.deepEqual(buildVote(1, 'a', 2, 0, { rating: 4, occasion: 'lodge' }, '2026-01-01').tastings[0].set, { rating: 0 });
});

test('the occasion travels through export and import; unknown words are dropped', () => {
  const beers = exportRows([row('A', 'x', 'lodge'), row('B', 'x', 'private'), row('C', 'x')]);
  const back = parse(write(beers));
  assert.deepEqual(back.map((e) => e.beer.occasion), ['lodge', 'private', '']);
  assert.deepEqual(planImport(back, [], 1).items.map((i) => i.tastingSet.occasion), ['lodge', 'private', '']);
  assert.equal(parse('<beers><beer><name>x</name><occasion>bar</occasion></beer></beers>')[0].beer.occasion, '');
});
