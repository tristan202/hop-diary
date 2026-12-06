import { h } from './dom.js';
import { t, plural } from '../core/i18n.js';
import { toRows, tasted, tastes } from '../core/rows.js';
import { collectionStats, flavorStats } from '../core/stats.js';
import { columns, hbars } from './charts.js';
import { fmt1 } from './common.js';

export const getScope = () => (localStorage.getItem('hopdiary.scope') === 'all' ? 'all' : 'mine');

/** "Mine / Whole collection" switch shared by statistics, achievements, calendar and map. */
export function scopeSwitch(ctx) {
  const cur = getScope();
  const chip = (v, label) => h('button', { type: 'button', class: 'chip', 'aria-pressed': String(cur === v),
    onclick: () => { localStorage.setItem('hopdiary.scope', v); ctx.rerender(); } }, label);
  return h('div', { class: 'row', role: 'group' }, chip('mine', t('scope_mine')), chip('all', t('scope_all')));
}

export function statsScreen(ctx) {
  const st = ctx.store.state;
  ctx.setTitle(t('stats'));
  const rows = toRows(st);
  const beers = tasted(rows, getScope());
  const s = collectionStats(beers);
  const f = flavorStats(tastes(rows, getScope()));
  const tile = (value, label) => h('div', { class: 'tile' }, h('b', {}, value), h('span', { class: 'muted small' }, label));
  const card = (title, sub, chart) => h('section', { class: 'card stack' }, h('div', {}, h('h2', {}, t(title)), h('div', { class: 'muted small' }, t(sub))), chart);
  const body = !beers.length ? [h('p', { class: 'muted' }, t('stats_empty'))] : [
    h('div', { class: 'tiles' },
      tile(String(s.beers), plural('beers_word', s.beers)), tile(String(s.tastings), plural('tastings_word', s.tastings)),
      tile(String(s.countries), plural('countries_word', s.countries)), tile(String(s.breweries), plural('breweries_word', s.breweries)),
      tile(s.avgRating === null ? '–' : fmt1(s.avgRating), t('avg_stars'))),
    s.perYear.length ? card('chart_per_year', 'chart_per_year_sub', columns(s.perYear)) : null,
    s.ratings.some((b) => b.value) ? card('rating', 'chart_ratings_sub', columns(s.ratings)) : null,
    s.abv.some((b) => b.value) ? card('field_abv', 'chart_count_sub', columns(s.abv)) : null,
    s.topCountries.length ? card('chart_countries', 'chart_top_sub', hbars(s.topCountries)) : null,
    s.topBreweries.length ? card('chart_breweries', 'chart_top_sub', hbars(s.topBreweries)) : null,
    s.topStyles.length ? card('chart_styles', 'chart_top_sub', hbars(s.topStyles)) : null,
    // the label carries the average rating of the tastings with that word
    f.tags.length ? card('flavors', 'chart_top_sub', hbars(f.tags.map((x) => ({ label: `${t(`flavor_${x.key}`)}${x.avg === null ? '' : ` · ${fmt1(x.avg)}★`}`, value: x.count })))) : null,
    f.answers ? h('section', { class: 'card stack' }, h('h2', {}, t('buy_again')),
      h('p', {}, t('buy_again_share', `${Math.round((100 * f.yes) / f.answers)} %`, f.answers))) : null,
  ];
  return h('div', { class: 'stack' }, scopeSwitch(ctx), ...body);
}
statsScreen.live = true;
