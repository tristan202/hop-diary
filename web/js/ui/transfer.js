import { h } from './dom.js';
import { t } from '../core/i18n.js';
import { toRows } from '../core/rows.js';
import { parse, write, FILE_NAME } from '../core/legacy.js';
import { planImport, buildPayloads, exportRows } from '../core/importer.js';
import { prepareImage } from '../core/images.js';
import { unzipSync, zipSync, strToU8, strFromU8 } from '../../vendor/fflate.js';
import { errorText } from './shell.js';
import { ApiError } from '../core/api.js';

const base = (p) => p.split('/').pop();

/** A .zip (Beer Library backup or our export) or a bare _BeersDatabase.xml → {xml, files: Map<name, bytes>}. */
async function readBackup(file) {
  const bytes = new Uint8Array(await file.arrayBuffer());
  if (bytes[0] !== 0x50 || bytes[1] !== 0x4b) return { xml: new TextDecoder().decode(bytes), files: new Map() };
  const all = unzipSync(bytes);
  const files = new Map();
  let xml = null;
  for (const [path, data] of Object.entries(all)) {
    if (path.endsWith('/')) continue;
    // several XML files: prefer the one in the old app's Backup folder
    if (base(path) === FILE_NAME) { if (xml === null || path.includes('Backup/')) { xml = strFromU8(data); } continue; }
    files.set(base(path), data);
  }
  if (xml === null) throw new Error(t('no_xml_in_zip', FILE_NAME));
  return { xml, files };
}

/** The photos the import will upload: wanted by the plan and present in the file. */
const photoNames = (backup, plan) => [...new Set(plan.items.flatMap((i) => i.imageNames))].filter((n) => backup.files.has(n));

export function transferScreen(ctx) {
  ctx.setTitle(t('import_export'));
  const st = ctx.store.state;
  const status = h('p', { role: 'status' });
  const preview = h('div', { class: 'stack' });

  const fileInput = h('input', { type: 'file', accept: '.zip,.xml,application/zip,text/xml', hidden: true, onchange: async () => {
    const file = fileInput.files[0];
    fileInput.value = '';
    if (!file) return;
    preview.replaceChildren();
    status.textContent = t('loading');
    let backup, plan;
    try {
      if (st.loading || st.error || st.collectionId === null) throw new Error(st.error ? errorText(st.error) : t('loading')); // the plan needs the collection as it is
      backup = await readBackup(file);
      const entries = parse(backup.xml);
      if (!entries.length) throw new Error(t('not_a_backup'));
      plan = { ...planImport(entries, toRows(st), st.me.id), cid: st.collectionId };
    } catch (e) { status.textContent = e.message || errorText(e); return; }
    status.textContent = '';
    const photos = photoNames(backup, plan).length;
    const go = h('button', { onclick: () => runImport(backup, plan, go) }, t('import_start'));
    preview.replaceChildren(h('p', {}, h('b', {}, file.name)), h('p', {}, t('import_preview', plan.stats.newBeers, plan.stats.matched, plan.stats.tastings)),
      photos ? h('p', {}, t('import_photos', photos)) : '',
      plan.cut.length ? h('p', { class: 'muted' }, t('import_cut', plan.cut.join(', '))) : '', go);
  } });

  async function runImport(backup, plan, go) {
    const cid = plan.cid;
    if (st.collectionId !== cid) { preview.replaceChildren(); status.textContent = ''; return; } // planned for another collection: choose the file again
    go.disabled = true;
    const names = photoNames(backup, plan);
    const payloads = [];
    const total = names.length + plan.items.length;
    let doneSteps = 0;
    const progress = () => { status.textContent = t('import_progress', doneSteps, total); };
    try {
      // photos first: the server only accepts a beer's photo names once the files are there
      const imageMap = new Map();
      for (const n of names) {
        progress();
        try {
          const p = await prepareImage(new Blob([backup.files.get(n)]));
          await ctx.api.call('PUT', 'image', { query: { collection: cid, name: p.name }, raw: p.bytes });
          URL.revokeObjectURL(p.url);
          imageMap.set(n, p.name);
        } catch (e) {
          if (e instanceof ApiError) throw e; // the server said no, or the network is gone: stop, rather than import beers without their photos
          ctx.toast(t('image_skipped', n));
        }
        doneSteps++;
      }
      payloads.push(...buildPayloads(plan.items, imageMap, cid));
      const rejected = [];
      for (const p of payloads) {
        progress();
        const r = await ctx.api.call('POST', 'sync', { body: p });
        rejected.push(...(r.rejected ?? []));
        doneSteps += p.beers.length || p.tastings.length;
      }
      await ctx.store.refresh();
      status.textContent = t('import_done') + (rejected.length ? ` · ${[...new Set(rejected.map((r) => t(`rejected_${r.reason}`)))].join(' ')}` : '');
      preview.replaceChildren();
    } catch (e) {
      status.textContent = errorText(e);
      go.disabled = false;
    }
  }

  async function runExport(btn) {
    btn.disabled = true;
    status.textContent = t('loading');
    try {
      const beers = exportRows(toRows(st));
      const files = { [FILE_NAME]: strToU8(write(beers)) };
      for (const name of new Set(beers.flatMap((b) => b.images))) {
        try {
          const url = await ctx.api.imageUrl(st.collectionId, name);
          files[name] = [new Uint8Array(await (await fetch(url)).arrayBuffer()), { level: 0 }]; // JPEGs do not compress
        } catch { ctx.toast(t('image_skipped', name)); }
      }
      const zip = zipSync(files);
      const coll = st.collections.find((c) => c.id === st.collectionId)?.name ?? 'collection';
      const a = h('a', { href: URL.createObjectURL(new Blob([zip], { type: 'application/zip' })),
        download: `HopDiary-${coll.replace(/[^\p{L}\p{N}]+/gu, '-')}-${new Date().toISOString().slice(0, 10)}.zip` });
      document.body.append(a);
      a.click();
      setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 5000);
      status.textContent = '';
    } catch (e) {
      status.textContent = errorText(e);
    } finally {
      btn.disabled = false;
    }
  }

  const exportBtn = h('button', { class: 'tonal', onclick: () => runExport(exportBtn) }, t('export_zip'));
  return h('div', { class: 'stack' },
    h('section', { class: 'card stack' }, h('h2', {}, t('menu_import_file')), h('p', { class: 'muted' }, t('import_text')),
      h('div', {}, h('button', { onclick: () => fileInput.click() }, t('choose_file')), fileInput), preview),
    h('section', { class: 'card stack' }, h('h2', {}, t('menu_export')), h('p', { class: 'muted' }, t('export_text')), h('div', {}, exportBtn)),
    status);
}
