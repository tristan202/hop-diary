// Ported 1:1 from app/src/test/java/dk/hopdiary/data/AchievementsTest.kt
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { achievements } from '../js/core/achievements.js';
import { continentOf } from '../js/core/continents.js';

const Beer = (o = {}) => ({ name: '', brewery: '', style: '', country: '', rating: 0, date: '', created: null, ...o });
const TODAY = new Date('2024-01-01T12:00:00');
const done = (beers, today = TODAY) => new Set(achievements(beers, today).filter((a) => a.done).map((a) => a.id));

test('has all 41 with original points', () => {
  const all = achievements([], TODAY);
  assert.equal(all.length, 41);
  assert.equal(new Set(all.map((a) => a.id)).size, 41);
  assert.equal(all.reduce((s, a) => s + a.points, 0), 6271);
  assert.deepEqual([...done([])], ['ach_application_installed']);
});

test('counts distinct countries whatever the spelling', () => {
  const beers = [Beer({ country: 'DK' }), Beer({ country: 'Danmark' }), Beer({ country: 'denmark' }), Beer({ country: 'Belgien' })];
  assert.equal(achievements(beers, TODAY).find((a) => a.id === 'ach_10_countries').progress, 2);
  assert.equal(continentOf('Tyskland'), 'EU');
  assert.equal(continentOf('New Zealand'), 'AU');
  assert.equal(continentOf('Narnia'), null);
});

test('continents and the world', () => {
  const five = ['Danmark', 'Japan', 'Nigeria', 'USA', 'Brasilien'].map((c) => Beer({ country: c }));
  const d = done(five);
  assert.ok(d.has('ach_asia_beer') && d.has('ach_africa_beer') && d.has('ach_south_america_beer'));
  assert.ok(!d.has('ach_world_beers'));
  assert.equal(achievements(five, TODAY).find((a) => a.id === 'ach_world_beers').progress, 5);
  assert.ok(done([...five, Beer({ country: 'Australien' })]).has('ach_world_beers'));
});

test('ratings, age and counts', () => {
  const beers = [...Array(10).keys()].map((i) => i + 1).map((i) => Beer({ name: `b${i}`, brewery: `B${i}`, style: `S${i % 5}`, date: '2023-06-15' }))
    .concat([Beer({ rating: 5.0, date: '2022-12-31' }), Beer({ rating: 0.5, date: '2023-01-01' })]);
  const d = done(beers);
  for (const id of ['ach_1_beer', 'ach_10_beers', 'ach_10_breweries', 'ach_5_styles', 'ach_best_beer', 'ach_worst_beer', 'ach_12_months']) assert.ok(d.has(id), id);
  assert.ok(!d.has('ach_18_months'));
  assert.ok(!d.has('ach_50_beers'));
  assert.ok(!done([Beer({ rating: 0 })]).has('ach_worst_beer')); // 0 = not rated
});

test('a beer without date or created time does not count towards the age', () =>
  assert.ok(!done([Beer({ date: '' })]).has('ach_1_month')));
