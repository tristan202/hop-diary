import { test } from 'node:test';
import assert from 'node:assert/strict';
import { transfer, targets } from '../js/core/transfer.js';

const A = `${'a'.repeat(64)}.jpg`, B = `${'b'.repeat(64)}.jpg`;
const beer = (uid, name, o = {}) => ({ uid, name, brewery: 'Br', style: '', country: '', abv: null, ibu: null, blg: null, ebc: '', bottle_size: '', barcode: '', images: [], deleted: false, rev: 1, ...o });
const taste = (beer_uid, user_id = 1, o = {}) => ({ beer_uid, user_id, rating: 4, notes: 'n', date: '2024-01-01', place: 'P', lat: null, lng: null, count: 1, price: null, currency: '', wish: false,
  tags: '', buy_again: null, occasion: 'private', deleted: false, rev: 1, ...o });

/** Two collections (1 = from, 2 = to) that keep what is pushed, like the server. */
function fake(from, to, { onPush, imageUrl } = {}) {
  const db = { 1: from, 2: to }, uploads = [], pushes = [];
  const call = async (method, route, { query, body } = {}) => {
    if (route === 'image') { uploads.push([query.collection, query.name]); return {}; }
    if (method === 'GET') return structuredClone({ rev: 1, ...db[query.collection] });
    pushes.push(body);
    const answer = onPush?.(body, db);
    if (answer) return answer;
    const c = db[body.collection];
    for (const x of body.beers) {
      const old = c.beers.find((b) => b.uid === x.uid);
      if (x.delete) { old.deleted = true; c.tastings.filter((t) => t.beer_uid === x.uid).forEach((t) => { t.deleted = true; }); } else if (old) { Object.assign(old, x.set); old.images.push(...(x.images_add ?? [])); } else c.beers.push(beer(x.uid, '', { ...x.set, images: x.images_add ?? [] }));
    }
    for (const x of body.tastings) {
      if (x.delete) c.tastings.find((t) => t.beer_uid === x.beer_uid && t.user_id === 1).deleted = true;
      else c.tastings.push(taste(x.beer_uid, 1, x.set));
    }
    return { rejected: [] };
  };
  return { db, uploads, pushes, api: { call, imageUrl: imageUrl ?? (async () => 'data:image/jpeg;base64,/9j/') } };
}
const run = (f, uids, move = true) => transfer({ api: f.api, me: { id: 1 }, from: 1, to: 2, uids, move });
const live = (xs) => xs.filter((x) => !x.deleted);

test('move takes the beer, my tasting and the photos along, and leaves nothing behind', async () => {
  const f = fake({ beers: [beer('x', 'Pils', { abv: 5, images: [A] })], tastings: [taste('x')] }, { beers: [], tastings: [] });
  assert.deepEqual(await run(f, ['x']), { done: 1, kept: 0, rejected: [] });
  assert.equal(live(f.db[1].beers).length, 0);
  const b = f.db[2].beers[0], t = f.db[2].tastings[0];
  assert.notEqual(b.uid, 'x');
  assert.deepEqual([b.name, b.abv, b.images], ['Pils', 5, [A]]);
  assert.deepEqual([t.beer_uid, t.rating, t.notes, t.date, t.place, t.occasion], [b.uid, 4, 'n', '2024-01-01', 'P', 'private']);
  assert.deepEqual(f.uploads, [[2, A]]);
});

test('a beer others have tasted stays for them; only my tasting leaves', async () => {
  const f = fake({ beers: [beer('x', 'Pils')], tastings: [taste('x'), taste('x', 2)] }, { beers: [], tastings: [] });
  await run(f, ['x']);
  assert.equal(live(f.db[1].beers).length, 1);
  assert.deepEqual(live(f.db[1].tastings).map((t) => t.user_id), [2]);
  assert.equal(f.db[2].tastings.length, 1);
});

test('copy changes nothing in the first collection', async () => {
  const f = fake({ beers: [beer('x', 'Pils')], tastings: [taste('x')] }, { beers: [], tastings: [] });
  await run(f, ['x'], false);
  assert.ok(f.pushes.every((p) => p.collection === 2));
  assert.equal(f.db[2].beers.length, 1);
});

test('a beer already in the other collection is reused: blank facts filled, no fact overwritten, photos added', async () => {
  const f = fake({ beers: [beer('x', 'pils ', { abv: 5, style: 'Lager', images: [A, B] })], tastings: [taste('x')] },
    { beers: [beer('y', 'Pils', { style: 'Pilsner', images: [A] })], tastings: [taste('y', 2)] });
  await run(f, ['x']);
  assert.equal(f.db[2].beers.length, 1);
  assert.deepEqual([f.db[2].beers[0].abv, f.db[2].beers[0].style, f.db[2].beers[0].images], [5, 'Pilsner', [A, B]]);
  assert.deepEqual(f.uploads, [[2, B]]);
});

test('my other tasting of the beer there is never overwritten, and the one here is kept', async () => {
  const f = fake({ beers: [beer('x', 'Pils')], tastings: [taste('x')] }, { beers: [beer('y', 'Pils')], tastings: [taste('y', 1, { rating: 2 })] });
  assert.deepEqual(await run(f, ['x']), { done: 0, kept: 1, rejected: [] });
  assert.deepEqual(f.pushes, []);
});

test('a move that stopped after the copy is finished by moving again', async () => {
  const f = fake({ beers: [beer('x', 'Pils')], tastings: [taste('x')] }, { beers: [], tastings: [] });
  await run(f, ['x'], false);
  assert.equal((await run(f, ['x'])).done, 1);
  assert.equal(live(f.db[1].beers).length, 0);
  assert.equal(f.db[2].tastings.length, 1);
});

test('what the server refuses, or what changed meanwhile, is not removed', async () => {
  const two = () => [{ beers: [beer('x', 'Pils')], tastings: [taste('x')] }, { beers: [], tastings: [] }];
  const no = fake(...two(), { onPush: (b) => ({ rejected: [{ uid: b.beers[0].uid, reason: 'missing_image' }] }) });
  assert.deepEqual(await run(no, ['x']), { done: 0, kept: 0, rejected: ['missing_image'] });
  assert.equal(live(no.db[1].beers).length, 1);
  const edited = fake(...two(), { onPush: (b, db) => { if (b.collection === 2) db[1].tastings[0].rev = 9; } });
  assert.deepEqual(await run(edited, ['x']), { done: 0, kept: 1, rejected: [] });
  assert.equal(live(edited.db[1].beers).length, 1);
});

test('a photo that cannot be fetched stops the move before anything is removed; one that is gone is left out', async () => {
  const data = () => [{ beers: [beer('x', 'Pils', { images: [A] })], tastings: [taste('x')] }, { beers: [], tastings: [] }];
  const fails = (status) => ({ imageUrl: async () => { throw Object.assign(new Error('x'), { status }); } });
  const down = fake(...data(), fails(500));
  await assert.rejects(run(down, ['x']));
  assert.deepEqual(down.pushes, []);
  const gone = fake(...data(), fails(404));
  assert.equal((await run(gone, ['x'])).done, 1);
  assert.deepEqual(gone.db[2].beers[0].images, []);
});

test("beers I have not tasted are left out", async () => {
  const f = fake({ beers: [beer('x', 'Pils')], tastings: [taste('x', 2)] }, { beers: [], tastings: [] });
  assert.deepEqual(await run(f, ['x']), { done: 0, kept: 0, rejected: [] });
  assert.deepEqual(f.pushes, []);
});

test('targets: my own collections first, then those whose owner must agree', () => {
  const s = { me: { id: 1 }, collectionId: 1, collections: [{ id: 1, name: 'Open', owner_id: 0 }, { id: 2, name: 'Shared, Puddis', owner_id: 2 }, { id: 3, name: 'Mine', owner_id: 1 }, { id: 4, name: 'Lodge', owner_id: 0 }],
    others: [{ id: 5, name: 'Bos', owner_id: 3, owner: 'Bo' }] };
  assert.deepEqual(targets(s).map((c) => [c.id, c.approval]), [[3, false], [4, false], [2, true], [5, true]]);
  assert.deepEqual(targets({ me: { id: 1 }, collectionId: 1, collections: [{ id: 1, name: 'A' }, { id: 2, name: 'B' }] }).map((c) => c.approval), [false]); // a 2.8 server
});
