import { test } from 'node:test';
import assert from 'node:assert/strict';
import { parseOff } from '../js/core/off.js';

test('reads an Open Food Facts product as label fields', () => {
  const l = parseOff({ status: 1, product: { product_name: 'Pilsner', product_name_da: 'Pilsner DK', brands: 'Carlsberg, Carlsberg Group',
    quantity: '33 cl', nutriments: { alcohol: 4.6 } } });
  assert.deepEqual(l, { name: 'Pilsner DK', brewery: 'Carlsberg', abv: 4.6, size: '33 cl' });
});

test('unknown barcode and missing alcohol', () => {
  assert.equal(parseOff({ status: 0 }), null);
  assert.equal(parseOff({ status: 1, product: { product_name: 'X', nutriments: { alcohol: 0 } } }).abv, null);
});
