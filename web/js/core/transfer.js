// Moves or copies my beers from one shared collection to another: the beer's facts and photos plus my own tasting.
import { normKey } from './edit.js';
import { toRows } from './rows.js';

const FACTS = ['name', 'brewery', 'style', 'country', 'abv', 'ibu', 'blg', 'ebc', 'bottle_size', 'barcode'];
const TASTING = ['rating', 'notes', 'date', 'place', 'lat', 'lng', 'count', 'price', 'currency', 'wish', 'tags', 'buy_again', 'occasion'];
const pick = (o, keys) => Object.fromEntries(keys.map((k) => [k, o[k]]));
const same = (a, b) => TASTING.every((k) => a[k] === b[k]);
const blank = (v) => v === null || v === undefined || v === '';

/** Where the open collection's beers can go: my other collections, then those whose owner must agree first (approval: true). */
export function targets({ me, collections, others = [], collectionId }) {
  return [...collections.filter((c) => c.id !== collectionId), ...others].map((c) => ({ ...c, approval: !!c.owner_id && c.owner_id !== me?.id }))
    .sort((a, b) => a.approval - b.approval);
}

/** Copies first and removes only what the server took, so stopping halfway loses nothing: the same move again finishes it.
 *  Returns {done, kept, rejected}: kept = my different tasting is already there, or the beer changed meanwhile. */
export async function transfer({ api, me, from, to, uids, move, onProgress = () => {}, size = 50 }) {
  const rows = async (collection) => {
    const r = await api.call('GET', 'sync', { query: { collection, since: 0 } });
    return toRows({ me, beers: new Map(r.beers.map((b) => [b.uid, b])), tastings: new Map(r.tastings.map((x) => [`${x.beer_uid}|${x.user_id}`, x])) });
  };
  const byUid = async () => new Map((await rows(from)).map((r) => [r.uid, r]));
  const source = await byUid();
  const target = new Map((await rows(to)).map((r) => [normKey(r.name, r.brewery), r]));

  let done = 0, kept = 0;
  const rejected = new Set();
  const items = [];
  for (const uid of uids) {
    const r = source.get(uid);
    if (!r?.mine) continue;
    const k = normKey(r.name, r.brewery);
    const there = target.get(k);
    const tasting = pick(r.mine, TASTING);
    if (there?.mine && !same(there.mine, tasting)) { kept++; continue; }
    const facts = pick(r, there ? FACTS.filter((f) => blank(there[f]) && !blank(r[f])) : FACTS);
    const images = r.images.filter((n) => !there?.images.includes(n));
    const item = { uid: there?.uid ?? crypto.randomUUID(), row: r, facts, images, tasting: there?.mine ? null : tasting };
    items.push(item);
    target.set(k, { ...there, ...facts, uid: item.uid, images: [...(there?.images ?? []), ...images], mine: tasting }); // the same beer twice among [uids]
  }

  for (let i = 0; i < items.length; i += size) {
    const batch = items.slice(i, i + size);
    // photos first: the server only accepts a beer's photo names once the files are there
    for (const [n, it] of batch.entries()) {
      onProgress(i + n, items.length);
      const sent = [];
      for (const name of it.images) {
        let url;
        try { url = await api.imageUrl(from, name); } catch (e) { if (e.status === 404) continue; throw e; } // 404: the server has lost it already
        await api.call('PUT', 'image', { query: { collection: to, name }, raw: new Uint8Array(await (await fetch(url)).arrayBuffer()) });
        sent.push(name);
      }
      it.images = sent;
    }
    const beers = batch.filter((it) => Object.keys(it.facts).length || it.images.length)
      .map((it) => ({ uid: it.uid, set: it.facts, ...(it.images.length ? { images_add: it.images } : {}) }));
    const tastings = batch.filter((it) => it.tasting).map((it) => ({ beer_uid: it.uid, set: it.tasting }));
    const refused = new Set();
    const push = async (body) => {
      for (const r of (await api.call('POST', 'sync', { body })).rejected ?? []) { rejected.add(r.reason); refused.add(r.uid ?? r.beer_uid); }
    };
    if (beers.length || tastings.length) await push({ collection: to, beers, tastings });
    let ok = batch.filter((it) => !refused.has(it.uid));
    if (move && ok.length) {
      const now = await byUid(); // others may have tasted, or I may have edited on the phone, since the first look
      const unchanged = ok.filter(({ row }) => { const n = now.get(row.uid); return n?.mine && n.rev === row.rev && n.mine.rev === row.mine.rev; });
      kept += ok.length - unchanged.length;
      const shared = ({ row }) => now.get(row.uid).others.length > 0;
      if (unchanged.length) await push({ collection: from, beers: unchanged.filter((it) => !shared(it)).map((it) => ({ uid: it.row.uid, delete: true })),
        tastings: unchanged.filter(shared).map((it) => ({ beer_uid: it.row.uid, delete: true })) });
      ok = unchanged.filter((it) => !refused.has(it.row.uid));
    }
    done += ok.length;
  }
  return { done, kept, rejected: [...rejected] };
}
