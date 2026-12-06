// Ported from app/src/test/java/dk/hopdiary/data/LegacyBackupTest.kt (same fixture)
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parse, write } from '../js/core/legacy.js';

const fixture = readFileSync(new URL('./fixtures/_BeersDatabase.xml', import.meta.url), 'utf8');

test('parses current format', () => {
  const { beer: b, imageNames } = parse(fixture)[0];
  assert.equal(b.name, 'Carlsberg Øl & Co');
  assert.equal(b.place, 'København');
  assert.equal(b.notes, 'Fin og frisk\nAnden linje');
  assert.equal(b.date, '2016-12-24');
  assert.equal(b.rating, 3.5);
  assert.equal(b.abv, 4.6);
  assert.equal(b.ibu, 20);
  assert.equal(b.blg, null);
  assert.equal(b.bottle_size, '33 cl');
  assert.equal(b.count, 3);
  assert.deepEqual(imageNames, ['IMG_123.jpg', 'IMG_124.jpg']);
});

test('parses old column name format', () => {
  const { beer: b, imageNames } = parse(fixture)[1];
  assert.equal(b.brewery, 'Guinness');
  assert.equal(b.notes, 'Line one\nLine two');
  assert.equal(b.abv, null); // -1 = not set
  assert.equal(b.date, '2014-02-01');
  assert.equal(b.count, 1);
  assert.deepEqual(imageNames, ['old.jpg']);
});

test('export round trips', () => {
  const original = parse(fixture).map(({ beer, imageNames }, i) => ({ ...beer, images: imageNames,
    barcode: i === 0 ? '7310070002402' : '', lat: i === 0 ? -33.8688 : null, lng: i === 0 ? 151.2093 : null, wish: i === 1 }));
  const again = parse(write(original)).map(({ beer, imageNames }) => ({ ...beer, images: imageNames }));
  assert.deepEqual(again, original);
});

test('special characters survive', () => {
  const b = { name: 'Ølfabrikken 🍺 & <co> "x" 100% (ok)!', brewery: "O'Hara's", notes: 'a\nb  c', place: '', style: '', country: 'DK', rating: 4, date: '2024-02-29',
    abv: null, ibu: null, blg: null, ebc: '', price: null, currency: '', bottle_size: '', count: 1, barcode: '', lat: null, lng: null, wish: false, images: [] };
  const [{ beer }] = parse(write([b]));
  assert.equal(beer.name, b.name);
  assert.equal(beer.brewery, b.brewery);
  assert.equal(beer.notes, b.notes);
  assert.equal(beer.date, '2024-02-29');
});

test('entities and self-closing tags', () => {
  const [{ beer }] = parse('<beers><beer><name>A&amp;B&#248;</name><style/><country>BE</country></beer></beers>');
  assert.equal(beer.name, 'A&Bø');
  assert.equal(beer.style, '');
});

test('tags and buy again round trip; missing means none and unanswered', () => {
  const base = { name: 'A', brewery: 'B', rating: 4, count: 1 };
  const [a, b, c] = parse(write([{ ...base, tags: 'citrus,coffee', buy_again: false }, { ...base, buy_again: true }, base])).map((e) => e.beer);
  assert.equal(a.tags, 'citrus,coffee');
  assert.equal(a.buy_again, false);
  assert.equal(b.buy_again, true);
  assert.equal(c.tags, '');
  assert.equal(c.buy_again, null);
});
