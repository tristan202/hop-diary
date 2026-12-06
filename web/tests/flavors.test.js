import { test } from 'node:test';
import assert from 'node:assert/strict';
import { FLAVORS, parseTags, toggleTag } from '../js/core/flavors.js';
import { flavorStats } from '../js/core/stats.js';
import { tastes } from '../js/core/rows.js';

test('16 fixed keys', () => {
  assert.equal(FLAVORS.length, 16);
  assert.equal(FLAVORS[0], 'citrus');
  assert.equal(FLAVORS[15], 'creamy');
});

test('toggle keeps unknown keys and their order', () => {
  assert.equal(toggleTag('citrus,smoky', 'coffee'), 'citrus,smoky,coffee');
  assert.equal(toggleTag('citrus,smoky', 'citrus'), 'smoky');
  assert.equal(toggleTag('', 'dry'), 'dry');
  assert.deepEqual(parseTags(''), []);
  assert.deepEqual(parseTags(' citrus, ,coffee '), ['citrus', 'coffee']);
});

test('flavorStats counts tags, averages rated ones, buy again of answers', () => {
  const s = flavorStats([
    { tags: 'citrus', buy_again: true, rating: 4 },
    { tags: 'citrus,coffee', buy_again: false, rating: 2 },
    { tags: 'coffee,smoky', buy_again: null, rating: 0 },
  ]);
  assert.deepEqual(s.tags, [{ key: 'citrus', count: 2, avg: 3 }, { key: 'coffee', count: 2, avg: 2 }]);
  assert.equal(s.yes, 1);
  assert.equal(s.answers, 2);
});

test('flavorStats: a tag only on unrated tastings has no average; top limits', () => {
  const s = flavorStats([{ tags: 'dry,sour,berry', buy_again: null, rating: 0 }], 2);
  assert.deepEqual(s.tags, [{ key: 'sour', count: 1, avg: null }, { key: 'berry', count: 1, avg: null }]);
  assert.equal(s.answers, 0);
});

test('tastes: mine or every member, wishes left out', () => {
  const rows = [
    { mine: { tags: 'citrus', buy_again: true, rating: 4 }, tastings: [{ tags: 'citrus', buy_again: true, rating: 4 }, { tags: 'dry', buy_again: null, rating: 3 }] },
    { mine: { wish: true, tags: '', rating: 0 }, tastings: [{ wish: true, rating: 0 }] },
    { mine: null, tastings: [{ tags: 'sour', rating: 2 }] },
  ];
  assert.deepEqual(tastes(rows, 'mine'), [{ tags: 'citrus', buy_again: true, rating: 4 }]);
  assert.deepEqual(tastes(rows, 'all').map((t) => t.tags), ['citrus', 'dry', 'sour']);
  assert.equal(tastes(rows, 'all')[2].buy_again, null);
});
