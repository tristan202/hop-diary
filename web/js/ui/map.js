import { h } from './dom.js';
import { t, plural } from '../core/i18n.js';
import { toRows, tasted } from '../core/rows.js';
import { scopeSwitch, getScope } from './stats.js';
import { fmtDate, stars } from './common.js';

let map = null;

export function mapScreen(ctx) {
  const beers = tasted(toRows(ctx.store.state), getScope());
  const placed = beers.filter((b) => Number.isFinite(b.lat) && Number.isFinite(b.lng));
  const unplaced = beers.length - placed.length;
  ctx.setTitle(t('map') + (unplaced > 0 ? ` · ${t('without_location', plural('beers_count', unplaced))}` : ''));
  const holder = h('div', { id: 'map' });
  const bar = h('div', { class: 'row', style: { padding: '.5rem .75rem' } }, scopeSwitch(ctx));
  if (!placed.length) return h('div', {}, bar, h('p', { class: 'muted content' }, t('map_empty')));
  if (!window.L) return h('p', { class: 'error content' }, t('network_error'));

  // Leaflet needs the element in the page to measure it
  queueMicrotask(() => {
    map?.remove();
    map = L.map(holder, { worldCopyJump: true });
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(map);
    const color = getComputedStyle(document.documentElement).getPropertyValue('--primary').trim() || '#8B5000';
    const pts = [];
    for (const b of placed) {
      const content = h('a', { href: `#/beer/${b.uid}`, style: { textDecoration: 'none', color: 'inherit' } },
        h('b', {}, b.name || t('untitled')), h('br'), h('span', { class: 'stars' }, stars(b.rating)), ' ',
        [b.place || t('unknown_place'), fmtDate(b.date)].filter(Boolean).join(' · '));
      L.circleMarker([b.lat, b.lng], { radius: 8, color: '#fff', weight: 2, fillColor: color, fillOpacity: 0.95 }).bindPopup(content).addTo(map);
      pts.push([b.lat, b.lng]);
    }
    pts.length === 1 ? map.setView(pts[0], 12) : map.fitBounds(pts, { padding: [30, 30] });
  });
  return h('div', {}, bar, holder);
}
mapScreen.wide = true;
mapScreen.live = true;
