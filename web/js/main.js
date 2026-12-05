import { setLanguage, pickLanguage, t } from './core/i18n.js';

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

await loadLanguage(localStorage.getItem('hopdiary.lang'));
applyTheme(localStorage.getItem('hopdiary.theme'));
document.getElementById('app').textContent = t('loading');
