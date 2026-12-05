const test = require('node:test');
const assert = require('node:assert');
const S = require('../lib/safety.js');

test('password field is sensitive and typing is refused', () => {
  const pw = { tag: 'input', type: 'password', name: 'x' };
  assert.ok(S.isSensitiveField(pw));
  const v = S.checkAction({ action: 'type', el: pw, step: { text: 'Type it' }, url: 'https://example.com/login', approvals: 2, value: 'hunter2' });
  assert.strictEqual(v.ok, false);
  assert.strictEqual(v.code, 'sensitive');
  assert.match(v.reason, /You type this one yourself/);
});

test('card / otp / ssn style fields are sensitive', () => {
  assert.ok(S.isSensitiveField({ tag: 'input', type: 'text', autocomplete: 'cc-number' }));
  assert.ok(S.isSensitiveField({ tag: 'input', type: 'text', autocomplete: 'one-time-code' }));
  assert.ok(S.isSensitiveField({ tag: 'input', type: 'text', name: 'cardNumber' }));
  assert.ok(S.isSensitiveField({ tag: 'input', type: 'text', id: 'cvv' }));
  assert.ok(S.isSensitiveField({ tag: 'input', type: 'text', placeholder: 'IBAN' }));
  assert.ok(S.isSensitiveField({ tag: 'input', type: 'text', label: 'Social Security (SSN)' }));
  assert.ok(S.isSensitiveField({ tag: 'input', type: 'text', name: 'user_sin' }));
  assert.strictEqual(S.isSensitiveField({ tag: 'input', type: 'text', name: 'single_line', placeholder: 'First name' }), false);
  const v = S.checkAction({ action: 'type', el: { tag: 'input', type: 'text', autocomplete: 'cc-number' }, step: {}, url: 'https://example.com/', approvals: 1, value: '4111' });
  assert.strictEqual(v.code, 'sensitive');
});

test('destructive words and explicit flag', () => {
  assert.ok(S.isDestructive({ text: 'Click Delete account' }, { name: 'Delete account' }));
  assert.ok(S.isDestructive({ text: 'Click it' }, { text: 'Empty trash' }));
  assert.ok(S.isDestructive({ text: 'Click it', destructive: true }, { name: 'Go' }));
  assert.ok(S.isDestructive({ text: 'Unsubscribe me' }, null));
  assert.strictEqual(S.isDestructive({ text: 'Click Save' }, { name: 'Save' }), false);
});

test('blocked urls: payment, banking, crypto, browser pages', () => {
  assert.ok(S.isBlockedUrl('https://shop.example.com/checkout/step2'));
  assert.ok(S.isBlockedUrl('https://www.paypal.com/myaccount'));
  assert.ok(S.isBlockedUrl('https://www.binance.com/en/trade'));
  assert.ok(S.isBlockedUrl('https://online.bank.example.com/'));
  assert.ok(S.isBlockedUrl('chrome://extensions'));
  assert.strictEqual(S.isBlockedUrl('https://example.com/docs/payload'), false);
  assert.strictEqual(S.isBlockedUrl('http://127.0.0.1:8080/test.html'), false);
  const v = S.checkAction({ action: 'click', el: { tag: 'button', name: 'Pay' }, step: {}, url: 'https://shop.example.com/checkout', approvals: 1 });
  assert.strictEqual(v.code, 'blocked_url');
});

test('CAPTCHA refused (self and ancestor)', () => {
  assert.ok(S.isCaptchaLike({ tag: 'iframe', src: 'https://www.google.com/recaptcha/api2/anchor' }));
  const inner = { tag: 'div', parentElement: { tag: 'div', className: 'g-recaptcha' } };
  assert.ok(S.inCaptcha(inner));
  const v = S.checkAction({ action: 'click', el: inner, step: { text: 'tick the box' }, url: 'https://example.com/', approvals: 1 });
  assert.strictEqual(v.code, 'captcha');
  const v2 = S.checkAction({ action: 'click', el: { tag: 'div', name: "I'm not a robot" }, step: {}, url: 'https://example.com/', approvals: 1 });
  assert.strictEqual(v2.code, 'captcha');
});

test('checkAction approval counts: click needs 1, delete needs 2', () => {
  const save = { tag: 'button', name: 'Save', text: 'Save' };
  assert.strictEqual(S.checkAction({ action: 'click', el: save, step: { text: 'Click Save' }, url: 'https://example.com/', approvals: 0 }).code, 'needs_approval');
  assert.ok(S.checkAction({ action: 'click', el: save, step: { text: 'Click Save' }, url: 'https://example.com/', approvals: 1 }).ok);
  const del = { tag: 'button', name: 'Delete account', text: 'Delete account' };
  const one = S.checkAction({ action: 'click', el: del, step: { text: 'Click Delete' }, url: 'https://example.com/', approvals: 1 });
  assert.strictEqual(one.ok, false); assert.strictEqual(one.required, 2);
  assert.ok(S.checkAction({ action: 'click', el: del, step: { text: 'Click Delete' }, url: 'https://example.com/', approvals: 2 }).ok);
});

test('action none is never executable', () => {
  assert.strictEqual(S.checkAction({ action: 'none', el: {}, step: {}, url: 'https://example.com/', approvals: 2 }).code, 'bad_action');
});
