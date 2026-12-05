import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { setLanguage, t, plural, pickLanguage, LANGS } from '../js/core/i18n.js';

const table = (l) => JSON.parse(readFileSync(new URL(`../i18n/${l}.json`, import.meta.url), 'utf8'));

test('t fills numbered arguments', () => {
  setLanguage('da', table('da'));
  assert.equal(t('avg_rating', '3.8'), 'gns. 3.8');
});

test('unknown key falls back to the key', () => assert.equal(t('ukendt_nøgle'), 'ukendt_nøgle'));

test('plural picks one and other', () => {
  setLanguage('en', table('en'));
  assert.equal(plural('beers_count', 1), '1 beer');
  assert.equal(plural('beers_count', 5), '5 beers');
  setLanguage('da', table('da'));
  assert.equal(plural('beers_count', 5), '5 øl');
});

test('plural picks Polish few and many', () => {
  const p = table('pl');
  setLanguage('pl', p);
  const [, few, many] = p.p.beers_count;
  assert.equal(plural('beers_count', 2), few.replace('%d', '2'));
  assert.equal(plural('beers_count', 5), many.replace('%d', '5'));
  assert.equal(plural('beers_count', 22), few.replace('%d', '22'));
});

test('pickLanguage', () => {
  assert.equal(pickLanguage(['nn-NO', 'en']), 'nb');
  assert.equal(pickLanguage(['pt-BR']), 'en');
  assert.equal(pickLanguage(['da-DK']), 'da');
});

test('every language file has the same keys', () => {
  const files = readdirSync(new URL('../i18n/', import.meta.url)).filter((f) => f.endsWith('.json'));
  assert.equal(files.length, 11);
  const en = table('en');
  for (const l of LANGS) {
    const x = table(l);
    assert.deepEqual(Object.keys(x.s).sort(), Object.keys(en.s).sort(), l);
    assert.deepEqual(Object.keys(x.p).sort(), Object.keys(en.p).sort(), l);
  }
});
