const test = require('node:test');
const assert = require('node:assert');
const { buildOutline } = require('../lib/outline.js');
const { el, fakeDoc, fakeWin } = require('./fake-dom.js');

test('assigns data-amber-ref and shapes items', () => {
  const b = el('button', { id: 'save' }, { text: 'Save' });
  const out = buildOutline(fakeDoc([b]), fakeWin());
  assert.strictEqual(out.length, 1);
  assert.strictEqual(out[0].ref, 'e1');
  assert.strictEqual(b.getAttribute('data-amber-ref'), 'e1');
  assert.deepStrictEqual(Object.keys(out[0]).sort(), ['h', 'name', 'ref', 'role', 'tag', 'text', 'type', 'w', 'x', 'y']);
  assert.strictEqual(out[0].role, 'button');
  assert.strictEqual(out[0].text, 'Save');
});

test('skips hidden elements', () => {
  const vis = el('a', { href: '#' }, { text: 'ok' });
  const hid = el('button', {}, { hidden: true, text: 'no' });
  const zero = el('button', {}, { text: 'zero', rect: { left: 0, top: 0, width: 0, height: 0 } });
  const css = el('button', { id: 'css' }, { text: 'css' });
  const aria = el('button', { 'aria-hidden': 'true' }, { text: 'aria' });
  const out = buildOutline(fakeDoc([vis, hid, zero, css, aria]), fakeWin((e) => (e.id === 'css' ? { display: 'none' } : {})));
  assert.deepStrictEqual(out.map((o) => o.text), ['ok']);
});

test('keeps existing refs and continues numbering', () => {
  const a = el('button', { 'data-amber-ref': 'e7' }, { text: 'a' });
  const b = el('button', {}, { text: 'b' });
  const out = buildOutline(fakeDoc([a, b]), fakeWin());
  assert.deepStrictEqual(out.map((o) => o.ref), ['e7', 'e8']);
});

test('caps at 250 and clips text to 80 chars; never includes field values', () => {
  const many = Array.from({ length: 300 }, (_, i) => el('button', {}, { text: 'x'.repeat(200) + i }));
  const out = buildOutline(fakeDoc(many), fakeWin());
  assert.strictEqual(out.length, 250);
  assert.ok(out[0].text.length <= 80);
  const inp = el('input', { type: 'text', value: 'secret-value', placeholder: 'Name' }, { text: 'secret-value' });
  const o = buildOutline(fakeDoc([inp]), fakeWin())[0];
  assert.strictEqual(o.text, '');
  assert.ok(!JSON.stringify(o).includes('secret-value'));
  assert.strictEqual(o.name, 'Name');
});

test('in-viewport elements come first', () => {
  const off = el('button', {}, { text: 'off', rect: { left: 0, top: 5000, width: 50, height: 20 } });
  const on = el('button', {}, { text: 'on' });
  assert.deepStrictEqual(buildOutline(fakeDoc([off, on]), fakeWin()).map((o) => o.text), ['on', 'off']);
});
