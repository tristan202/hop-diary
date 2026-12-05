import { h } from './dom.js';
import { t } from '../core/i18n.js';
import { errorText } from './shell.js';

/** Login form. onToken(token) is called after a successful login. */
export function loginForm(api, onToken, notice) {
  const user = h('input', { name: 'username', autocomplete: 'username', required: true, autocapitalize: 'none' });
  const pass = h('input', { name: 'password', type: 'password', autocomplete: 'current-password', required: true });
  const msg = h('p', { class: 'error', role: 'alert' }, notice ?? '');
  const btn = h('button', { type: 'submit' }, t('log_in'));
  const form = h('form', { class: 'card stack', onsubmit: async (e) => {
    e.preventDefault();
    btn.disabled = true; msg.textContent = '';
    try {
      const r = await api.call('POST', 'login', { body: { username: user.value, password: pass.value, device: `Web ${browserName()}` } });
      onToken(r.token);
    } catch (err) {
      msg.textContent = errorText(err);
      btn.disabled = false;
    }
  } },
  h('h1', {}, t('login_title')),
  h('label', { class: 'field' }, h('span', {}, t('username')), user),
  h('label', { class: 'field' }, h('span', {}, t('password')), pass),
  msg, btn);
  return form;
}

function browserName() {
  const ua = navigator.userAgent;
  return /Edg\//.test(ua) ? 'Edge' : /Firefox\//.test(ua) ? 'Firefox' : /Chrome\//.test(ua) ? 'Chrome' : /Safari\//.test(ua) ? 'Safari' : 'browser';
}
