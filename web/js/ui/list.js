import { h } from './dom.js';
import { t, plural, language } from '../core/i18n.js';
import { FLAVORS, parseTags } from '../core/flavors.js';
import { OCCASIONS } from '../core/occasion.js';
import { toRows } from '../core/rows.js';
import { filterRows, distinct } from '../core/edit.js';
import { transfer, targets } from '../core/transfer.js';
import { ratingLine, photo, confirmDialog } from './common.js';
import { errorText } from './shell.js';
import { requestCards } from './requests.js';

const SORTS = ['NEWEST', 'BEST', 'NAME', 'BREWERY', 'STRONGEST', 'MOST'];
const view = { query: '', sort: localStorage.getItem('hopdiary.sort') || 'NEWEST', filter: {} };
const picking = { cid: null, uids: new Set(), to: null }; // choosing beers to move or copy out of collection [cid]; null = not choosing

const countryName = (c) => { try { return (c.length === 2 && new Intl.DisplayNames([language()], { type: 'region' }).of(c.toUpperCase())) || c; } catch { return c; } };

/** A select for one filter part: "" = all. Closed and unused it shows [label]; the open menu lists only the choices. */
function filterSelect(label, key, values, name, onchange) {
  const sel = h('select', { 'aria-label': label, title: label, style: { width: 'auto' }, onchange: () => onchange(sel.value),
    // back to the label only on leaving: at once would trap the arrow keys on "All"
    onblur: () => { if (!sel.value) sel.selectedIndex = 0; } },
    h('option', { value: '', hidden: true }, label),
    h('option', { value: '' }, t('filter_all')),
    values.map((v) => h('option', { value: v, selected: String(view.filter[key] ?? '') === v }, name(v))));
  return sel;
}

/** Moves or copies the chosen beers behind a dialog that stays until it is done, so the collection cannot be switched meanwhile. */
async function runTransfer(ctx, to, move) {
  const { me, collectionId: from } = ctx.store.state;
  const uids = [...picking.uids];
  const question = t(move ? 'move_title' : 'copy_title', uids.length, to.name);
  if (to.approval) {
    if (!(await confirmDialog(question, t('request_text', to.owner), t(move ? 'move' : 'copy')))) return;
    try {
      const r = await ctx.api.call('POST', 'requests', { body: { from, to: to.id, uids, move } });
      picking.cid = null;
      ctx.toast(t('request_sent', to.owner, r.n));
      await ctx.store.init();
    } catch (e) { ctx.toast(errorText(e)); }
    ctx.rerender();
    return;
  }
  if (!(await confirmDialog(question, t(move ? 'move_text' : 'copy_text'), t(move ? 'move' : 'copy')))) return;
  const status = h('p', { role: 'status' }, t('loading'));
  const close = h('button', { type: 'button', disabled: true, onclick: () => dlg.close() }, t('close'));
  const dlg = h('dialog', { oncancel: (e) => { if (close.disabled) e.preventDefault(); }, onclose: () => dlg.remove() }, h('div', { class: 'stack' }, status, close));
  document.body.append(dlg);
  dlg.showModal();
  let text;
  try {
    const r = await transfer({ api: ctx.api, me, from, to: to.id, uids, move, onProgress: (n, all) => { status.textContent = t('transfer_progress', n + 1, all); } });
    text = [t(move ? 'moved_n' : 'copied_n', r.done), r.kept ? t('transfer_kept', r.kept) : '', ...r.rejected.map((x) => t(`rejected_${x}`))].filter(Boolean).join(' · ');
    picking.cid = null;
  } catch (e) { text = `${errorText(e)} ${t('transfer_stopped')}`; }
  try { await ctx.store.refresh(); } catch { /* the next refresh catches up */ }
  status.textContent = text;
  close.disabled = false;
  ctx.rerender();
}

function listScreen(ctx, wishlist) {
  const s = ctx.store.state;
  const others = targets(s);
  const choosing = picking.cid !== null && picking.cid === s.collectionId;
  ctx.setTitle(wishlist ? t('wishlist') : s.collections.find((c) => c.id === s.collectionId)?.name ?? 'Hop Diary');
  const rows = toRows(s);
  const items = h('div', { class: 'list' });
  const counter = h('div', { class: 'muted small', role: 'status' });
  const draw = () => {
    items.replaceChildren();
    const shown = filterRows(rows, { query: view.query, sort: view.sort, wishlist, filter: view.filter });
    const total = plural(wishlist ? 'wishes_count' : 'beers_count', here.length);
    counter.textContent = s.loading ? '' : shown.length === here.length ? total : t('shown_of', shown.length, total);
    if (s.loading && !rows.length) items.append(h('p', { class: 'muted' }, t('loading')));
    else if (!shown.length) items.append(h('p', { class: 'muted' }, view.query || Object.values(view.filter).some((v) => v !== '' && v !== null && v !== undefined) ? t('list_no_match') : wishlist ? t('wishlist_empty') : t('list_empty')));
    pickBar?.update(shown);
    for (const r of shown) {
      const sub = [r.brewery, r.style].filter(Boolean).join(' · ');
      const box = choosing && h('input', { type: 'checkbox', checked: picking.uids.has(r.uid), disabled: !r.mine,
        onchange: () => { picking.uids[box.checked ? 'add' : 'delete'](r.uid); pickBar.update(shown); } });
      items.append(h(choosing ? 'label' : 'a', { class: 'item', href: choosing ? null : `#/beer/${r.uid}` }, box,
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
    filterSelect(t('field_country'), 'country', distinct(here.map((r) => r.country)).sort((a, b) => countryName(a).localeCompare(countryName(b), language())), countryName, (v) => set('country', v)),
    wishlist ? null : filterSelect(t('flavors'), 'flavor', FLAVORS.filter((k) => here.some((r) => parseTags(r.mine?.tags).includes(k))),
      (k) => t(`flavor_${k}`), (v) => set('flavor', v)),
    wishlist ? null : filterSelect(t('buy_again'), 'buy_again', ['true', 'false'], (v) => t(v === 'true' ? 'answer_yes' : 'answer_no'),
      (v) => set('buy_again', v === '' ? null : v === 'true')),
    wishlist ? null : filterSelect(t('occasion'), 'occasion', OCCASIONS, (v) => t(`occasion_${v}`), (v) => set('occasion', v)));
  const pickBar = choosing ? createPickBar() : null;
  function createPickBar() {
    let shown = [];
    const count = h('b', { role: 'status' });
    const to = h('select', { 'aria-label': t('to_collection'), style: { width: 'auto' }, onchange: () => { picking.to = Number(to.value); } },
      others.map((c) => h('option', { value: String(c.id), selected: c.id === picking.to }, c.approval ? t('needs_approval', c.name, c.owner) : c.name)));
    const go = [true, false].map((move) => h('button', { class: move ? null : 'tonal', onclick: () => runTransfer(ctx, others.find((c) => c.id === Number(to.value)), move) }, t(move ? 'move' : 'copy')));
    const pick = (uids) => { picking.uids = new Set(uids); draw(); };
    return {
      el: h('div', { class: 'card stack pickbar' }, h('div', { class: 'muted small' }, t('pick_text')),
        h('div', { class: 'row' }, count,
          h('button', { class: 'text', onclick: () => pick([...picking.uids, ...shown.filter((r) => r.mine).map((r) => r.uid)]) }, t('pick_shown')),
          h('button', { class: 'text', onclick: () => pick([]) }, t('pick_none'))),
        h('div', { class: 'row' }, h('span', {}, t('to_collection')), to, go, h('button', { class: 'text', onclick: () => { picking.cid = null; ctx.rerender(); } }, t('cancel')))),
      update(rows) { shown = rows; count.textContent = t('picked_n', picking.uids.size); for (const b of go) b.disabled = !picking.uids.size; },
    };
  }
  const start = () => { picking.cid = s.collectionId; picking.uids = new Set(); ctx.rerender(); };
  draw();
  return h('div', { class: 'stack' },
    choosing ? null : requestCards(ctx),
    h('div', { class: 'row' }, h('div', { class: 'grow' }, search), sort),
    filters,
    pickBar ? pickBar.el : others.length && here.some((r) => r.mine) ? h('button', { class: 'text', onclick: start }, t('pick_beers')) : null,
    counter,
    items,
    choosing ? null : h('a', { class: 'btn fab', href: wishlist ? '#/new-wish' : '#/new' }, '+ ', t(wishlist ? 'add_wish' : 'add_beer')));
}

export const list = (ctx) => listScreen(ctx, false);
export const wishlist = (ctx) => listScreen(ctx, true);
list.live = wishlist.live = true;
