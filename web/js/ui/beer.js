import { h } from './dom.js';
import { t } from '../core/i18n.js';
import { toRows, roundHalf } from '../core/rows.js';
import { diffBeer, diffTasting, buildPush, buildVote, findDuplicate, suggestions, fillFromLabel, parseNum, BEER_TEXT, BEER_NUM } from '../core/edit.js';
import { prepareImage } from '../core/images.js';
import { lookupOff } from '../core/off.js';
import { OCCASIONS, hasOccasion, toggleOccasion } from '../core/occasion.js';
import { FLAVORS, parseTags, toggleTag } from '../core/flavors.js';
import { photo, zoomable, stars, fmtNum, fmtDate, memberName, confirmDialog } from './common.js';
import { errorText } from './shell.js';

const LABEL = { name: 'field_name', brewery: 'field_brewery', style: 'field_style', country: 'field_country', abv: 'field_abv', ibu: 'field_ibu',
  blg: 'field_blg', ebc: 'field_ebc', bottle_size: 'field_size', barcode: 'field_barcode' };
const today = () => new Date().toISOString().slice(0, 10);

/** Toggle buttons for the flavor words; [get]/[set] hold the comma-separated keys (unknown ones kept). */
function flavorChips(get, set) {
  const box = h('div', { class: 'row wrap', role: 'group', 'aria-label': t('flavors') });
  const draw = () => box.replaceChildren(...FLAVORS.map((k) => h('button', { type: 'button', class: 'chip', 'aria-pressed': String(parseTags(get()).includes(k)),
    onclick: () => { set(toggleTag(get(), k)); draw(); } }, t(`flavor_${k}`))));
  draw();
  return box;
}

/** One of [options] ([value, text key]); pressing the chosen one again clears it to [none] (not answered). */
function choiceInput(label, options, isOn, toggle) {
  const box = h('div', { class: 'row wrap', role: 'group', 'aria-label': label });
  const draw = () => box.replaceChildren(h('span', {}, label), ...options.map(([v, key]) =>
    h('button', { type: 'button', class: 'chip', 'aria-pressed': String(isOn(v)), onclick: () => { toggle(v); draw(); } }, t(key))));
  draw();
  return box;
}

/** "Loge · Citrus, Kaffe · Ville købe igen: Ja" for someone else's tasting; '' when none is set. */
function flavorLine(x) {
  const words = parseTags(x.tags).filter((k) => FLAVORS.includes(k)).map((k) => t(`flavor_${k}`)).join(', ');
  const buy = x.buy_again === true || x.buy_again === false ? `${t('buy_again')}: ${t(x.buy_again ? 'answer_yes' : 'answer_no')}` : '';
  return [OCCASIONS.filter((o) => hasOccasion(x.occasion, o)).map((o) => t(`occasion_${o}`)).join(' + '), words, buy].filter(Boolean).join(' · ');
}

function field(key, input) { return h('label', { class: 'field' }, h('span', {}, t(LABEL[key] ?? key)), input); }

function ratingInput(value, onChange) {
  let v = value;
  const out = h('output', { class: 'muted small' });
  const range = h('input', { type: 'range', min: '0', max: '5', step: '0.5', value: String(v), 'aria-label': t('rating'),
    oninput: () => { v = Number(range.value); paint(); onChange(v); } });
  const shown = h('span', { class: 'rating-input', 'aria-hidden': 'true' });
  const paint = () => {
    shown.replaceChildren(...[1, 2, 3, 4, 5].map((i) => h('span', { class: v >= i ? 'on' : v >= i - 0.5 ? 'half' : '' }, '★')));
    out.textContent = v > 0 ? `${fmtNum(v)} / 5` : '–';
  };
  paint();
  return h('div', {}, shown, ' ', out, range);
}

/**
 * Every member's vote on [row]. With the right (can_proxy or administrator) the others' votes can be set here; each change
 * is sent at once. My own vote is set under "Your tasting", so it is only shown here.
 */
function votesSection(ctx, row, cid) {
  const s = ctx.store.state;
  const canProxy = s.me?.is_admin || s.me?.can_proxy;
  const byUser = new Map(row.tastings.map((x) => [x.user_id, x]));
  const msg = h('p', { class: 'error', role: 'alert' });
  const list = h('div', { class: 'stack' });
  const total = h('span', { class: 'stars' });
  async function send(userId, v) {
    msg.textContent = '';
    try {
      const res = await ctx.store.push(buildVote(cid, row.uid, userId, v, byUser.get(userId) ?? null, today()));
      if (res.rejected?.length) { msg.textContent = res.rejected.map((r) => t(`rejected_${r.reason}`)).join(' '); return; }
      if (v > 0) byUser.set(userId, { ...(byUser.get(userId) ?? {}), rating: v }); else byUser.delete(userId);
      draw();
    } catch (e) { msg.textContent = errorText(e); }
  }
  function draw() {
    const given = [...byUser.values()].map((x) => x.rating).filter((x) => x > 0);
    total.textContent = given.length ? ` ${stars(roundHalf(given.reduce((a, b) => a + b, 0) / given.length))}` : '';
    list.replaceChildren(...[...s.members].map(([id, name]) => {
      const v = byUser.get(id)?.rating ?? 0;
      const label = h('b', {}, name ?? t('member_n', id));
      if (id === s.me?.id) return h('div', {}, label, ' ', h('span', { class: 'stars' }, stars(v)), ' ', h('span', { class: 'muted small' }, t('own_vote_above')));
      if (!canProxy) return h('div', {}, label, ' ', v > 0 ? h('span', { class: 'stars' }, stars(v)) : h('span', { class: 'muted small' }, t('no_vote')));
      const input = ratingInput(v, () => {});
      input.querySelector('input').addEventListener('change', (e) => send(id, Number(e.target.value)));
      return h('div', { class: 'stack' }, h('div', { class: 'row' }, label, h('span', { class: 'grow' }),
        v > 0 ? h('button', { type: 'button', class: 'text', onclick: () => send(id, 0) }, t('remove_vote')) : null), input);
    }));
  }
  draw();
  return h('section', { class: 'card stack' },
    h('h2', {}, t('votes'), total), list, msg);
}

/** #/beer/<uid>, #/new and #/new-wish */
export function beerScreen(ctx, mode, uidArg) {
  const s = ctx.store.state;
  const cid = s.collectionId;
  const rows = toRows(s);
  const row = mode === 'edit' ? rows.find((r) => r.uid === uidArg) : null;
  // drawn before the collection has loaded (opened by address): wait, then draw again
  if (s.loading || s.collectionId === null) {
    const off = ctx.store.subscribe((st) => { if (!st.loading && st.collectionId !== null) { off(); ctx.rerender(); } });
    return h('p', { class: 'muted' }, t('loading'));
  }
  if (mode === 'edit' && !row) return h('p', { class: 'muted' }, t('list_no_match'));
  const isNew = !row;
  const uid = row?.uid ?? crypto.randomUUID(); // made once, so saving again after an error cannot create a second beer
  const mine = row?.mine ?? null;
  const wishNew = mode === 'wish';
  const back = () => ctx.navigate(mine?.wish || wishNew ? '#/wishlist' : '#/list');
  ctx.setTitle(t(isNew ? (wishNew ? 'new_wish' : 'new_beer') : mine?.wish ? 'edit_wish' : 'edit_beer'));

  // shared fields
  const inputs = {};
  for (const k of [...BEER_TEXT, ...BEER_NUM]) {
    const v = row ? (BEER_NUM.includes(k) ? fmtNum(row[k]) : row[k] ?? '') : '';
    inputs[k] = h('input', { name: k, value: v, inputmode: BEER_NUM.includes(k) ? 'decimal' : k === 'barcode' ? 'numeric' : null, required: k === 'name' });
  }
  const dupNote = h('p', { class: 'small', role: 'status' });
  const checkDup = () => {
    if (!isNew) return;
    const d = findDuplicate(rows, inputs.name.value, inputs.brewery.value);
    dupNote.replaceChildren(...(d ? [h('b', {}, t('duplicate_title')), ' ', h('a', { href: `#/beer/${d.uid}` }, `${d.name} · ${d.brewery}`)] : []));
  };
  inputs.name.addEventListener('blur', checkDup);
  inputs.brewery.addEventListener('blur', checkDup);

  // photos: kept server names, removed ones, and new ones prepared in the browser
  let kept = [...(row?.images ?? [])];
  const removed = [], added = [];
  const photos = h('div', { class: 'photos' });
  const drawPhotos = () => {
    photos.replaceChildren(
      ...kept.map((n, i) => h('figure', {}, zoomable(photo(ctx.api, cid, n), t('share_photo', i + 1)), h('button', { type: 'button', class: 'tonal', 'aria-label': t('remove_photo'),
        onclick: () => { kept = kept.filter((x) => x !== n); removed.push(n); drawPhotos(); } }, '✕'))),
      ...added.map((p, i) => h('figure', {}, zoomable(h('img', { src: p.url, alt: '' }), t('share_photo', kept.length + i + 1)), h('button', { type: 'button', class: 'tonal', 'aria-label': t('remove_photo'),
        onclick: () => { added.splice(added.indexOf(p), 1); drawPhotos(); } }, '✕'))));
  };
  drawPhotos();
  const fileInput = h('input', { type: 'file', accept: 'image/*', multiple: true, hidden: true, onchange: async () => {
    for (const f of fileInput.files) {
      try { const p = await prepareImage(f); if (!kept.includes(p.name) && !added.some((a) => a.name === p.name)) added.push(p); }
      catch { ctx.toast(t('image_skipped', f.name)); }
    }
    fileInput.value = '';
    drawPhotos();
  } });

  // my tasting
  let rating = mine?.rating ?? 0;
  let tags = mine?.tags ?? '';
  let buyAgain = mine?.buy_again ?? null;
  let occasion = mine?.occasion ?? '';
  const tin = {
    date: h('input', { type: 'date', value: mine?.date ?? (isNew && !wishNew ? today() : '') }),
    place: h('input', { value: mine?.place ?? '' }),
    count: h('input', { type: 'number', min: '1', step: '1', value: String(mine?.count ?? 1) }),
    price: h('input', { inputmode: 'decimal', value: fmtNum(mine?.price) }),
    currency: h('input', { value: mine?.currency ?? '', maxlength: '10' }),
    notes: h('textarea', {}, mine?.notes ?? ''),
    wish: h('input', { type: 'checkbox', checked: mine ? mine.wish : wishNew }),
  };
  // earlier entries, offered by the browser while typing
  const known = h('div', { hidden: true }, Object.entries(suggestions(rows)).map(([k, values]) => {
    const el = inputs[k] ?? tin[k];
    el.setAttribute('list', `known-${k}`);
    el.autocomplete = 'off'; // not the browser's own history as well
    return h('datalist', { id: `known-${k}` }, values.map((v) => h('option', { value: v })));
  }));
  const tastingForm = () => ({ rating, date: tin.date.value, place: tin.place.value, count: tin.count.value, price: tin.price.value,
    currency: tin.currency.value, notes: tin.notes.value, wish: tin.wish.checked, tags, buy_again: buyAgain, occasion });

  const msg = h('p', { class: 'error', role: 'alert' });
  // a wish is not tasted yet: occasion, flavors and "would buy again" are hidden (as on the phone); the values are kept
  const flavorBox = h('div', { class: 'stack' },
    choiceInput(t('occasion'), OCCASIONS.map((o) => [o, `occasion_${o}`]), (o) => hasOccasion(occasion, o), (o) => { occasion = toggleOccasion(occasion, o); }),
    h('h3', { class: 'small' }, t('flavors')),
    flavorChips(() => tags, (v) => { tags = v; }),
    choiceInput(t('buy_again'), [[true, 'answer_yes'], [false, 'answer_no']], (v) => buyAgain === v, (v) => { buyAgain = buyAgain === v ? null : v; }));
  const showFlavors = () => { flavorBox.hidden = tin.wish.checked; };
  tin.wish.addEventListener('change', showFlavors);
  showFlavors();
  const saveBtn = h('button', { type: 'submit' }, t('save'));

  async function save(extra = {}) {
    msg.textContent = '';
    const beerForm = Object.fromEntries(Object.entries(inputs).map(([k, el]) => [k, el.value]));
    const tf = { ...tastingForm(), ...extra };
    const bad = [...BEER_NUM.filter((k) => Number.isNaN(parseNum(beerForm[k]))), ...(Number.isNaN(parseNum(tf.price)) ? ['field_price'] : [])];
    if (bad.length) { msg.textContent = bad.map((k) => t(LABEL[k] ?? k)).join(', '); return; }
    if (!(Number(tf.count) >= 1) || !Number.isInteger(Number(tf.count))) { msg.textContent = t('field_count'); return; }
    const beerSet = diffBeer(row, beerForm);
    // a tasting is only created when something is filled in (or the beer is new, or it is a wish)
    let tastingSet = diffTasting(mine, tf);
    if (!mine && !isNew && !tf.wish && !(tf.rating > 0 || tf.notes.trim() || tf.date || tf.place.trim() || tf.tags || tf.buy_again !== null || tf.occasion)) tastingSet = {};
    saveBtn.disabled = true; saveBtn.textContent = t('saving');
    try {
      for (const p of added) await ctx.api.call('PUT', 'image', { query: { collection: cid, name: p.name }, raw: p.bytes });
      const res = await ctx.store.push(buildPush(cid, uid, beerSet, added.map((p) => p.name), removed, tastingSet));
      if (res.rejected?.length) { msg.textContent = res.rejected.map((r) => t(`rejected_${r.reason}`)).join(' '); return; }
      ctx.toast(t('saved'));
      tf.wish ? ctx.navigate('#/wishlist') : ctx.navigate('#/list');
    } catch (e) {
      msg.textContent = errorText(e);
    } finally {
      saveBtn.disabled = false; saveBtn.textContent = t('save');
    }
  }

  async function removeMine() {
    if (!(await confirmDialog(t('remove_my_tasting'), '', t('remove_my_tasting'), true))) return;
    try { await ctx.store.push({ collection: cid, beers: [], tastings: [{ beer_uid: row.uid, delete: true }] }); back(); }
    catch (e) { msg.textContent = errorText(e); }
  }

  async function deleteBeer() {
    if (!(await confirmDialog(t('delete_title', row.name), t('delete_text'), t('delete'), true))) return;
    try {
      const res = await ctx.store.push({ collection: cid, beers: [{ uid: row.uid, delete: true }], tastings: [] });
      if (res.rejected?.length) { msg.textContent = res.rejected.map((r) => t(`rejected_${r.reason}`)).join(' '); return; }
      ctx.toast(t('beer_deleted', row.name));
      back();
    } catch (e) { msg.textContent = errorText(e); }
  }

  // "Search the web": the server asks its AI service and only empty fields are filled
  const searchBtn = s.ai ? h('button', { type: 'button', class: 'tonal', onclick: searchWeb }, '🔎 ', t('search_web')) : null;
  async function searchWeb() {
    msg.textContent = '';
    searchBtn.disabled = true;
    try {
      const { label } = await ctx.api.call('POST', 'search_web', { body: { barcode: inputs.barcode.value, name: inputs.name.value, brewery: inputs.brewery.value } });
      const filled = fillInputs(label);
      ctx.toast(filled.length ? t('search_web_filled', filled.map((k) => t(LABEL[k] ?? k)).join(', ')) : t('search_web_nothing'));
    } catch (e) {
      msg.textContent = aiError(e) ?? (e.error === 'nothing_to_search' ? t('search_web_nothing') : t('search_web_failed'));
    } finally { searchBtn.disabled = false; }
  }

  const fillInputs = (label) => {
    const fill = fillFromLabel(label, Object.fromEntries(Object.entries(inputs).map(([k, el]) => [k, el.value])));
    for (const [k, v] of Object.entries(fill)) inputs[k].value = v;
    return Object.keys(fill);
  };
  const aiError = (e) => e.error === 'ai_bad_key' ? t('label_bad_key', s.ai) : e.error === 'ai_quota' ? t('label_quota', s.ai)
    : e.error === 'ai_limit' ? t('ai_daily_limit') : null;

  // scan a barcode from a photo (browsers with BarcodeDetector: Chrome on Android), then look it up in Open Food Facts
  const scanInput = h('input', { type: 'file', accept: 'image/*', capture: 'environment', hidden: true, onchange: async () => {
    const f = scanInput.files[0];
    scanInput.value = '';
    if (!f) return;
    msg.textContent = '';
    let code;
    try {
      const found = await new BarcodeDetector({ formats: ['ean_13', 'ean_8', 'upc_a', 'upc_e'] }).detect(await createImageBitmap(f));
      code = found[0]?.rawValue;
    } catch { /* unreadable photo: as not found */ }
    if (!code) { msg.textContent = t('scan_nothing'); return; }
    inputs.barcode.value = code;
    const other = rows.find((r) => r.barcode === code && r.uid !== row?.uid);
    if (other) {
      dupNote.replaceChildren(h('b', {}, t('duplicate_title')), ' ', h('a', { href: `#/beer/${other.uid}` }, `${other.name} · ${other.brewery}`));
      return;
    }
    try {
      const p = await lookupOff(code);
      if (!p) { msg.textContent = t('barcode_not_found', code); return; }
      fillInputs(p);
      checkDup();
    } catch (e) { msg.textContent = t('lookup_failed', e.message ?? String(e)); }
  } });
  const scanBtn = 'BarcodeDetector' in window
    ? h('button', { type: 'button', class: 'tonal', onclick: () => scanInput.click() }, '▥ ', t('scan_barcode')) : null;

  // read the label from a photo with the server's AI service; the photo is kept as the beer's picture
  const labelInput = h('input', { type: 'file', accept: 'image/*', capture: 'environment', hidden: true, onchange: async () => {
    const f = labelInput.files[0];
    labelInput.value = '';
    if (!f) return;
    msg.textContent = '';
    labelBtn.disabled = true;
    try {
      const p = await prepareImage(f);
      if (kept.length + added.length < 4 && !added.some((a) => a.name === p.name)) { added.push(p); drawPhotos(); }
      let bin = '';
      for (let i = 0; i < p.bytes.length; i += 0x8000) bin += String.fromCharCode(...p.bytes.subarray(i, i + 0x8000));
      const { label } = await ctx.api.call('POST', 'read_label', { body: { image: btoa(bin) } });
      const filled = fillInputs(label);
      ctx.toast(filled.length ? t('search_web_filled', filled.map((k) => t(LABEL[k] ?? k)).join(', ')) : t('label_nothing'));
      checkDup();
    } catch (e) {
      msg.textContent = aiError(e) ?? t('label_failed', e.error ?? e.message ?? String(e));
    } finally { labelBtn.disabled = false; }
  } });
  const labelBtn = s.ai ? h('button', { type: 'button', class: 'tonal', onclick: () => labelInput.click() }, '🏷 ', t('read_label')) : null;

  // the server refuses while any other member has a tasting (wishes count too), unless you are an administrator
  const canDelete = row && (!row.others.length || s.me?.is_admin);

  return h('form', { class: 'stack', onsubmit: (e) => { e.preventDefault(); save(); } },
    h('section', { class: 'card stack' },
      known,
      h('div', { class: 'grid2' }, field('name', inputs.name), field('brewery', inputs.brewery)),
      dupNote,
      h('div', { class: 'grid2' }, ...['style', 'country', 'abv', 'ibu', 'blg', 'ebc', 'bottle_size', 'barcode'].map((k) => field(k, inputs[k]))),
      photos,
      h('div', { class: 'row' }, h('button', { type: 'button', class: 'tonal', onclick: () => fileInput.click() }, '📷 ', t('add_photo')), fileInput, scanBtn, scanInput, labelBtn, labelInput, searchBtn)),
    h('section', { class: 'card stack' },
      h('h2', {}, t('your_tasting')),
      ratingInput(rating, (v) => { rating = v; }),
      h('div', { class: 'grid2' },
        h('label', { class: 'field' }, h('span', {}, t('field_date')), tin.date),
        h('label', { class: 'field' }, h('span', {}, t('field_place')), tin.place),
        h('label', { class: 'field' }, h('span', {}, t('field_count')), tin.count),
        h('label', { class: 'field' }, h('span', {}, t('field_price')), tin.price),
        h('label', { class: 'field' }, h('span', {}, t('field_currency')), tin.currency)),
      flavorBox,
      h('label', { class: 'field' }, h('span', {}, t('field_notes')), tin.notes),
      h('label', { class: 'row' }, tin.wish, t('wishlist'))),
    row ? votesSection(ctx, row, cid) : null,
    row?.others.length ? h('section', { class: 'card stack' }, h('h2', {}, t('others_tastings')),
      ...row.others.map((o) => h('div', {},
        h('div', {}, h('b', {}, memberName(o)), ' ', h('span', { class: 'stars' }, stars(o.rating)), o.wish ? ` · ${t('wishlist')}` : ''),
        h('div', { class: 'muted small' }, [fmtDate(o.date), o.place].filter(Boolean).join(' · ')),
        flavorLine(o) ? h('div', { class: 'small' }, flavorLine(o)) : null,
        o.notes ? h('p', { style: { whiteSpace: 'pre-wrap', margin: '.25rem 0 0' } }, o.notes) : null))) : null,
    msg,
    h('div', { class: 'row' },
      saveBtn,
      mine?.wish ? h('button', { type: 'button', class: 'tonal', onclick: () => { tin.wish.checked = false; if (!tin.date.value) tin.date.value = today(); save(); } }, t('mark_tasted')) : null,
      h('button', { type: 'button', class: 'text', onclick: back }, t('cancel')),
      h('span', { class: 'grow' }),
      mine && row ? h('button', { type: 'button', class: 'text', onclick: removeMine }, t('remove_my_tasting')) : null,
      canDelete ? h('button', { type: 'button', class: 'text error', onclick: deleteBeer }, t('delete')) : null));
}
