import { h } from './dom.js';
import { t, plural, language } from '../core/i18n.js';
import { toRows, tasted } from '../core/rows.js';
import { byDay, activeYears, monthGrid, monthsShown, iso } from '../core/calendar.js';
import { scopeSwitch, getScope } from './stats.js';
import { photo, stars, fmtDate, fmt1 } from './common.js';

const view = { onlyActive: false };
const cap = (s) => s.charAt(0).toUpperCase() + s.slice(1);

function dayDialog(ctx, date, beers) {
  const dlg = h('dialog', {});
  const close = () => { dlg.close(); dlg.remove(); };
  dlg.append(h('div', { class: 'stack' },
    h('h2', {}, cap(new Intl.DateTimeFormat(language(), { dateStyle: 'full', timeZone: 'UTC' }).format(new Date(`${date}T00:00:00Z`)))),
    h('div', { class: 'list' }, beers.map((b) => h('a', { class: 'item', href: `#/beer/${b.uid}`, onclick: close },
      photo(ctx.api, ctx.store.state.collectionId, b.images[0], { class: 'thumb', style: { width: '40px', height: '40px' } }),
      h('div', { class: 'grow' }, h('div', { class: 'title' }, b.name || t('untitled')), h('div', { class: 'sub' }, [b.brewery, b.place].filter(Boolean).join(' · '))),
      h('span', { class: 'stars' }, stars(b.rating))))),
    h('div', { class: 'row', style: { justifyContent: 'flex-end' } }, h('button', { class: 'text', onclick: close }, t('close')))));
  dlg.addEventListener('close', () => dlg.remove());
  document.body.append(dlg);
  dlg.showModal();
}

function month(ctx, y, m, days) {
  const todayIso = new Date().toISOString().slice(0, 10);
  const active = [...days.keys()].filter((d) => d.startsWith(iso(y, m, 1).slice(0, 8))).length;
  const weekdays = [...Array(7)].map((_, i) => new Intl.DateTimeFormat(language(), { weekday: 'narrow', timeZone: 'UTC' }).format(new Date(Date.UTC(2024, 0, 1 + i)))); // 1 Jan 2024 was a Monday
  return h('section', { class: 'card month', id: `y${y}`, dataset: { year: String(y) } },
    h('div', { class: 'row' }, h('h3', { class: 'grow' }, cap(new Intl.DateTimeFormat(language(), { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(new Date(Date.UTC(y, m - 1, 1))))),
      active ? h('span', { class: 'muted small' }, plural('active_days', active)) : null),
    h('table', {}, h('thead', {}, h('tr', {}, weekdays.map((w) => h('th', {}, w)))),
      h('tbody', {}, monthGrid(y, m).map((week) => h('tr', {}, week.map((d) => {
        if (d === null) return h('td', {});
        const key = iso(y, m, d), n = days.get(key)?.length ?? 0;
        const label = n ? `${fmtDate(key)}: ${plural('beers_count', n)}` : fmtDate(key);
        return h('td', {}, h('button', { type: 'button', class: n ? `l${Math.min(n, 3)}` : '', disabled: !n, 'aria-label': label, title: label,
          style: key === todayIso ? { outline: '1px solid var(--primary)' } : null, onclick: () => dayDialog(ctx, key, days.get(key)) }, String(d)));
      }))))));
}

export function calendarScreen(ctx) {
  ctx.setTitle(t('calendar'));
  const days = byDay(tasted(toRows(ctx.store.state), getScope()));
  const top = h('div', { class: 'row' }, scopeSwitch(ctx), h('span', { class: 'grow' }),
    days.size ? h('button', { class: 'tonal', onclick: () => { view.onlyActive = !view.onlyActive; ctx.rerender(); } },
      t(view.onlyActive ? 'show_all_days' : 'show_active_days')) : null);
  if (!days.size) return h('div', { class: 'stack' }, top, h('p', { class: 'muted' }, t('calendar_empty')));
  const years = activeYears(days);
  const yearChips = years.length > 1 ? h('div', { class: 'row' }, years.map(({ year, days: n }) =>
    h('button', { class: 'chip', 'aria-label': t('go_to_year', year, plural('active_days', n)),
      onclick: () => document.querySelector(`[data-year="${year}"]`)?.scrollIntoView({ behavior: 'smooth', block: 'start' }) }, `${year} · ${n}`))) : null;
  let body;
  if (view.onlyActive) {
    body = h('div', { class: 'list' }, [...days.keys()].sort().reverse().map((d) => {
      const bs = days.get(d), rated = bs.filter((b) => b.rating > 0);
      const avg = rated.length ? rated.reduce((s, b) => s + b.rating, 0) / rated.length : null;
      return h('button', { class: 'item', style: { width: '100%', textAlign: 'left', color: 'inherit', borderRadius: 'var(--radius)' }, dataset: { year: d.slice(0, 4) },
        onclick: () => dayDialog(ctx, d, bs) },
        h('div', { class: 'grow' }, h('div', { class: 'title' }, cap(fmtDate(d))),
          h('div', { class: 'sub' }, [plural('beers_count', bs.length), avg !== null ? t('avg_rating', fmt1(avg)) : null, bs.map((b) => b.name).join(', ')].filter(Boolean).join(' · '))));
    }));
  } else {
    body = h('div', { class: 'months' }, monthsShown(days).map(([y, m]) => month(ctx, y, m, days)));
  }
  return h('div', { class: 'stack' }, top, h('p', { class: 'muted small' }, plural('active_days', days.size)), yearChips, body);
}
calendarScreen.live = true;
