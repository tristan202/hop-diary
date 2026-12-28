import { h } from './dom.js';
import { t } from '../core/i18n.js';
import { errorText } from './shell.js';

/** Beers waiting for my yes or no, and what became of those I sent: one card each, above the list. */
export function requestCards(ctx) {
  return ctx.store.state.requests.map((r) => (r.incoming ? incoming(ctx, r) : outgoing(ctx, r)));
}

async function run(ctx, buttons, call) {
  buttons.forEach((b) => { b.disabled = true; });
  try { const done = await call(); if (done) ctx.toast(done); } catch (e) { ctx.toast(errorText(e.status === 404 ? { error: 'already_answered' } : e)); }
  // both can fail without a connection; the next visit catches up
  try { await ctx.store.init(); await ctx.store.refresh(); } catch { buttons.forEach((b) => { b.disabled = false; }); }
}

function incoming(ctx, r) {
  const beers = h('ul', { hidden: true });
  const show = h('button', { class: 'text', 'aria-expanded': 'false', onclick: async () => {
    if (!beers.childNodes.length) {
      try {
        const res = await ctx.api.call('GET', 'request', { query: { id: r.id } });
        beers.replaceChildren(...res.beers.map((b) => h('li', {}, [b.name || t('untitled'), b.brewery, b.style, b.rating ? `★ ${b.rating}` : '', b.date].filter(Boolean).join(' · '))));
      } catch (e) { ctx.toast(errorText(e)); return; }
    }
    beers.hidden = !beers.hidden;
    show.setAttribute('aria-expanded', String(!beers.hidden));
  } }, t('request_show'));
  const answer = (approve) => run(ctx, buttons, async () => {
    const res = await ctx.api.call('POST', 'request_answer', { body: { id: r.id, approve } });
    return approve ? [t('request_added', r.collection, res.done), res.kept ? t('request_kept', res.kept) : ''].filter(Boolean).join(' · ') : '';
  });
  const buttons = [h('button', { onclick: () => answer(true) }, t('approve')), h('button', { class: 'tonal', onclick: () => answer(false) }, t('reject'))];
  return h('div', { class: 'card stack request' }, h('b', {}, t(r.move ? 'request_move' : 'request_copy', r.user, r.collection, r.n)), h('div', { class: 'row' }, buttons, show), beers);
}

function outgoing(ctx, r) {
  const text = r.status === 'approved' ? [t('request_approved', r.owner, r.collection, r.done), r.kept ? t('transfer_kept', r.kept) : ''].filter(Boolean).join(' · ')
    : t(r.status === 'rejected' ? 'request_rejected' : 'request_waiting', r.owner, r.collection, r.n);
  const button = h('button', { class: 'text', onclick: () => run(ctx, [button], async () => { await ctx.api.call('POST', 'request_remove', { body: { id: r.id } }); return ''; }) },
    t(r.status === 'pending' ? 'request_undo' : 'close'));
  return h('div', { class: 'card row request' }, h('span', { class: 'grow' }, text), button);
}
