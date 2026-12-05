import { test } from 'node:test';
import assert from 'node:assert/strict';
import { iso, continentOf } from '../js/core/continents.js';

test('codes and names in several languages', () => {
  assert.equal(continentOf('DK'), 'EU');
  assert.equal(continentOf('Danmark'), 'EU');
  assert.equal(continentOf('Dänemark'), 'EU');
  assert.equal(continentOf('dania'), 'EU');
  assert.equal(continentOf('usa'), 'NA');
  assert.equal(continentOf('Atlantis'), null);
  assert.equal(iso('Danemark'), 'DK');
  assert.equal(iso('gb_eng'), 'GB_ENG');
  assert.equal(continentOf('GB_SCT'), 'EU');
});
