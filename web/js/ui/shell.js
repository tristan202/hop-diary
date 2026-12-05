import { h, clear } from './dom.js';
import { t } from '../core/i18n.js';

/** A readable message for an ApiError: its own text if there is one, else the code. */
export function errorText(e) {
  const code = e?.error ?? String(e);
  if (code === 'network_error') return t('network_error');
  if (code === 'bad_login' || code === 'too_many_attempts') return t(code);
  const own = t(code);
  return own !== code ? own : t('server_error', code);
}

let toastTimer;
export function toast(text) {
  document.querySelector('.toast')?.remove();
  const el = h('div', { class: 'toast', role: 'status' }, text);
  document.body.appendChild(el);
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.remove(), 4000);
}

export const navigate = (hash) => { location.hash = hash; };

/**
 * The frame around every screen: top bar with menu and collection picker, and a hash router.
 * A screen is ({...ctx}, ...args) => HTMLElement; one marked live re-renders when the store changes.
 */
export function createShell({ root, store, api, screens, menu, onCollection, logout }) {
  const title = h('h1', { class: 'grow' });
  const picker = h('select', { 'aria-label': t('collection'), style: { width: 'auto', maxWidth: '45vw' }, onchange: () => onCollection(Number(picker.value)) });
  const nav = h('nav', { 'aria-label': t('menu') });
  const drawer = h('div', { class: 'drawer' }, h('div', { class: 'scrim', onclick: () => drawer.classList.remove('open') }), nav);
  const body = h('div', { class: 'content' });
  const bar = h('header', { class: 'topbar' },
    h('button', { class: 'icon', 'aria-label': t('menu'), onclick: () => drawer.classList.add('open') }, '☰'), title, picker);
  clear(root).append(bar, body, drawer);

  let current = null;
  const ctx = { store, api, navigate, toast, logout, setTitle: (s) => { title.textContent = s; }, rerender: () => render() };

  function renderMenu(name) {
    clear(nav);
    nav.append(h('p', { class: 'muted small', style: { padding: '0 1rem' } }, store.state.me?.display_name ?? ''));
    for (const m of menu()) {
      nav.append(h('a', { href: m.href, class: m.href === `#/${name}` ? 'active' : null, onclick: (e) => {
        drawer.classList.remove('open');
        if (m.action) { e.preventDefault(); m.action(); }
      } }, m.label));
    }
  }

  function renderPicker() {
    clear(picker);
    for (const c of store.state.collections) picker.append(h('option', { value: String(c.id), selected: c.id === store.state.collectionId }, c.name));
    picker.hidden = store.state.collections.length < 2;
  }

  function render() {
    const [name = 'list', ...args] = location.hash.replace(/^#\/?/, '').split('/').map(decodeURIComponent);
    const screen = screens[name] ?? screens.list;
    current = screen;
    renderMenu(name);
    renderPicker();
    body.className = screen.wide ? 'content wide' : 'content';
    title.textContent = '';
    clear(body).append(screen(ctx, ...args));
    window.scrollTo(0, 0);
  }

  window.addEventListener('hashchange', render);
  store.subscribe(() => { renderPicker(); if (current?.live) render(); });
  render();
  return { render };
}
