// Port of data/LegacyBackup.kt: the old Beer Library app's backup, `<beers><beer><name>…</name>…</beer></beers>` in _BeersDatabase.xml.
// - text fields are java.net.URLEncoder-encoded; old exports wrote "!@#" for newlines in notes
// - -1 means "not set"; date is dd-MM-yyyy, dateunix is seconds
// - older backups used the raw DB column names (imagename, label, bak_text1, bak_text2, bak_real1)
// The format is flat, so a small regex reader does the job in both the browser and Node (tests).
import { parseOccasion } from './occasion.js';

export const FILE_NAME = '_BeersDatabase.xml';

const ENT = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'" };
const unxml = (s) => s.replace(/&(#x[0-9a-f]+|#\d+|\w+);/gi, (m, e) => (e[0] === '#'
  ? String.fromCodePoint(e[1].toLowerCase() === 'x' ? parseInt(e.slice(2), 16) : parseInt(e.slice(1), 10)) : ENT[e] ?? m));
const xmlEscape = (s) => s.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');

// java.net.URLDecoder / URLEncoder (UTF-8): '+' is a space, and only a-z A-Z 0-9 . - * _ stay as they are
function decode(s) {
  if (!s) return '';
  try { return decodeURIComponent(s.replaceAll('+', ' ')); } catch { return s; }
}
const encode = (s) => (s ? encodeURIComponent(s).replace(/[!'()~]/g, (c) => `%${c.charCodeAt(0).toString(16).toUpperCase()}`).replaceAll('%20', '+') : '');

function validIso(y, m, d) {
  const dt = new Date(Date.UTC(y, m - 1, d));
  return dt.getUTCFullYear() === y && dt.getUTCMonth() === m - 1 && dt.getUTCDate() === d;
}
const pad = (n, w = 2) => String(n).padStart(w, '0');

function toIso(ddMMyyyy, unixSeconds) {
  const m = /^\s*(\d{1,2})-(\d{1,2})-(\d{4})\s*$/.exec(ddMMyyyy ?? '');
  if (m && validIso(+m[3], +m[2], +m[1])) return `${m[3]}-${pad(m[2])}-${pad(m[1])}`;
  const sec = Number.parseInt(String(unixSeconds ?? '').trim(), 10);
  if (sec > 0) { const d = new Date(sec * 1000); return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`; }
  return '';
}

export function parse(xml) {
  const out = [];
  for (const [, body] of String(xml).matchAll(/<beer>([\s\S]*?)<\/beer>/g)) {
    const tags = new Map();
    for (const m of body.matchAll(/<(\w+)\s*\/>|<(\w+)>([\s\S]*?)<\/\2>/g)) {
      const name = m[1] ?? m[2];
      if (!tags.has(name)) tags.set(name, m[1] ? '' : unxml(m[3]));
    }
    const get = (...names) => names.map((n) => tags.get(n)).find((v) => v !== undefined);
    const text = (...names) => decode(get(...names));
    const num = (...names) => { const v = Number.parseFloat(String(get(...names) ?? '').trim()); return Number.isFinite(v) && v > -1 ? v : null; };
    const coord = (n) => { const v = Number.parseFloat(String(get(n) ?? '').trim()); return Number.isFinite(v) ? v : null; }; // negative is a real place
    const count = Math.trunc(Number.parseFloat(String(get('beerscount') ?? '').trim()));
    out.push({
      beer: {
        name: text('name'), brewery: text('brewery', 'bak_text2'), style: text('style'), country: get('country') ?? '', place: text('place'),
        rating: num('rating') ?? 0, date: toIso(get('date'), get('dateunix', 'bak_text1')),
        abv: num('abv', 'bak_real1'), ibu: num('ibu'), blg: num('blg'), ebc: text('ebc'), price: num('price'), currency: text('currency'),
        bottle_size: text('bottlesize'), count: Number.isFinite(count) ? Math.max(1, count) : 1,
        notes: decode(get('notes')?.replaceAll('!@#', '\n')), barcode: (get('barcode') ?? '').trim(), lat: coord('lat'), lng: coord('lng'),
        uid: (get('uid') ?? '').trim() || null, updated: Number.parseInt(get('updated') ?? '', 10) || null, wish: (get('wish') ?? '').trim() === '1',
        tags: (get('flavors') ?? '').trim(), buy_again: { 1: true, 0: false }[(get('buyagain') ?? '').trim()] ?? null,
        occasion: parseOccasion((get('occasion') ?? '').trim()),
      },
      imageNames: [get('image1', 'imagename'), get('image2', 'label'), get('image3'), get('image4')]
        .filter((n) => n && n.trim()).map((n) => n.trim().split('/').pop()),
    });
  }
  return out;
}

/** Our export uses the same format, so the old app can read it too. beers carry `images` (file names in the zip). */
export function write(beers) {
  let s = "<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><beers flavors='1' occasion='1'>";
  for (const b of beers) {
    s += '<beer>';
    const tag = (t, v) => { if (v !== null && v !== undefined && v !== '') s += `<${t}>${xmlEscape(String(v))}</${t}>`; };
    const img = (i) => b.images?.[i];
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(b.date ?? '');
    tag('name', encode(b.name)); tag('country', b.country); tag('notes', encode(b.notes)); tag('rating', b.rating ?? 0);
    tag('date', m ? `${m[3]}-${m[2]}-${m[1]}` : null); tag('image1', img(0)); tag('place', encode(b.place));
    tag('dateunix', m ? Date.UTC(+m[1], +m[2] - 1, +m[3]) / 1000 : null);
    tag('brewery', encode(b.brewery)); tag('style', encode(b.style)); tag('image2', img(1));
    tag('abv', b.abv); tag('ibu', b.ibu); tag('blg', b.blg); tag('ebc', encode(b.ebc)); tag('price', b.price); tag('currency', encode(b.currency));
    tag('image3', img(2)); tag('image4', img(3)); tag('bottlesize', encode(b.bottle_size)); tag('beerscount', b.count ?? 1);
    // ours; the old app reads only the tags it knows
    tag('barcode', b.barcode); tag('lat', b.lat); tag('lng', b.lng); tag('uid', b.uid); tag('updated', b.updated);
    if (b.wish) tag('wish', '1');
    tag('flavors', b.tags); if (b.buy_again === true || b.buy_again === false) tag('buyagain', b.buy_again ? '1' : '0'); tag('occasion', b.occasion);
    s += '</beer>';
  }
  return `${s}</beers>`;
}
