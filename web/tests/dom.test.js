import { test } from 'node:test';
import assert from 'node:assert/strict';

// minimal DOM stand-in: records what h() does
const log = [];
class Node_ { constructor(tag) { this.tag = tag; this.children = []; this.attrs = {}; this.listeners = {}; this.style = {}; this.dataset = {}; }
  appendChild(c) { this.children.push(c); return c; }
  setAttribute(k, v) { this.attrs[k] = String(v); }
  addEventListener(k, f) { this.listeners[k] = f; }
  set innerHTML(v) { log.push(['innerHTML', v]); }
  get firstChild() { return this.children[0] ?? null; }
  removeChild(c) { this.children.splice(this.children.indexOf(c), 1); } }
globalThis.document = { createElement: (t) => new Node_(t), createTextNode: (s) => ({ text: s }) };
const { h, clear } = await import('../js/ui/dom.js');

test('text children are text nodes, never HTML', () => {
  const evil = '<img src=x onerror=alert(1)>';
  const p = h('p', {}, evil);
  assert.deepEqual(p.children, [{ text: evil }]);
  assert.deepEqual(log, []);
});

test('attributes, listeners, class, style, dataset and nested arrays', () => {
  const f = () => {};
  const b = h('button', { class: 'x', onclick: f, style: { color: 'red' }, dataset: { id: '7' }, title: 'T', hidden: false }, ['a', null, ['b']], 3);
  assert.equal(b.attrs.class, 'x');
  assert.equal(b.listeners.click, f);
  assert.equal(b.style.color, 'red');
  assert.equal(b.dataset.id, '7');
  assert.equal(b.attrs.title, 'T');
  assert.equal(b.attrs.hidden, undefined);
  assert.deepEqual(b.children, [{ text: 'a' }, { text: 'b' }, { text: '3' }]);
  clear(b);
  assert.equal(b.children.length, 0);
});
