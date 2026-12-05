const test = require('node:test');
const assert = require('node:assert');
const R = require('../lib/recorder.js');
const run = (evs, s = R.create()) => evs.reduce((a, e) => R.reduce(a, e), s);

test('idle -> recording -> paused -> recording -> idle on send', () => {
  let s = R.reduce(R.create(), { type: 'start' }); assert.strictEqual(s.phase, 'recording');
  s = R.reduce(s, { type: 'tick', ms: 2000 });
  s = R.reduce(s, { type: 'pause' }); assert.strictEqual(s.phase, 'paused');
  s = R.reduce(s, { type: 'resume' }); assert.strictEqual(s.phase, 'recording'); assert.strictEqual(s.ms, 2000);
  s = R.reduce(s, { type: 'send' }); assert.strictEqual(s.phase, 'idle'); assert.strictEqual(s.outcome, 'send');
});
test('discard returns to idle without sending', () => {
  const s = run([{ type: 'start' }, { type: 'tick', ms: 4000 }, { type: 'pause' }, { type: 'discard' }]);
  assert.strictEqual(s.phase, 'idle'); assert.strictEqual(s.outcome, 'discard'); assert.strictEqual(s.ms, 0);
});
test('clips under 0.6 s are rejected as short', () => {
  assert.strictEqual(run([{ type: 'start' }, { type: 'tick', ms: 599 }, { type: 'send' }]).outcome, 'short');
  assert.strictEqual(run([{ type: 'start' }, { type: 'tick', ms: 600 }, { type: 'send' }]).outcome, 'send');
});
test('5 minute cap auto-pauses and cannot resume', () => {
  let s = run([{ type: 'start' }, { type: 'tick', ms: R.MAX_MS + 500 }]);
  assert.strictEqual(s.phase, 'paused'); assert.strictEqual(s.capped, true); assert.strictEqual(s.ms, R.MAX_MS);
  assert.strictEqual(R.reduce(s, { type: 'resume' }).phase, 'paused');
  assert.strictEqual(R.reduce(s, { type: 'send' }).outcome, 'send');
});
test('invalid transitions are ignored; time never goes backwards', () => {
  assert.strictEqual(R.reduce(R.create(), { type: 'pause' }).phase, 'idle');
  assert.strictEqual(R.reduce(R.create(), { type: 'send' }).outcome, null);
  let s = run([{ type: 'start' }, { type: 'tick', ms: 3000 }, { type: 'tick', ms: 1000 }]);
  assert.strictEqual(s.ms, 3000);
  assert.strictEqual(R.reduce(s, { type: 'start' }), s);
});
test('format and mime pick', () => {
  assert.strictEqual(R.format(65000), '1:05');
  assert.strictEqual(R.pickMime((m) => m === 'audio/webm'), 'audio/webm');
  assert.strictEqual(R.pickMime(() => false), '');
});
