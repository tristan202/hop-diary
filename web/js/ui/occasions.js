import { h } from './dom.js';
import { t } from '../core/i18n.js';
import { toRows } from '../core/rows.js';
import { OCCASIONS, hasOccasion, placeGroups, occasionPayloads } from '../core/occasion.js';
import { confirmDialog } from './common.js';
import { errorText } from './shell.js';

/** #/occasions: mark all my beers from a place as private or lodge in one go. */
export function occasionsScreen(ctx) {
  ctx.setTitle(t('occasion_by_place'));
  const s = ctx.store.state;
  // opened by address before the collection has loaded: wait, then draw again
  if (s.loading || s.collectionId === null) {
    const off = ctx.store.subscribe((st) => { if (!st.loading && st.collectionId !== null) { off(); ctx.rerender(); } });
    return h('p', { class: 'muted' }, t('loading'));
  }
  const msg = h('p', { class: 'error', role: 'alert' });
  const list = h('div', { class: 'stack' });
  const name = (g) => g.place || t('no_place');

  async function mark(g, value) {
    const others = g.tastings.filter((x) => x.occasion && !hasOccasion(x.occasion, value)).length;
    if (others && !(await confirmDialog(`${name(g)}: ${t(`occasion_${value}`)}`, t('occasion_change', others), t('save')))) return;
    msg.textContent = '';
    for (const b of list.querySelectorAll('button')) b.disabled = true;
    try {
      for (const p of occasionPayloads(s.collectionId, g, value)) {
        const res = await ctx.store.push(p);
        if (res.rejected?.length) { msg.textContent = [...new Set(res.rejected.map((r) => t(`rejected_${r.reason}`)))].join(' '); break; }
      }
      if (!msg.textContent) ctx.toast(t('saved'));
    } catch (e) { msg.textContent = errorText(e); }
    draw();
  }

  function draw() {
    const groups = placeGroups(toRows(s));
    list.replaceChildren(...(groups.length ? groups.map((g) => h('div', { class: 'card row' },
      h('div', { class: 'grow' }, h('b', {}, `${name(g)} (${g.tastings.length})`),
        h('div', { class: 'muted small' }, OCCASIONS.map((o) => `${t(`occasion_${o}`)}: ${g[o]}`).join(' · '))),
      h('div', { class: 'row', role: 'group', 'aria-label': name(g) }, OCCASIONS.map((o) =>
        h('button', { class: 'chip', 'aria-pressed': String(g[o] === g.tastings.length), onclick: () => mark(g, o) }, t(`occasion_${o}`))))))
      : [h('p', { class: 'muted' }, t('list_empty'))]));
  }
  draw();
  return h('div', { class: 'stack' }, h('p', {}, t('occasion_by_place_text')), msg, list);
}
