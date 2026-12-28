import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createStore } from '../js/core/store.js';

const beer = (uid, rev, extra = {}) => ({ uid, name: uid, brewery: '', images: [], deleted: false, rev, ...extra });

// an api whose sync answers are released by hand, to control their order
function slowApi() {
  const waiting = [];
  const calls = [];
  return {
    calls, waiting,
    call(method, route, opts = {}) {
      calls.push({ method, route, ...opts });
      if (route === 'me') return Promise.resolve({ user: { id: 1 }, collections: [{ id: 1, name: 'A', members: [] }, { id: 2, name: 'B', members: [] }] });
      return new Promise((resolve) => waiting.push({ opts, resolve }));
    },
  };
}

test('an answer for a collection we left is dropped', async () => {
  const api = slowApi();
  const store = createStore(api);
  await store.init();
  const p1 = store.load(1), p2 = store.load(2);
  api.waiting[1].resolve({ rev: 5, beers: [beer('b2', 5)], tastings: [] });
  api.waiting[0].resolve({ rev: 4, beers: [beer('b1', 4)], tastings: [] });
  await Promise.all([p1, p2]);
  assert.equal(store.state.collectionId, 2);
  assert.deepEqual([...store.state.beers.keys()], ['b2']);
  assert.equal(store.state.rev, 5);
});

test('push pulls since the last rev and drops deleted beers', async () => {
  const answers = [
    { rev: 3, beers: [beer('x', 2), beer('y', 3)], tastings: [{ beer_uid: 'x', user_id: 1, rating: 4, deleted: false, rev: 3 }] },
    { rev: 4, rejected: [] },
    { rev: 4, beers: [beer('x', 4, { deleted: true })], tastings: [{ beer_uid: 'x', user_id: 1, rating: 4, deleted: true, rev: 4 }] },
  ];
  const calls = [];
  const api = { call: async (m, r, o = {}) => { calls.push({ m, r, ...o }); return r === 'me' ? { user: { id: 1 }, collections: [{ id: 7, name: 'L', members: [] }] } : answers.shift(); } };
  const store = createStore(api);
  await store.init();
  await store.load(7);
  const res = await store.push({ collection: 7, beers: [{ uid: 'x', delete: true }], tastings: [] });
  assert.deepEqual(res.rejected, []);
  assert.equal(calls.at(-1).query.since, 3);
  assert.deepEqual([...store.state.beers.keys()], ['y']);
  assert.equal(store.state.tastings.size, 0);
  assert.equal(store.state.rev, 4);
});

test('subscribers hear about changes', async () => {
  const api = { call: async (m, r) => (r === 'me' ? { user: { id: 1 }, collections: [] } : { rev: 0, beers: [], tastings: [] }) };
  const store = createStore(api);
  let n = 0;
  const off = store.subscribe(() => n++);
  await store.init();
  assert.ok(n >= 1);
  off();
  const before = n;
  await store.init();
  assert.equal(n, before);
});

test('a failed load does not leave the previous collection on screen', async () => {
  const api = slowApi();
  const store = createStore(api);
  await store.init();
  const p1 = store.load(1);
  api.waiting[0].resolve({ rev: 4, beers: [beer('a1', 4)], tastings: [] });
  await p1;
  const p2 = store.load(2).catch(() => {});
  assert.equal(store.state.beers.size, 0); // already empty while B loads
  api.waiting[1].resolve({ rev: 1, beers: [], tastings: [] });
  await p2;
});

test('push returns the server answer even when the follow-up refresh fails', async () => {
  let n = 0;
  const api = { call: (m, route) => (route === 'me' ? Promise.resolve({ user: { id: 1 }, collections: [] })
    : n++ === 0 ? Promise.resolve({ ok: true, rejected: [] }) : Promise.reject(Object.assign(new Error('x'), { status: 0, error: 'network_error' }))) };
  const store = createStore(api);
  const res = await store.push({ collection: 1, beers: [], tastings: [] });
  assert.deepEqual(res, { ok: true, rejected: [] });
});

test('init: guests get their names on tastings but are not members; requests and others are kept', async () => {
  const me = { user: { id: 1 }, collections: [{ id: 1, name: 'A', members: [{ id: 1, display_name: 'Me' }], guests: [{ id: 9, display_name: 'Guest' }] }], others: [{ id: 2 }], requests: [{ id: 3 }] };
  const store = createStore({ call: async (m, route) => (route === 'me' ? me : { rev: 1, beers: [], tastings: [] }) });
  await store.init(); await store.load(1);
  assert.deepEqual([...store.state.members.keys()], [1]);
  assert.equal(store.state.names.get(9), 'Guest');
  assert.deepEqual([store.state.others.length, store.state.requests.length], [1, 1]);
});
