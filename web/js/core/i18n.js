// Texts come from i18n/<lang>.json, written by tools/i18n/gen.py from the same sources as the Android strings.
export const LANGS = ['en', 'da', 'de', 'sv', 'nb', 'fi', 'nl', 'fr', 'es', 'it', 'pl'];

let lang = 'en', strings = {}, plurals = {}, rules = new Intl.PluralRules('en');

export function setLanguage(l, table) {
  lang = l; strings = table.s ?? {}; plurals = table.p ?? {}; rules = new Intl.PluralRules(l);
}

export const language = () => lang;

// Android placeholders: %1$s, %2$d …, and bare %s / %d in order
function fill(s, args) {
  let i = 0;
  return s.replace(/%(?:(\d+)\$)?([sd])/g, (m, n, type) => {
    const v = args[n ? n - 1 : i++];
    return v === undefined ? m : String(v);
  });
}

export const t = (key, ...args) => (key in strings ? fill(strings[key], args) : key);

export function plural(key, n, ...args) {
  const forms = plurals[key];
  if (!forms) return key;
  const cat = rules.select(n);
  const order = forms.length === 4 ? ['one', 'few', 'many', 'other'] : ['one', 'other'];
  const i = order.indexOf(cat);
  return fill(forms[i < 0 ? order.length - 1 : i], [n, ...args]);
}

export function pickLanguage(prefs) {
  for (const p of prefs ?? []) {
    let l = String(p).toLowerCase().split('-')[0];
    if (l === 'no' || l === 'nn') l = 'nb';
    if (LANGS.includes(l)) return l;
  }
  return 'en';
}
