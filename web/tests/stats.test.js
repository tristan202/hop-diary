// Ported 1:1 from app/src/test/java/dk/hopdiary/data/CollectionStatsTest.kt
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { collectionStats } from '../js/core/stats.js';

const Beer = (o = {}) => ({ name: '', brewery: '', style: '', country: '', rating: 0, date: '', abv: null, count: 1, ...o });
const beers = [
  Beer({ name: 'A', brewery: 'Mikkeller', country: 'Danmark', date: '2019-05-01', rating: 4.5, abv: 4.6, count: 2 }),
  Beer({ name: 'B', brewery: 'mikkeller', country: 'Danmark', date: '2021-01-02', rating: 3.0, abv: 10.0 }),
  Beer({ name: 'C', brewery: 'Orval', country: 'Belgien', date: '2021-07-07', abv: 6.2, style: 'Trappist' }),
  Beer({ name: 'D', date: '' }),
];
const Bar = (label, value) => ({ label, value });

test('totals', () => {
  const s = collectionStats(beers);
  assert.equal(s.beers, 4);
  assert.equal(s.tastings, 5);
  assert.equal(s.countries, 2);
  assert.equal(s.breweries, 2);
  assert.ok(Math.abs(s.avgRating - 3.75) < 1e-9);
});

test('years have no gaps', () => assert.deepEqual(collectionStats(beers).perYear, [Bar('2019', 1), Bar('2020', 0), Bar('2021', 2)]));

test('ratings and abv buckets', () => {
  const s = collectionStats(beers);
  assert.deepEqual(s.ratings.map((b) => b.label), ['½', '1', '1½', '2', '2½', '3', '3½', '4', '4½', '5']);
  assert.deepEqual(s.ratings.map((b) => b.value), [0, 0, 0, 0, 0, 1, 0, 0, 1, 0]);
  assert.deepEqual(s.abv.map((b) => b.value), [0, 1, 0, 1, 0, 0, 1]);
});

test('top lists merge case and sort by count', () => {
  const s = collectionStats(beers);
  assert.deepEqual(s.topBreweries, [Bar('Mikkeller', 2), Bar('Orval', 1)]);
  assert.deepEqual(s.topCountries, [Bar('Danmark', 2), Bar('Belgien', 1)]);
});

test('empty', () => {
  const s = collectionStats([]);
  assert.equal(s.beers, 0);
  assert.equal(s.avgRating, null);
  assert.deepEqual(s.perYear, []);
});
