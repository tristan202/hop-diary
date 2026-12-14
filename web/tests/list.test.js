import { test } from 'node:test';
import assert from 'node:assert/strict';
import { filterRows } from '../js/core/edit.js';

const T = (user, o = {}) => ({ user_id: user, rating: 0, date: '', place: '', wish: false, ...o });
const R = (uid, o = {}, mine = null, others = []) => ({ uid, name: uid, brewery: '', style: '', country: '', rev: 1, avg: null, n: 0,
  ...o, mine, others, tastings: [mine, ...others].filter(Boolean) });

const rows = [
  R('Alpha', { brewery: 'Zeta', avg: 3, rev: 1 }, T(1, { date: '2024-01-01', rating: 2 })),
  R('beta', { brewery: 'Ypsilon', country: 'Belgien', avg: 4.5, rev: 2 }, null, [T(2, { date: '2025-06-01', rating: 4.5 })]),
  R('Gamma', { brewery: 'Xi', rev: 3 }, T(1, { wish: true })),
  R('Delta', { brewery: 'Omega', avg: 5, rev: 4 }, T(1, { wish: true }), [T(2, { rating: 5, date: '2023-01-01' })]),
];
const names = (r) => r.map((x) => x.uid);

test('collection leaves out beers that are only my wish', () =>
  assert.deepEqual(names(filterRows(rows, { sort: 'NAME' })), ['Alpha', 'beta', 'Delta']));

test('wishlist is my wishes only', () => assert.deepEqual(names(filterRows(rows, { wishlist: true, sort: 'NAME' })), ['Delta', 'Gamma']));

test('newest by my date, else the first tasting date', () =>
  assert.deepEqual(names(filterRows(rows, { sort: 'NEWEST' })), ['beta', 'Alpha', 'Delta']));

test('best by my rating, else the average', () =>
  assert.deepEqual(names(filterRows(rows, { sort: 'BEST' })), ['Delta', 'beta', 'Alpha']));

test('brewery order ignores case', () => assert.deepEqual(names(filterRows(rows, { sort: 'BREWERY' })), ['Delta', 'beta', 'Alpha']));

test('search looks at country too', () => assert.deepEqual(names(filterRows(rows, { query: 'belg', sort: 'NAME' })), ['beta']));

test('filters by style, country, my flavors and my buy-again', () => {
  const rs = [
    R('A', { style: 'IPA', country: 'DK' }, T(1, { tags: 'citrus,pine', buy_again: true })),
    R('B', { style: 'Stout', country: 'BE' }, T(1, { tags: 'coffee', buy_again: false })),
    R('C', {}, null, [T(2, { tags: 'pine' })]),
  ];
  const f = (filter) => names(filterRows(rs, { sort: 'NAME', filter }));
  assert.deepEqual(f({ style: 'ipa' }), ['A']);
  assert.deepEqual(f({ country: 'BE' }), ['B']);
  assert.deepEqual(f({ flavor: 'pine' }), ['A']); // only my own tasting counts
  assert.deepEqual(f({ buy_again: false }), ['B']);
  assert.deepEqual(f({}), ['A', 'B', 'C']);
});

test('strongest first, beers without abv last; most tasted by my count', () => {
  const rs = [R('A', { abv: 5 }, T(1, { count: 1 })), R('B', { abv: null }, T(1, { count: 4 })), R('C', { abv: 9 }, T(1, { count: 2 }))];
  assert.deepEqual(names(filterRows(rs, { sort: 'STRONGEST' })), ['C', 'A', 'B']);
  assert.deepEqual(names(filterRows(rs, { sort: 'MOST' })), ['B', 'C', 'A']);
});
