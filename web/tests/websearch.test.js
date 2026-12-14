import { test } from 'node:test';
import assert from 'node:assert/strict';
import { fillFromLabel } from '../js/core/edit.js';

test('fills only empty fields, never overwrites', () => {
  const label = { name: 'Other', brewery: 'Mikkeller', style: 'IPA', country: 'DK', abv: 6.5, ibu: 40, size: '' };
  const r = fillFromLabel(label, { name: 'Hoptimist', brewery: '', style: ' ', country: '', abv: '', ibu: '35', bottle_size: '' });
  assert.deepEqual(r, { brewery: 'Mikkeller', style: 'IPA', country: 'DK', abv: '6.5' });
});

test('nothing found fills nothing', () =>
  assert.deepEqual(fillFromLabel({ name: '', abv: null }, { name: '', abv: '' }), {}));
