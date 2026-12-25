import { h } from './dom.js';
import { t, language } from '../core/i18n.js';

export const fmt1 = (n) => new Intl.NumberFormat(language(), { maximumFractionDigits: 1 }).format(n);
export const fmtNum = (n) => (n === null || n === undefined ? '' : new Intl.NumberFormat(language(), { maximumFractionDigits: 2, useGrouping: false }).format(n));
export const fmtDate = (iso) => (iso ? new Intl.DateTimeFormat(language(), { dateStyle: 'medium', timeZone: 'UTC' }).format(new Date(`${iso}T00:00:00Z`)) : '');
export const memberName = (o) => o.display_name ?? t('member_n', o.user_id);

/** ★★★½ for 3.5; empty for 0 (not rated). */
export const stars = (r) => (r > 0 ? '★'.repeat(Math.floor(r)) + (r % 1 ? '½' : '') : '');

export function ratingLine(row) {
  const parts = [];
  if (row.score !== null) parts.push(`${stars(row.score)} ${t('votes_n', row.n)}`);
  if (row.mine?.rating > 0) parts.push(t('rating_mine', fmt1(row.mine.rating)));
  return parts.join(' · ');
}

/** An <img> whose source is fetched with the token; the server never serves photos without it. */
export function photo(api, collection, name, attrs = {}) {
  const img = h('img', { alt: '', loading: 'lazy', ...attrs });
  if (name) api.imageUrl(collection, name).then((u) => { img.src = u; }, () => img.classList.add('missing'));
  return img;
}

/** [img] (from photo(), or any <img>) as a button that shows the whole photo in full screen; a click or Esc closes it. */
export function zoomable(img, label) {
  const open = () => {
    if (!img.src) return; // not fetched (yet)
    const dlg = h('dialog', { class: 'viewer', 'aria-label': label, onclick: () => dlg.close(), onclose: () => dlg.remove() },
      h('img', { src: img.src, alt: label }), h('button', { type: 'button', class: 'tonal', 'aria-label': t('close') }, '✕'));
    document.body.append(dlg);
    dlg.showModal();
  };
  return h('button', { type: 'button', class: 'zoom', 'aria-label': label, onclick: open }, img);
}

export function confirmDialog(title, text, okLabel, danger = false) {
  return new Promise((resolve) => {
    const dlg = h('dialog', {});
    const done = (v) => { dlg.close(); dlg.remove(); resolve(v); };
    dlg.append(h('form', { method: 'dialog', class: 'stack' },
      h('h2', {}, title), text ? h('p', {}, text) : null,
      h('div', { class: 'row', style: { justifyContent: 'flex-end' } },
        h('button', { type: 'button', class: 'text', onclick: () => done(false) }, t('cancel')),
        h('button', { type: 'button', class: danger ? 'danger' : '', onclick: () => done(true) }, okLabel))));
    dlg.addEventListener('cancel', () => done(false));
    document.body.append(dlg);
    dlg.showModal();
  });
}
