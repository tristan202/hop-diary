import { h } from './dom.js';
import { t } from '../core/i18n.js';
import { toRows } from '../core/rows.js';
import { filterRows } from '../core/edit.js';
import { ratingLine, photo } from './common.js';

const SORTS = ['NEWEST', 'BEST', 'NAME', 'BREWERY'];
const view = { query: '', sort: localStorage.getItem('hopdiary.sort') || 'NEWEST' };

function listScreen(ctx, wishlist) {
  const s = ctx.store.state;
  ctx.setTitle(wishlist ? t('wishlist') : s.collections.find((c) => c.id === s.collectionId)?.name ?? 'Hop Diary');
  const rows = toRows(s);
  const items = h('div', { class: 'list' });
  const draw = () => {
    items.replaceChildren();
    const shown = filterRows(rows, { query: view.query, sort: view.sort, wishlist });
    if (s.loading && !rows.length) items.append(h('p', { class: 'muted' }, t('loading')));
    else if (!shown.length) items.append(h('p', { class: 'muted' }, view.query ? t('list_no_match') : wishlist ? t('wishlist_empty') : t('list_empty')));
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
  draw();
  return h('div', { class: 'stack' },
    h('div', { class: 'row' }, h('div', { class: 'grow' }, search), sort),
    items,
    h('a', { class: 'btn fab', href: wishlist ? '#/new-wish' : '#/new' }, '+ ', t(wishlist ? 'add_wish' : 'add_beer')));
}

export const list = (ctx) => listScreen(ctx, false);
export const wishlist = (ctx) => listScreen(ctx, true);
list.live = wishlist.live = true;
