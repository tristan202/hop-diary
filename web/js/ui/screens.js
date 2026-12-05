// Screen registry: '#/<name>/<args…>' → screen. Filled in by the later screens.
import { h } from './dom.js';
import { t, plural } from '../core/i18n.js';
import { toRows } from '../core/rows.js';

function placeholder(ctx) {
  const s = ctx.store.state;
  ctx.setTitle(s.collections.find((c) => c.id === s.collectionId)?.name ?? 'Hop Diary');
  return h('p', { class: 'muted' }, s.loading ? t('loading') : plural('beers_count', toRows(s).length));
}
placeholder.live = true;

export const screens = { list: placeholder };
