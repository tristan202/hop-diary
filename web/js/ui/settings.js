import { h } from './dom.js';
import { t, LANGS } from '../core/i18n.js';
import { prefs, loadLanguage, applyTheme } from '../prefs.js';
import { errorText } from './shell.js';

const VERSION = '2.6'; // the app release the web app ships with
const REPO = 'https://github.com/tristan202/hop-diary';

/** Each language in its own words, e.g. "Deutsch". */
const langName = (l) => { try { return new Intl.DisplayNames([l], { type: 'language' }).of(l); } catch { return l; } };

function choice(label, current, options, onChange) {
  return h('label', { class: 'field' }, h('span', {}, label),
    h('select', { onchange: (e) => onChange(e.target.value) },
      ...options.map(([v, text]) => h('option', { value: v, selected: v === current }, text))));
}

export function settingsScreen(ctx) {
  ctx.setTitle(t('settings'));

  const lang = choice(t('language'), prefs.get('lang') ?? 'auto',
    [['auto', t('language_auto')], ...LANGS.map((l) => [l, langName(l)])],
    async (v) => { prefs.set('lang', v === 'auto' ? null : v); await loadLanguage(v); location.reload(); });
  const theme = choice(t('appearance'), prefs.get('theme') ?? 'system',
    [['system', t('theme_system')], ['light', t('theme_light')], ['dark', t('theme_dark')]],
    (v) => { prefs.set('theme', v === 'system' ? null : v); applyTheme(v); });

  // change password
  const pw = { old: h('input', { type: 'password', autocomplete: 'current-password' }),
    new: h('input', { type: 'password', autocomplete: 'new-password', minlength: '8' }),
    again: h('input', { type: 'password', autocomplete: 'new-password', minlength: '8' }) };
  const pwMsg = h('p', { role: 'status' });
  const pwBtn = h('button', { type: 'submit' }, t('change_password'));
  async function changePassword(e) {
    e.preventDefault();
    pwMsg.className = 'error';
    if (pw.new.value !== pw.again.value) { pwMsg.textContent = t('passwords_differ'); return; }
    if (pw.new.value.length < 8) { pwMsg.textContent = t('weak_password'); return; }
    pwBtn.disabled = true;
    try {
      await ctx.api.call('POST', 'password', { body: { old: pw.old.value, new: pw.new.value } });
      for (const el of Object.values(pw)) el.value = '';
      pwMsg.className = '';
      pwMsg.textContent = t('password_changed');
    } catch (err) {
      pwMsg.textContent = err?.error === 'bad_login' ? t('wrong_old_password') : errorText(err);
    } finally { pwBtn.disabled = false; }
  }

  const me = ctx.store.state.me;
  return h('div', { class: 'stack' },
    h('section', { class: 'card stack' }, h('div', { class: 'grid2' }, lang, theme)),
    h('section', { class: 'card stack' }, h('h2', {}, t('occasion_by_place')), h('p', { class: 'muted' }, t('occasion_by_place_text')),
      h('div', {}, h('a', { class: 'btn tonal', href: '#/occasions' }, t('occasion_by_place')))),
    h('form', { class: 'card stack', onsubmit: changePassword },
      h('h2', {}, t('change_password')),
      h('label', { class: 'field' }, h('span', {}, t('old_password')), pw.old),
      h('div', { class: 'grid2' },
        h('label', { class: 'field' }, h('span', {}, t('new_password')), pw.new),
        h('label', { class: 'field' }, h('span', {}, t('repeat_password')), pw.again)),
      pwMsg, h('div', {}, pwBtn)),
    h('section', { class: 'card stack' },
      me ? h('p', {}, `${me.display_name} (${me.username})`) : null,
      h('div', {}, h('button', { class: 'tonal', onclick: () => ctx.logout() }, t('log_out')))),
    h('section', { class: 'card stack' }, h('h2', {}, t('about')),
      h('p', { class: 'muted' }, 'Hop Diary · ', t('version', VERSION), ' · ', h('a', { href: REPO, target: '_blank', rel: 'noopener' }, 'GitHub'))));
}
