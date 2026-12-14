import { t } from './core/i18n.js';
import { prefs, loadLanguage, applyTheme } from './prefs.js';
import { createApi } from './core/api.js';
import { createStore } from './core/store.js';
import { h, clear } from './ui/dom.js';
import { createShell, toast, errorText } from './ui/shell.js';
import { loginForm } from './ui/login.js';
import { screens } from './ui/screens.js';

const root = document.getElementById('app');
const api = createApi({ getToken: () => prefs.get('token'), onUnauthorized: () => expired() });
const store = createStore(api);
let started = false;

// installable as an app, and opens without a connection (sw.js)
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});

function showLogin(notice) {
  clear(root).append(h('div', { class: 'content', style: { maxWidth: '420px', marginTop: '10vh' } },
    loginForm(api, (tok) => { prefs.set('token', tok); start(); }, notice)));
}

// The token stopped working (logged out elsewhere, or disabled): ask again on top of the screen, so an open form is kept.
let asking = false;
function expired() {
  prefs.set('token', null);
  if (!started) return;
  if (asking) return;
  asking = true;
  const dlg = h('dialog', {});
  dlg.append(loginForm(api, (tok) => { prefs.set('token', tok); asking = false; dlg.close(); dlg.remove(); store.init().then(() => store.load(store.state.collectionId)).catch(() => {}); }, t('session_expired')));
  dlg.addEventListener('cancel', (e) => e.preventDefault());
  document.body.append(dlg);
  dlg.showModal();
}

async function logout() {
  try { await api.call('POST', 'logout'); } catch { /* the token is dropped either way */ }
  prefs.set('token', null);
  location.hash = '';
  location.reload();
}

async function openCollection(id, fromPicker = true) {
  prefs.set('collection', String(id));
  if (fromPicker && /^#\/(beer|new)/.test(location.hash)) location.hash = '#/list'; // a beer belongs to the collection it was opened in
  try { await store.load(id); } catch (e) { toast(errorText(e)); }
}

async function start() {
  root.textContent = t('loading');
  try { await store.init(); } catch (e) { showLogin(e.status === 401 ? t('session_expired') : errorText(e)); return; }
  started = true;
  const cols = store.state.collections;
  if (!cols.length) {
    const box = h('div', { class: 'content stack' }, h('p', {}, t('no_collections')));
    if (store.state.me?.is_admin) {
      // a new administrator must reach Administration to make the first collection; once they are in one, start over
      const init = () => store.init().then(() => { if (store.state.collections.length) location.reload(); });
      box.append(screens.admin({ store: { ...store, init }, api, toast, logout, setTitle: () => {} }));
    }
    clear(root).append(box, h('div', { class: 'content' }, h('button', { class: 'tonal', onclick: logout }, t('log_out'))));
    return;
  }
  const saved = Number(prefs.get('collection'));
  const first = cols.some((c) => c.id === saved) ? saved : cols[0].id;
  const menu = () => [
    { href: '#/list', label: t('beers') }, { href: '#/wishlist', label: t('wishlist') }, { href: '#/stats', label: t('stats') },
    { href: '#/achievements', label: t('achievements') }, { href: '#/calendar', label: t('calendar') }, { href: '#/map', label: t('map') },
    { href: '#/transfer', label: t('import_export') }, { href: '#/settings', label: t('settings') },
    ...(store.state.me?.is_admin ? [{ href: '#/admin', label: t('admin') }] : []),
    { href: '#', label: t('log_out'), action: logout },
  ];
  createShell({ root, store, api, screens, menu, onCollection: openCollection, logout });
  await openCollection(first, false);
}

await loadLanguage(prefs.get('lang'));
applyTheme(prefs.get('theme'));
prefs.get('token') ? start() : showLogin();
