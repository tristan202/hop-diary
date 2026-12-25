import { test } from 'node:test';
import assert from 'node:assert/strict';
import { planImport, buildPayloads, exportRows } from '../js/core/importer.js';

const entry = (name, brewery, o = {}) => ({ beer: { name, brewery, style: '', country: '', place: '', rating: 0, date: '', abv: null, ibu: null, blg: null,
  ebc: '', price: null, currency: '', bottle_size: '', count: 1, notes: '', barcode: '', lat: null, lng: null, wish: false, ...o }, imageNames: o.images ?? [] });
const row = (uid, name, brewery, mine = null, others = []) => ({ uid, name, brewery, images: [], mine, others, tastings: [mine, ...others].filter(Boolean) });

test('matches on name and brewery, creates the rest', () => {
  const rows = [row('x', 'Hoptimist', 'Mikkeller')];
  const p = planImport([entry(' hoptimist ', 'MIKKELLER', { rating: 4 }), entry('Orval', 'Orval', { rating: 4.5, date: '2020-01-01' }), entry('Pils', '')], rows, 1);
  assert.deepEqual(p.stats, { newBeers: 2, matched: 1, tastings: 3 });
  const m = p.items.find((i) => i.uid === 'x');
  assert.deepEqual(m.beerSet, {}); // the shared facts of an existing beer are left alone
  assert.equal(m.tastingSet.rating, 4);
  assert.equal(p.items.filter((i) => i.isNew).length, 2);
});

test('the same backup twice adds nothing the second time', () => {
  const entries = [entry('A', 'B', { rating: 3 }), entry('C', 'D')];
  const first = planImport(entries, [], 1);
  const rows = first.items.map((i) => row(i.uid, i.beerSet.name, i.beerSet.brewery, { user_id: 1, ...i.tastingSet }));
  const again = planImport(entries, rows, 1);
  assert.deepEqual(again.stats, { newBeers: 0, matched: 2, tastings: 0 });
  assert.ok(again.items.every((i) => !Object.keys(i.tastingSet).length && !Object.keys(i.beerSet).length));
});

test("another member's tasting is never touched", () => {
  const rows = [row('x', 'A', 'B', null, [{ user_id: 2, rating: 5 }])];
  const p = planImport([entry('A', 'B', { rating: 2 })], rows, 1);
  assert.equal(p.stats.tastings, 1);
  assert.equal(p.items[0].tastingSet.rating, 2);
  const payload = buildPayloads(p.items, new Map(), 7)[0];
  assert.ok(payload.tastings.every((t) => t.beer_uid === 'x' && !('user_id' in t)));
});

test('the same beer twice in one backup becomes one beer with the counts added', () => {
  const p = planImport([entry('A', 'B', { count: 2, date: '2020-01-01' }), entry('a', 'b', { count: 3, date: '2019-01-01' })], [], 1);
  assert.equal(p.items.length, 1);
  assert.equal(p.items[0].tastingSet.count, 5);
  assert.equal(p.items[0].tastingSet.date, '2019-01-01');
});

test('values the server would refuse are made valid', () => {
  const p = planImport([entry('x'.repeat(250), 'B', { rating: 3.7, count: 0, barcode: '12-34', lat: 200, currency: 'DANSKE KRONER', date: '2020-02-30' })], [], 1);
  const { beerSet: b, tastingSet: t } = p.items[0];
  assert.equal([...b.name].length, 200);
  assert.equal(b.barcode, '');
  assert.equal(t.rating, 3.5);
  assert.equal(t.count, 1);
  assert.equal(t.lat, null);
  assert.equal(t.currency.length, 10);
  assert.equal(t.date, '');
});

test('images are renamed and payloads come in chunks of 200', () => {
  const entries = Array.from({ length: 450 }, (_, i) => entry(`Beer ${i}`, 'B', { images: i === 0 ? ['old.jpg', 'gone.jpg'] : [] }));
  const p = planImport(entries, [], 1);
  const payloads = buildPayloads(p.items, new Map([['old.jpg', 'a'.repeat(64) + '.jpg']]), 7);
  assert.equal(payloads.length, 3);
  assert.equal(payloads[0].beers.length, 200);
  assert.deepEqual(payloads[0].beers[0].images_add, ['a'.repeat(64) + '.jpg']);
  assert.equal(payloads[0].collection, 7);
});

test('export gives my tastings and wishes with the shared facts', () => {
  const rows = [row('x', 'A', 'B', { user_id: 1, rating: 4, date: '2020-01-01', place: 'P', notes: 'n', count: 2, price: 3, currency: 'DKK', lat: 1, lng: 2, wish: false }),
    row('y', 'C', 'D', { user_id: 1, rating: 0, wish: true }), row('z', 'E', 'F', null, [{ user_id: 2, rating: 5 }])];
  const out = exportRows(rows);
  assert.deepEqual(out.map((b) => b.name), ['A', 'C']);
  assert.equal(out[0].rating, 4);
  assert.equal(out[1].wish, true);
});

test("an existing beer with photos keeps them; one without gets the backup's", () => {
  const rows = [{ ...row('x', 'A', 'B', { user_id: 1, rating: 4 }), images: ['mine.jpg'] }, row('y', 'E', 'F', { user_id: 1, rating: 4 })];
  const p = planImport([entry('A', 'B', { images: ['old.jpg'] }), entry('E', 'F', { rating: 1, style: 'IPA', images: ['late.jpg'] }), entry('C', 'D', { images: ['new.jpg'] })], rows, 1);
  assert.deepEqual(p.items.find((i) => i.uid === 'x').imageNames, []);
  const names = { old: 'a', late: 'b', new: 'c' };
  const map = new Map(Object.entries(names).map(([k, v]) => [`${k}.jpg`, v.repeat(64) + '.jpg']));
  const [payload] = buildPayloads(p.items, map, 1);
  assert.equal(payload.beers.length, 2);
  // only the photo is sent: the beer's facts and my tasting stay as they are
  assert.deepEqual(payload.beers.find((b) => b.uid === 'y'), { uid: 'y', set: {}, images_add: ['b'.repeat(64) + '.jpg'] });
  assert.equal(payload.tastings.length, 1);
});

test('tags and buy again travel through import and export', () => {
  const p = planImport([entry('A', 'B', { rating: 3, tags: 'citrus', buy_again: false }), entry('C', 'D')], [], 1);
  assert.equal(p.items[0].tastingSet.tags, 'citrus');
  assert.equal(p.items[0].tastingSet.buy_again, false);
  assert.equal(p.items[1].tastingSet.tags, '');
  assert.equal(p.items[1].tastingSet.buy_again, null);
  const out = exportRows([row('x', 'A', 'B', { rating: 3, tags: 'dry', buy_again: true })]);
  assert.equal(out[0].tags, 'dry');
  assert.equal(out[0].buy_again, true);
  assert.equal(exportRows([row('y', 'C', 'D', { rating: 3 })])[0].buy_again, null);
});

test('names the beers whose texts were shortened to fit', () => {
  const p = planImport([entry('Long', 'B', { notes: 'x'.repeat(10001) }), entry('Fine', 'B', { notes: 'ok' }), entry('S', 'B', { style: 'y'.repeat(101) })], [], 1);
  assert.deepEqual(p.cut, ['Long', 'S']);
  assert.equal(p.items.find((i) => i.beerSet.name === 'S').beerSet.style.length, 100);
  assert.deepEqual(planImport([entry('Fine', 'B')], [], 1).cut, []);
});
