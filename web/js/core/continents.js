// Port of data/Continents.kt: country → continent, from the old app's 228 countries.
// Beer Library stored the ISO code in "country"; people also type names, so names in several languages are matched too.
const BY_CONTINENT = {
  AF: 'AO BF BI BJ BW CD CF CG CI CM CV DJ DZ EG EH ER ET GA GH GM GN GQ GW KE KM LR LS LY MA MG ML MR MU MW MZ NA NE NG RE RW SC SD SL SN SO ST SZ TD TG TN TZ UG ZA ZM ZW',
  AQ: 'AQ',
  AS: 'AE AF AM AZ BD BH BN BT CN HK ID IL IN IQ IR JO JP KG KH KP KR KW KZ LA LB LK MM MN MO MV MY NP OM PH PK PS QA SA SG SY TH TJ TL TM TW UZ VN YE',
  AU: 'AU CK FJ FM GU KI MH NC NR NZ PF PG PW SB TO TV VU WS',
  EU: 'AD AL AT BA BE BG BY CH CY CZ DE DK EE ES FI FO FR GB GB_ENG GB_NIR GB_SCT GB_WLS GE GG GI GR HR HU IE IM IS IT JE KO LI LT LU LV MC MD ME MK MT NL NO PL PT RO RS RU SE SI SK SM TR UA VA',
  NA: 'AG AI AN AS AW BB BM BS BZ CA CR CU DM DO GD GL GP GT HN HT JM KN KY LC MQ MS MX NI PA PR SV TC TT US VC VG VI',
  SA: 'AR BO BR CL CO EC GY PE PY SR UY VE',
};
const CONTINENT_OF = new Map(Object.entries(BY_CONTINENT).flatMap(([c, isos]) => isos.split(' ').map((i) => [i, c])));
const EXTRA = { usa: 'US', uk: 'GB', england: 'GB', skotland: 'GB', scotland: 'GB', wales: 'GB', holland: 'NL' };
const LANGS = ['en', 'da', 'de', 'pl', 'fr', 'sv', 'nb'];

let byName = null;
function names() {
  if (byName) return byName;
  byName = new Map();
  const dn = LANGS.map((l) => new Intl.DisplayNames([l], { type: 'region', fallback: 'none' }));
  for (const code of CONTINENT_OF.keys()) {
    if (code.length !== 2) { byName.set(code.toLowerCase(), code); continue; } // GB_ENG and friends are only known by code
    for (const d of dn) {
      let n; try { n = d.of(code); } catch { n = null; }
      if (n) byName.set(n.toLowerCase(), code);
    }
  }
  for (const [k, v] of Object.entries(EXTRA)) byName.set(k, v);
  return byName;
}

/** ISO code for a country as written in the collection, or null if unknown. */
export function iso(country) {
  const c = String(country ?? '').trim();
  if (c.length === 2 && CONTINENT_OF.has(c.toUpperCase())) return c.toUpperCase();
  return names().get(c.toLowerCase()) ?? null;
}

/** 'EU', 'AS', 'AF', 'NA', 'SA', 'AU' (Oceania) or 'AQ'; null if the country is unknown. */
export function continentOf(country) {
  const i = iso(country);
  return i ? CONTINENT_OF.get(i) ?? null : null;
}
