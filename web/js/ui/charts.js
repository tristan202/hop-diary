// Small SVG charts for the statistics screen: one series, one hue, thin bars with rounded data ends, hover tooltips.
import { h } from './dom.js';

const NS = 'http://www.w3.org/2000/svg';
// drawn at the width it will show at, so 11px text stays 11px on a phone
const width = () => Math.max(280, Math.min(860, (globalThis.innerWidth ?? 600) - 64));
function s(tag, attrs = {}, ...kids) {
  const el = document.createElementNS(NS, tag);
  for (const [k, v] of Object.entries(attrs)) if (v !== undefined && v !== null) el.setAttribute(k, String(v));
  for (const c of kids) if (c !== null && c !== undefined) el.appendChild(typeof c === 'string' ? document.createTextNode(c) : c);
  return el;
}

let tip;
function tooltip(el, text) {
  el.addEventListener('pointermove', (e) => {
    tip ??= document.body.appendChild(h('div', { class: 'tooltip', role: 'presentation' }));
    tip.textContent = text;
    tip.style.left = `${e.clientX + 12}px`;
    tip.style.top = `${e.clientY - 28}px`;
    tip.hidden = false;
  });
  el.addEventListener('pointerleave', () => { if (tip) tip.hidden = true; });
}

// a bar whose free end is rounded (4px) and whose base sits square on the axis
function barPath(x, y, w, hgt, horizontal) {
  const r = Math.min(4, w / 2, hgt);
  if (hgt <= 0) return '';
  if (!horizontal) return `M${x},${y + hgt}V${y + r}Q${x},${y} ${x + r},${y}H${x + w - r}Q${x + w},${y} ${x + w},${y + r}V${y + hgt}Z`;
  return `M${x},${y}H${x + hgt - r}Q${x + hgt},${y} ${x + hgt},${y + r}V${y + w - r}Q${x + hgt},${y + w} ${x + hgt - r},${y + w}H${x}Z`;
}

/** Vertical columns with labels under each; the tallest value is written above its column. */
export function columns(bars, describe = (b) => `${b.label}: ${b.value}`) {
  const W = width(), H = 180, top = 18, bottom = 22;
  const max = Math.max(1, ...bars.map((b) => b.value));
  const slot = W / bars.length, w = Math.max(4, Math.min(28, slot * 0.55));
  const svg = s('svg', { viewBox: `0 0 ${W} ${H}`, class: 'chart', role: 'img', 'aria-label': bars.map(describe).join(', ') });
  svg.append(s('line', { x1: 0, x2: W, y1: H - bottom, y2: H - bottom, class: 'axis' }));
  const peak = bars.findIndex((b) => b.value === max);
  const every = Math.ceil(bars.length / 14); // thin out x labels when there are many years
  bars.forEach((b, i) => {
    const hgt = (b.value / max) * (H - top - bottom), x = i * slot + (slot - w) / 2, y = H - bottom - hgt;
    const hit = s('rect', { x: i * slot, y: 0, width: slot, height: H, fill: 'transparent' }, s('title', {}, describe(b)));
    tooltip(hit, describe(b));
    svg.append(s('path', { d: barPath(x, y, w, hgt, false), class: 'bar' }), hit);
    if (i % every === 0 || i === bars.length - 1) svg.append(s('text', { x: x + w / 2, y: H - 6, 'text-anchor': 'middle' }, b.label));
    if (i === peak && b.value > 0) svg.append(s('text', { x: x + w / 2, y: y - 5, 'text-anchor': 'middle' }, String(b.value)));
  });
  return svg;
}

/** Horizontal bars, label on the left and value at the bar's end (top lists of up to 8). */
export function hbars(bars, describe = (b) => `${b.label}: ${b.value}`) {
  const W = width(), row = 26, labelW = Math.min(200, W * 0.38), valueW = 40;
  const H = bars.length * row;
  const max = Math.max(1, ...bars.map((b) => b.value));
  const svg = s('svg', { viewBox: `0 0 ${W} ${H}`, class: 'chart', role: 'img', 'aria-label': bars.map(describe).join(', ') });
  bars.forEach((b, i) => {
    const y = i * row, len = (b.value / max) * (W - labelW - valueW), bh = 12;
    const chars = Math.floor(labelW / 7);
    const label = b.label.length > chars ? `${b.label.slice(0, chars - 1)}…` : b.label;
    const hit = s('rect', { x: 0, y, width: W, height: row, fill: 'transparent' }, s('title', {}, describe(b)));
    tooltip(hit, describe(b));
    svg.append(
      s('text', { x: labelW - 8, y: y + row / 2 + 4, 'text-anchor': 'end' }, label),
      s('path', { d: barPath(labelW, y + (row - bh) / 2, bh, len, true), class: 'bar' }),
      s('text', { x: labelW + len + 6, y: y + row / 2 + 4 }, String(b.value)),
      hit);
  });
  return svg;
}
