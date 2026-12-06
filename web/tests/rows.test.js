import { test } from 'node:test';
import assert from 'node:assert/strict';
import { toRows, tasted, roundHalf } from '../js/core/rows.js';

const B = (uid, extra = {}) => ({ uid, name: uid.toUpperCase(), brewery: 'Br', style: '', country: 'DK', abv: 5, ibu: null, blg: null, ebc: '',
  bottle_size: '', barcode: '', images: [], deleted: false, rev: 1, ...extra });
const T = (uid, user, extra = {}) => ({ beer_uid: uid, user_id: user, rating: 0, notes: '', date: '', place: '', lat: null, lng: null,
  count: 1, price: null, currency: '', wish: false, deleted: false, rev: 1, ...extra });

function state(beers, tastings) {
  return {
    me: { id: 1 }, members: new Map([[1, 'Lord Allan'], [2, 'Lord Puddi'], [3, 'Lord Bo']]),
    beers: new Map(beers.map((b) => [b.uid, b])),
    tastings: new Map(tastings.map((t) => [`${t.beer_uid}|${t.user_id}`, t])),
  };
}

test('average of the ratings given, mine and the others', () => {
  const s = state([B('a')], [T('a', 1, { rating: 4 }), T('a', 2, { rating: 3, notes: 'ok' }), T('a', 3)]);
  const [r] = toRows(s);
  assert.equal(r.avg, 3.5);
  assert.equal(r.n, 2);
  assert.equal(r.mine.rating, 4);
  assert.deepEqual(r.others.map((o) => [o.display_name, o.rating]), [['Lord Puddi', 3], ['Lord Bo', 0]]);
});

test('unknown member gets a placeholder name, deleted ones are left out', () => {
  const s = state([B('a'), B('gone', { deleted: true })], [T('a', 9, { rating: 2 }), T('a', 2, { deleted: true })]);
  const rows = toRows(s);
  assert.equal(rows.length, 1);
  assert.equal(rows[0].mine, null);
  assert.equal(rows[0].others.length, 1);
  assert.equal(rows[0].others[0].display_name, null);
  assert.equal(rows[0].others[0].user_id, 9);
});

test('mine leaves out wishes and beers I have not tasted', () => {
  const s = state([B('a'), B('w'), B('o')], [T('a', 1, { rating: 4, date: '2024-01-02' }), T('w', 1, { wish: true }), T('o', 2, { rating: 5 })]);
  const mine = tasted(toRows(s), 'mine');
  assert.deepEqual(mine.map((b) => [b.uid, b.rating, b.date, b.country]), [['a', 4, '2024-01-02', 'DK']]);
});

test('whole collection: average, sum of counts, earliest dated tasting', () => {
  const s = state([B('a'), B('w')], [
    T('a', 1, { rating: 4, date: '2024-05-01', place: 'Bar', count: 2 }),
    T('a', 2, { rating: 3, date: '2023-01-01', place: 'Home', lat: 55, lng: 12 }),
    T('a', 3, { rating: 0, date: '' }),
    T('w', 1, { wish: true }),
  ]);
  const all = tasted(toRows(s), 'all');
  assert.equal(all.length, 1);
  assert.deepEqual([all[0].rating, all[0].count, all[0].date, all[0].place, all[0].lat], [3.5, 4, '2023-01-01', 'Home', 55]);
});

test('roundHalf rounds to the nearest half star, halves up', () => {
  assert.deepEqual([3.25, 3.74, 3.75, 1, 4.24].map(roundHalf), [3.5, 3.5, 4, 1, 4]);
});

test('score is the average rounded to half a star; no votes, no score', () => {
  const s = state([B('a'), B('b')], [T('a', 1, { rating: 4 }), T('a', 2, { rating: 3 }), T('a', 3, { rating: 3 }), T('b', 1, { wish: true })]);
  const [a, b] = toRows(s);
  assert.equal(a.score, 3.5); // 3.33
  assert.equal(b.score, null);
});

test('wishes do not count in the lodge rating', () => {
  const [r] = toRows(state([B('a')], [T('a', 1, { rating: 4 }), T('a', 2, { rating: 1, wish: true })]));
  assert.equal(r.score, 4);
  assert.equal(r.n, 1);
});
