// Pure logic behind the list and the beer screen: what changed, what to send, duplicates, filtering.
import { language } from './i18n.js';
import { parseTags } from './flavors.js';
import { hasOccasion } from './occasion.js';

export const BEER_TEXT = ['name', 'brewery', 'style', 'country', 'ebc', 'bottle_size', 'barcode'];
export const BEER_NUM = ['abv', 'ibu', 'blg'];
const TASTING_TYPE = { rating: 'num', notes: 'raw', date: 'text', place: 'text', lat: 'num', lng: 'num', count: 'int', price: 'num', currency: 'text', wish: 'bool',
  tags: 'text', buy_again: 'bool?', occasion: 'text' };

/** '4,6' → 4.6, '' → null, anything else → NaN (the form shows it as an error). */
export function parseNum(v) {
  if (v === null || v === undefined) return null;
  if (typeof v === 'number') return v;
  const s = String(v).trim().replace(',', '.');
  return s === '' ? null : /^-?\d+(\.\d+)?$/.test(s) ? Number(s) : NaN;
}

const norm = {
  text: (v) => String(v ?? '').trim(),
  raw: (v) => String(v ?? ''), // notes keep their line breaks and spacing
  num: parseNum,
  int: (v) => { const n = parseNum(v); return n === null ? 1 : n; },
  bool: (v) => Boolean(v),
  'bool?': (v) => (v === null || v === undefined ? null : Boolean(v)), // null: not answered
};

function diff(before, form, types) {
  const set = {};
  for (const [k, type] of Object.entries(types)) {
    if (!(k in form)) continue;
    const v = norm[type](form[k]);
    if (before === null) { set[k] = v; continue; }
    const old = before[k] ?? (type === 'num' || type === 'bool?' ? null : type === 'bool' ? false : '');
    if (type === 'bool' ? Boolean(old) !== v : type === 'bool?' ? norm['bool?'](old) !== v : old !== v) set[k] = v;
  }
  return set;
}

const BEER_TYPES = Object.fromEntries([...BEER_TEXT.map((k) => [k, 'text']), ...BEER_NUM.map((k) => [k, 'num'])]);

/** Only the shared fields the form changed, so a save never overwrites someone else's edit of another field. */
export const diffBeer = (before, form) => diff(before, form, BEER_TYPES);
export const diffTasting = (before, form) => diff(before, form, TASTING_TYPE);

export function buildPush(collection, uid, beerSet, imagesAdd, imagesRemove, tastingSet) {
  const beers = [], tastings = [];
  if (Object.keys(beerSet).length || imagesAdd.length || imagesRemove.length) {
    const b = { uid, set: beerSet };
    if (imagesAdd.length) b.images_add = imagesAdd;
    if (imagesRemove.length) b.images_remove = imagesRemove;
    beers.push(b);
  }
  if (Object.keys(tastingSet).length) tastings.push({ beer_uid: uid, set: tastingSet });
  return { collection, beers, tastings };
}

/** A tasting with more in it than a vote: removing the vote must keep the rest. */
const hasMore = (x) => Boolean(x.notes?.trim() || x.place?.trim() || x.price != null || x.lat != null || x.currency?.trim() || x.wish || (x.count ?? 1) > 1
  || Boolean(x.tags?.trim()) || (x.buy_again ?? null) !== null || Boolean(x.occasion));

/**
 * Another member's vote: a new one gets the rating and [date]; on an existing tasting only the rating changes. 0 removes the
 * vote: the whole tasting when it holds nothing else, otherwise only its rating.
 */
export function buildVote(collection, uid, userId, rating, existing, date) {
  const id = { beer_uid: uid, user_id: userId };
  const t = rating > 0 ? { ...id, set: existing ? { rating } : { rating, date } }
    : existing && hasMore(existing) ? { ...id, set: { rating: 0 } } : { ...id, delete: true };
  return { collection, beers: [], tastings: [t] };
}

/** Same beer: name and brewery, ignoring case and spacing. Import matches the same way. */
export const normKey = (name, brewery) => [name, brewery].map((s) => String(s ?? '').trim().replace(/\s+/g, ' ').toLowerCase()).join('|');

export function findDuplicate(rows, name, brewery, exceptUid) {
  const k = normKey(name, brewery);
  return rows.find((r) => r.uid !== exceptUid && normKey(r.name, r.brewery) === k) ?? null;
}

/** Each value once whatever the case and spaces, sorted; empty ones left out. */
export const distinct = (vals) => [...new Map(vals.map((v) => String(v ?? '').trim()).filter(Boolean).map((v) => [v.toLowerCase(), v])).values()]
  .sort((a, b) => a.localeCompare(b, language(), { sensitivity: 'base' }));

/** What the collection already holds, offered while typing: field => values; place and currency from my own tastings. */
export const suggestions = (rows) =>
  Object.fromEntries(['brewery', 'style', 'country', 'bottle_size', 'place', 'currency'].map((k) => [k, distinct(rows.map((r) => r[k] ?? r.mine?.[k]))]));

const firstDate = (r) => r.mine?.date || r.tastings.map((t) => t.date).filter(Boolean).sort()[0] || '';
const score = (r) => (r.mine?.rating > 0 ? r.mine.rating : r.avg ?? 0);

/** The list filter: style/country (case and spaces ignored), and my own tasting's flavor, buy-again and occasion; empty parts match all. */
export function filterMatches(r, { style = '', country = '', flavor = '', buy_again = null, occasion = '' } = {}) {
  const same = (a, b) => String(a ?? '').trim().toLowerCase() === b.trim().toLowerCase();
  return (!style || same(r.style, style)) && (!country || same(r.country, country)) &&
    (!flavor || parseTags(r.mine?.tags).includes(flavor)) && (buy_again === null || r.mine?.buy_again === buy_again) &&
    (!occasion || hasOccasion(r.mine?.occasion, occasion));
}

export function filterRows(rows, { query = '', sort = 'NEWEST', wishlist = false, filter = {} } = {}) {
  const q = query.trim().toLowerCase();
  let out = rows.filter((r) => {
    if (wishlist) return Boolean(r.mine?.wish);
    // a beer that only I have, as a wish, belongs on the wishlist and not in the collection
    if (r.mine?.wish && !r.tastings.some((t) => !t.wish)) return false;
    return true;
  });
  out = out.filter((r) => filterMatches(r, filter));
  if (q) out = out.filter((r) => [r.name, r.brewery, r.style, r.country, r.mine?.place].some((s) => String(s ?? '').toLowerCase().includes(q)));
  const coll = new Intl.Collator(language(), { sensitivity: 'base' });
  const by = {
    NEWEST: (a, b) => firstDate(b).localeCompare(firstDate(a)) || b.rev - a.rev,
    BEST: (a, b) => score(b) - score(a) || coll.compare(a.name, b.name),
    NAME: (a, b) => coll.compare(a.name, b.name),
    BREWERY: (a, b) => coll.compare(a.brewery, b.brewery) || coll.compare(a.name, b.name),
    STRONGEST: (a, b) => (b.abv ?? -1) - (a.abv ?? -1) || coll.compare(a.name, b.name),
    MOST: (a, b) => (b.mine?.count ?? 0) - (a.mine?.count ?? 0) || coll.compare(a.name, b.name),
  }[sort] ?? (() => 0);
  return out.sort(by);
}

/** The web search's answer for the beer's inputs: only fields that are empty now (input name -> text). */
export function fillFromLabel(label, values) {
  const out = {};
  for (const [from, to] of [['name', 'name'], ['brewery', 'brewery'], ['style', 'style'], ['country', 'country'], ['abv', 'abv'], ['ibu', 'ibu'], ['size', 'bottle_size']]) {
    const v = label[from];
    if (v === null || v === undefined || String(v).trim() === '' || String(values[to] ?? '').trim() !== '') continue;
    out[to] = String(v).trim();
  }
  return out;
}
