import { test } from 'node:test';
import assert from 'node:assert/strict';
import { diffBeer, diffTasting, buildPush, buildVote, findDuplicate, normKey, parseNum } from '../js/core/edit.js';

const before = { uid: 'u', name: 'Pils', brewery: 'Carlsberg', style: '', country: 'DK', abv: 4.6, ibu: null, blg: null, ebc: '', bottle_size: '33 cl', barcode: '', images: [] };
const form = (o = {}) => ({ name: 'Pils', brewery: 'Carlsberg', style: '', country: 'DK', abv: '4,6', ibu: '', blg: '', ebc: '', bottle_size: '33 cl', barcode: '', ...o });

test('numbers with comma or dot, empty is null', () => {
  assert.equal(parseNum('4,6'), 4.6);
  assert.equal(parseNum(' 5.5 '), 5.5);
  assert.equal(parseNum(''), null);
  assert.ok(Number.isNaN(parseNum('abc')));
});

test('unchanged form sends nothing', () => assert.deepEqual(diffBeer(before, form()), {}));

test('only the changed field is sent', () => assert.deepEqual(diffBeer(before, form({ brewery: 'Tuborg' })), { brewery: 'Tuborg' }));

test('clearing a field sends the empty value', () => assert.deepEqual(diffBeer(before, form({ abv: '', bottle_size: ' ' })), { abv: null, bottle_size: '' }));

test('a new tasting sends every field in the form', () =>
  assert.deepEqual(diffTasting(null, { rating: 4, notes: '' }), { rating: 4, notes: '' }));

test('tasting fields are typed', () => {
  const t = { rating: 3, notes: 'x', date: '2024-01-01', place: '', lat: null, lng: null, count: 1, price: null, currency: '', wish: false };
  assert.deepEqual(diffTasting(t, { ...t, rating: 3.5, count: '2', price: '45,5', wish: true }), { rating: 3.5, count: 2, price: 45.5, wish: true });
});

test('buildPush leaves out empty parts', () => {
  assert.deepEqual(buildPush(7, 'u', {}, [], [], {}), { collection: 7, beers: [], tastings: [] });
  assert.deepEqual(buildPush(7, 'u', { name: 'X' }, ['a.jpg'], [], { rating: 4 }), {
    collection: 7, beers: [{ uid: 'u', set: { name: 'X' }, images_add: ['a.jpg'] }], tastings: [{ beer_uid: 'u', set: { rating: 4 } }] });
  assert.deepEqual(buildPush(7, 'u', {}, [], ['b.jpg'], {}).beers, [{ uid: 'u', set: {}, images_remove: ['b.jpg'] }]);
});

test('duplicates ignore case and spaces, and the beer itself', () => {
  const rows = [{ uid: 'h', name: 'Hoptimist', brewery: 'Mikkeller' }, { uid: 'o', name: 'Orval', brewery: 'Orval' }];
  assert.equal(findDuplicate(rows, 'HOPTIMIST', ' mikkeller ')?.uid, 'h');
  assert.equal(findDuplicate(rows, 'Hoptimist', 'Mikkeller', 'h'), null);
  assert.equal(findDuplicate(rows, 'Hoptimist', 'Other'), null);
  assert.equal(normKey('  Ølfabrikken   IPA ', 'X'), normKey('ølfabrikken ipa', 'x'));
});

test('a new vote for someone else sends the rating and the date only', () => {
  assert.deepEqual(buildVote(7, 'u', 2, 4, null, '2026-12-06'),
    { collection: 7, beers: [], tastings: [{ beer_uid: 'u', user_id: 2, set: { rating: 4, date: '2026-12-06' } }] });
});

test('a vote on an existing tasting changes the rating only, so their notes and date stay', () => {
  assert.deepEqual(buildVote(7, 'u', 2, 2.5, { rating: 4, notes: 'theirs' }, '2026-12-06').tastings,
    [{ beer_uid: 'u', user_id: 2, set: { rating: 2.5 } }]);
});

test('removing a vote deletes that member\'s tasting', () => {
  assert.deepEqual(buildVote(7, 'u', 2, 0, { rating: 4 }, '2026-12-06').tastings, [{ beer_uid: 'u', user_id: 2, delete: true }]);
});

test('removing a vote keeps a tasting that has more than the vote', () => {
  assert.deepEqual(buildVote(7, 'u', 2, 0, { rating: 4, notes: 'theirs' }, '2026-12-06').tastings, [{ beer_uid: 'u', user_id: 2, set: { rating: 0 } }]);
});

test('buy_again keeps null apart from false', () => {
  const t = { rating: 3, buy_again: null, tags: '' };
  assert.deepEqual(diffTasting(t, { buy_again: null }), {});
  assert.deepEqual(diffTasting(t, { buy_again: false }), { buy_again: false });
  assert.deepEqual(diffTasting({ ...t, buy_again: true }, { buy_again: null }), { buy_again: null });
  assert.deepEqual(diffTasting({ rating: 3 }, { buy_again: null, tags: '' }), {}); // an old row without the fields
  assert.deepEqual(diffTasting(t, { tags: 'citrus,dry' }), { tags: 'citrus,dry' });
  assert.deepEqual(diffTasting(null, { rating: 4, buy_again: null }), { rating: 4, buy_again: null });
});
