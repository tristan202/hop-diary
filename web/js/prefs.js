import { setLanguage, pickLanguage } from './core/i18n.js';

// Browser-side choices (token, collection, language, theme), kept apart from main.js so screens can use them.
export const prefs = {
  get: (k) => localStorage.getItem(`hopdiary.${k}`),
  set: (k, v) => (v === null || v === undefined ? localStorage.removeItem(`hopdiary.${k}`) : localStorage.setItem(`hopdiary.${k}`, v)),
};

export async function loadLanguage(choice) {
  const lang = choice && choice !== 'auto' ? choice : pickLanguage(navigator.languages);
  const table = await (await fetch(`i18n/${lang}.json`)).json();
  setLanguage(lang, table);
  document.documentElement.lang = lang;
}

export function applyTheme(theme) {
  if (theme === 'light' || theme === 'dark') document.documentElement.dataset.theme = theme;
  else delete document.documentElement.dataset.theme;
}
