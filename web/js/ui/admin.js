import { h } from './dom.js';
import { t } from '../core/i18n.js';
import { errorText } from './shell.js';

function field(label, input) { return h('label', { class: 'field' }, h('span', {}, t(label)), input); }

/** Ask for a new password in a small dialog; resolves to the password, or null on cancel. */
function askPassword(title) {
  return new Promise((resolve) => {
    const input = h('input', { type: 'password', autocomplete: 'new-password', minlength: '8', required: true });
    const dlg = h('dialog', {}, h('form', { method: 'dialog', class: 'stack' },
      h('h2', {}, title), field('new_password', input),
      h('div', { class: 'row' }, h('button', { value: 'ok' }, t('save')), h('button', { value: 'cancel', class: 'text', formnovalidate: true }, t('cancel')))));
    dlg.addEventListener('close', () => { resolve(dlg.returnValue === 'ok' ? input.value : null); dlg.remove(); });
    document.body.append(dlg);
    dlg.showModal();
  });
}

/** #/admin: members and collections. The server checks the rights; the menu only shows this to administrators. */
export function adminScreen(ctx) {
  ctx.setTitle(t('admin'));
  const msg = h('p', { class: 'error', role: 'alert' });
  const usersBox = h('div', { class: 'stack' });
  const collsBox = h('div', { class: 'stack' });
  let users = [], colls = [];

  async function run(fn) {
    msg.textContent = '';
    try { await fn(); await reload(); } catch (e) { msg.textContent = errorText(e); }
  }
  // the picker and member names come from "me"; collection changes can touch my own memberships
  const refreshMe = () => ctx.store.init().catch(() => {});

  async function reload() {
    [users, colls] = await Promise.all([
      ctx.api.call('GET', 'admin/users').then((r) => r.users),
      ctx.api.call('GET', 'admin/collections').then((r) => r.collections)]);
    drawUsers(); drawColls();
  }

  const me = () => ctx.store.state.me?.id;
  const updateUser = (id, change) => run(() => ctx.api.call('POST', 'admin/user', { body: { id, ...change } }));

  function drawUsers() {
    usersBox.replaceChildren(...users.map((u) => {
      const name = h('input', { value: u.display_name, 'aria-label': t('display_name') });
      return h('div', { class: 'card stack' },
        h('div', { class: 'row' }, h('b', {}, u.username), u.disabled ? h('span', { class: 'muted' }, `· ${t('disabled')}`) : null),
        h('div', { class: 'row' }, name,
          h('button', { class: 'tonal', onclick: () => updateUser(u.id, { display_name: name.value }).then(refreshMe) }, t('rename'))),
        h('div', { class: 'row' },
          h('label', { class: 'row' }, h('input', { type: 'checkbox', checked: u.is_admin, disabled: u.id === me(),
            onchange: (e) => updateUser(u.id, { is_admin: e.target.checked }) }), t('is_admin')),
          h('label', { class: 'row' }, h('input', { type: 'checkbox', checked: u.can_proxy,
            onchange: (e) => updateUser(u.id, { can_proxy: e.target.checked }).then(refreshMe) }), t('can_proxy')),
          h('label', { class: 'row' }, h('input', { type: 'checkbox', checked: u.disabled, disabled: u.id === me(),
            onchange: (e) => updateUser(u.id, { disabled: e.target.checked }) }), t('disabled')),
          h('button', { class: 'text', onclick: async () => {
            const p = await askPassword(`${t('reset_password')}: ${u.username}`);
            if (p !== null) await updateUser(u.id, { password: p });
          } }, t('reset_password'))));
    }));
  }

  function drawColls() {
    collsBox.replaceChildren(...colls.map((c) => {
      const name = h('input', { value: c.name, 'aria-label': t('field_name') });
      const boxes = users.map((u) => h('input', { type: 'checkbox', value: String(u.id), checked: c.member_ids.includes(u.id) }));
      const owner = h('select', { style: { width: 'auto' } }, h('option', { value: '0' }, t('no_owner')),
        users.map((u) => h('option', { value: String(u.id), selected: u.id === c.owner_id }, u.display_name)));
      const save = () => run(() => ctx.api.call('POST', 'admin/collection',
        { body: { id: c.id, name: name.value, owner_id: Number(owner.value), member_ids: boxes.filter((b) => b.checked).map((b) => Number(b.value)) } })).then(refreshMe);
      return h('div', { class: 'card stack' },
        h('div', { class: 'row' }, name),
        h('div', { class: 'row' }, ...users.map((u, i) => h('label', { class: 'row' }, boxes[i], u.display_name))),
        h('label', { class: 'row' }, h('span', {}, t('owner')), owner),
        h('div', {}, h('button', { class: 'tonal', onclick: save }, t('save'))));
    }));
  }

  // new member
  const nu = { username: h('input', { autocomplete: 'off', pattern: '[a-z0-9._\\-]{3,64}', required: true }),
    display_name: h('input', { required: true }),
    password: h('input', { type: 'password', autocomplete: 'new-password', minlength: '8', required: true }) };
  const newUser = h('form', { class: 'card stack', onsubmit: (e) => {
    e.preventDefault();
    run(async () => {
      await ctx.api.call('POST', 'admin/users', { body: { username: nu.username.value, display_name: nu.display_name.value, password: nu.password.value } });
      for (const el of Object.values(nu)) el.value = '';
    });
  } },
  h('h2', {}, t('new_member')),
  h('div', { class: 'grid2' }, field('username', nu.username), field('display_name', nu.display_name), field('first_password', nu.password)),
  h('p', { class: 'muted small' }, t('username_rules')),
  h('div', {}, h('button', {}, t('create'))));

  // new collection
  const nc = h('input', { required: true, maxlength: '100' });
  const newColl = h('form', { class: 'card stack', onsubmit: (e) => {
    e.preventDefault();
    run(async () => { await ctx.api.call('POST', 'admin/collections', { body: { name: nc.value } }); nc.value = ''; });
  } }, h('h2', {}, t('new_collection')), field('field_name', nc), h('div', {}, h('button', {}, t('create'))));

  reload().catch((e) => { msg.textContent = errorText(e); });
  return h('div', { class: 'stack' }, msg,
    h('h2', {}, t('members')), usersBox, newUser,
    h('h2', {}, t('collections')), h('p', { class: 'muted small' }, t('owner_help')), collsBox, newColl);
}
