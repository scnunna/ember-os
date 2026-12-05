const test = require('node:test');
const assert = require('node:assert');
const A = require('../lib/approval.js');

const req = (extra = {}) => ({ type: 'request', step: { n: 1 }, tabId: 5, url: 'https://example.com/a', destructive: false, ...extra });

test('normal click needs exactly one approval', () => {
  let s = A.reduce(A.create(), req());
  assert.strictEqual(s.phase, 'confirm1');
  s = A.reduce(s, { type: 'approve' });
  assert.strictEqual(s.phase, 'run'); assert.strictEqual(s.approvals, 1);
  s = A.reduce(s, { type: 'finished', ok: true });
  assert.strictEqual(s.phase, 'done');
});

test('delete needs two approvals', () => {
  let s = A.reduce(A.create(), req({ destructive: true }));
  s = A.reduce(s, { type: 'approve' });
  assert.strictEqual(s.phase, 'confirm2');
  s = A.reduce(s, { type: 'approve' });
  assert.strictEqual(s.phase, 'run'); assert.strictEqual(s.approvals, 2);
});

test('tab change or URL change resets to idle', () => {
  let s = A.reduce(A.create(), req({ destructive: true }));
  s = A.reduce(s, { type: 'approve' });
  assert.strictEqual(A.reduce(s, { type: 'tabChanged', tabId: 6, url: 'https://example.com/a' }).phase, 'idle');
  assert.strictEqual(A.reduce(s, { type: 'tabChanged', tabId: 5, url: 'https://example.com/b' }).phase, 'idle');
  assert.strictEqual(A.reduce(s, { type: 'tabChanged', tabId: 5, url: 'https://example.com/a' }).phase, 'confirm2');
});

test('approve while idle or refused does nothing; refusal never runs', () => {
  assert.strictEqual(A.reduce(A.create(), { type: 'approve' }).phase, 'idle');
  let s = A.reduce(A.create(), req({ refusal: 'You type this one yourself.' }));
  assert.strictEqual(s.phase, 'refused');
  assert.strictEqual(A.reduce(s, { type: 'approve' }).phase, 'refused');
});

test('cancel resets; cannot jump to run without approvals', () => {
  let s = A.reduce(A.create(), req());
  assert.strictEqual(A.reduce(s, { type: 'cancel' }).phase, 'idle');
  assert.strictEqual(A.reduce(s, { type: 'finished', ok: true }).phase, 'confirm1');
});
