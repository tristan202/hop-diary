import { test } from 'node:test';
import assert from 'node:assert/strict';
import { suggestions } from '../js/core/edit.js';

test('earlier entries are offered once per field, whatever the spelling, and empty ones are not', () => {
  const s = suggestions([
    { brewery: 'Thisted Bryghus', style: 'IPA', country: 'DK', bottle_size: '50 cl', mine: { place: 'Kro', currency: 'DKK' } },
    { brewery: ' thisted bryghus ', style: '', mine: { place: '', currency: 'DKK' } },
    { brewery: 'Aarhus Bryghus', style: null, mine: null },
  ]);
  assert.deepEqual(s.brewery.map((x) => x.toLowerCase()), ['aarhus bryghus', 'thisted bryghus']);
  assert.deepEqual(s.style, ['IPA']);
  assert.deepEqual([s.country, s.bottle_size, s.place, s.currency], [['DK'], ['50 cl'], ['Kro'], ['DKK']]);
});
