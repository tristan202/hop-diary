import { h } from './dom.js';
import { t, plural } from '../core/i18n.js';
import { toRows, tasted } from '../core/rows.js';
import { achievements } from '../core/achievements.js';
import { scopeSwitch, getScope } from './stats.js';

const CONTINENTS = ['continent_af', 'continent_as', 'continent_au', 'continent_eu', 'continent_na', 'continent_sa'];
const HINT_CONTINENT = ['hint_africa', 'hint_asia', 'hint_australia', 'hint_europe', 'hint_north_america', 'hint_south_america'];

// same texts as ui/AchievementTexts.kt
function texts(a) {
  const count = (p) => plural(p, a.n);
  const inCollection = (p) => t('ach_in_collection', count(p));
  const id = a.id.replace(/^ach_/, '');
  switch (a.kind) {
    case 'INSTALLED': return [t('ach_installed'), t('ach_installed_details'), 'hint_installed'];
    case 'BEERS': return [a.n === 1 ? t('ach_first_beer') : count('beers_count'), inCollection('beers_count'), `hint_${id}`];
    case 'CONTINENT': { const c = t(CONTINENTS[a.n]); return [c, t('ach_continent_details', c), HINT_CONTINENT[a.n]]; }
    case 'WORLD': return [t('ach_world'), t('ach_world_details'), 'hint_world'];
    case 'COUNTRIES': return [count('countries_count'), inCollection('countries_count'), `hint_${id}`];
    case 'BREWERIES': return [count('breweries_count'), inCollection('breweries_count'), `hint_${id}`];
    case 'BEST': return [t('ach_best'), t('ach_best_details'), 'hint_best'];
    case 'WORST': return [t('ach_worst'), t('ach_worst_details'), 'hint_worst'];
    case 'STYLES': return [count('styles_count'), inCollection('styles_count'), a.n === 30 || a.n === 40 ? 'hint_prohibition' : `hint_${id}`];
    case 'MONTHS': return [count('months_count'), t('ach_age_details', count('months_count')), `hint_${id}`];
    default: return [a.id, '', ''];
  }
}

export function achievementsScreen(ctx) {
  ctx.setTitle(t('achievements'));
  const list = achievements(tasted(toRows(ctx.store.state), getScope()));
  const done = list.filter((a) => a.done);
  const pts = (l) => l.reduce((s, a) => s + a.points, 0);
  // unlocked first, then the ones closest to being reached
  const sorted = [...list].sort((a, b) => b.done - a.done || b.progress / b.goal - a.progress / a.goal);
  return h('div', { class: 'stack' },
    scopeSwitch(ctx),
    h('p', { class: 'muted' }, t('ach_summary', done.length, list.length, pts(done), pts(list))),
    h('div', { class: 'list' }, sorted.map((a) => {
      const [caption, details, hint] = texts(a);
      return h('div', { class: `card ach${a.done ? ' done' : ''}` },
        h('div', { class: 'badge', role: 'img', 'aria-label': t(a.done ? 'unlocked' : 'locked') }, a.done ? '🏆' : '🔒'),
        h('div', { class: 'grow' },
          h('div', { class: 'row' }, h('b', { class: 'grow' }, caption), h('span', { class: 'muted small' }, plural('points', a.points))),
          h('div', { class: 'small' }, details),
          a.done ? h('div', { class: 'small muted', style: { fontStyle: 'italic', marginTop: '.3rem' } }, t(hint))
            : a.goal > 1 ? h('div', { class: 'row', style: { marginTop: '.4rem' } },
              h('div', { class: 'progress grow' }, h('div', { style: { width: `${(100 * a.progress) / a.goal}%` } })),
              h('span', { class: 'small' }, `${a.progress}/${a.goal}`)) : null));
    })));
}
achievementsScreen.live = true;
