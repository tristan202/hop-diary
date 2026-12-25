import { h } from './dom.js';
import { t, language } from '../core/i18n.js';
import { FLAVORS, parseTags } from '../core/flavors.js';
import { OCCASIONS } from '../core/occasion.js';
import { toRows } from '../core/rows.js';
import { filterRows } from '../core/edit.js';
import { ratingLine, photo } from './common.js';

const SORTS = ['NEWEST', 'BEST', 'NAME', 'BREWERY', 'STRONGEST', 'MOST'];
const view = { query: '', sort: localStorage.getItem('hopdiary.sort') || 'NEWEST', filter: {} };

const countryName = (c) => { try { return (c.length === 2 && new Intl.DisplayNames([language()], { type: 'region' }).of(c.toUpperCase())) || c; } catch { return c; } };
const distinct = (vals) => [...new Map(vals.map((v) => String(v ?? '').trim()).filter(Boolean).map((v) => [v.toLowerCase(), v])).values()]
  .sort((a, b) => a.localeCompare(b, language(), { sensitivity: 'base' }));

/** A select for one filter part: "" = all. */
function filterSelect(label, key, values, name, onchange) {
  const sel = h('select', { 'aria-label': label, style: { width: 'auto' }, onchange: () => onchange(sel.value) },
    h('option', { value: '' }, `${label}: ${t('filter_all')}`),
    values.map((v) => h('option', { value: v, selected: String(view.filter[key] ?? '') === v }, `${label}: ${name(v)}`)));
  return sel;
}

function listScreen(ctx, wishlist) {
  const s = ctx.store.state;
  ctx.setTitle(wishlist ? t('wishlist') : s.collections.find((c) => c.id === s.collectionId)?.name ?? 'Hop Diary');
  const rows = toRows(s);
  const items = h('div', { class: 'list' });
  const draw = () => {
    items.replaceChildren();
    const shown = filterRows(rows, { query: view.query, sort: view.sort, wishlist, filter: view.filter });
    if (s.loading && !rows.length) items.append(h('p', { class: 'muted' }, t('loading')));
    else if (!shown.length) items.append(h('p', { class: 'muted' }, view.query || Object.values(view.filter).some((v) => v !== '' && v !== null && v !== undefined) ? t('list_no_match') : wishlist ? t('wishlist_empty') : t('list_empty')));
    for (const r of shown) {
      const sub = [r.brewery, r.style].filter(Boolean).join(' · ');
      items.append(h('a', { class: 'item', href: `#/beer/${r.uid}` },
        photo(ctx.api, s.collectionId, r.images[0], { class: 'thumb' }),
        h('div', { class: 'grow' },
          h('div', { class: 'title' }, r.name || t('untitled')),
          sub ? h('div', { class: 'sub' }, sub) : null,
          h('div', { class: 'sub' }, ratingLine(r)))));
    }
  };
  const search = h('input', { type: 'search', placeholder: t('search_hint'), value: view.query, 'aria-label': t('search_hint'),
    oninput: () => { view.query = search.value; draw(); } });
  const sort = h('select', { 'aria-label': t('sort'), style: { width: 'auto' }, onchange: () => { view.sort = sort.value; localStorage.setItem('hopdiary.sort', view.sort); draw(); } },
    SORTS.map((k) => h('option', { value: k, selected: k === view.sort }, t(`sort_${k.toLowerCase()}`))));
  // the filter menus offer what the shown list (collection or wishlist) holds
  const here = filterRows(rows, { wishlist });
  const set = (key, v) => { view.filter = { ...view.filter, [key]: v }; draw(); };
  const filters = h('div', { class: 'row wrap' },
    filterSelect(t('field_style'), 'style', distinct(here.map((r) => r.style)), (v) => v, (v) => set('style', v)),
    filterSelect(t('field_country'), 'country', distinct(here.map((r) => r.country)), countryName, (v) => set('country', v)),
    wishlist ? null : filterSelect(t('flavors'), 'flavor', FLAVORS.filter((k) => here.some((r) => parseTags(r.mine?.tags).includes(k))),
      (k) => t(`flavor_${k}`), (v) => set('flavor', v)),
    wishlist ? null : filterSelect(t('buy_again'), 'buy_again', ['true', 'false'], (v) => t(v === 'true' ? 'answer_yes' : 'answer_no'),
      (v) => set('buy_again', v === '' ? null : v === 'true')),
    wishlist ? null : filterSelect(t('occasion'), 'occasion', OCCASIONS, (v) => t(`occasion_${v}`), (v) => set('occasion', v)));
  draw();
  return h('div', { class: 'stack' },
    h('div', { class: 'row' }, h('div', { class: 'grow' }, search), sort),
    filters,
    items,
    h('a', { class: 'btn fab', href: wishlist ? '#/new-wish' : '#/new' }, '+ ', t(wishlist ? 'add_wish' : 'add_beer')));
}

export const list = (ctx) => listScreen(ctx, false);
export const wishlist = (ctx) => listScreen(ctx, true);
list.live = wishlist.live = true;
