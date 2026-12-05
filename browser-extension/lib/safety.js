/* Amber Guide: pure safety rules. No DOM access beyond reading attributes of el-like objects. */
(function (root) {
  'use strict';

  const SENSITIVE_TEXT = /(card|cvv|cvc|iban|routing|passport|password|passwd|(^|[^a-z])(ssn|sin|otp)([^a-z]|$))/i;
  const SENSITIVE_AC = /(^|\s)(cc-[a-z-]+|one-time-code|current-password|new-password)(\s|$)/i;
  const DESTRUCTIVE = /\b(delete|remove|erase|discard|empty (the )?trash|close (my |the |your )?account|unsubscribe|cancel (my |the |your )?subscription|reset|wipe|drop|deactivate|destroy|purge|terminate)\b/i;
  const CAPTCHA = /(captcha|hcaptcha|turnstile|g-recaptcha|px-captcha)/i;
  const ROBOT_TEXT = /(not a robot|verify (that )?you('| a)re human|captcha)/i;

  const BLOCKED_HOSTS = [
    /(^|\.)paypal\.[a-z.]+$/, /(^|\.)stripe\.com$/, /(^|\.)checkout\./, /^pay\./, /(^|\.)venmo\.com$/,
    /(^|\.)(binance|coinbase|kraken|bybit|okx|kucoin|bitfinex|bitstamp|gemini|crypto|bitget|gate|htx)\.[a-z.]+$/,
    /(^|[.-])(bank|banking|netbank|onlinebanking|ebanking)([.-]|$)/,
    /(^|\.)(chase|wellsfargo|bankofamerica|citi|capitalone|usbank|hsbc|rbc|td|bmo|cibc|scotiabank|tdbank|schwab|fidelity|wise|revolut)\.[a-z.]+$/,
    /^(chromewebstore|chrome)\.google\.com$/, /^microsoftedge\.microsoft\.com$/,
  ];
  const BLOCKED_PATH = /(^|[\/\-_.])(checkout|payment|payments|pay|billing|banking|cashier|purchase)([\/\-_.?#]|$)/i;

  function attr(el, name) {
    if (!el) return '';
    let v;
    if (typeof el.getAttribute === 'function') v = el.getAttribute(name);
    if (v == null || v === '') v = el[name];
    if (v == null) {
      const camel = name.replace(/-([a-z])/g, (_, c) => c.toUpperCase());
      v = el[camel];
    }
    return v == null ? '' : String(v);
  }

  function labelText(el) {
    if (!el) return '';
    if (typeof el.label === 'string') return el.label;
    if (el.labels && el.labels.length) return Array.prototype.map.call(el.labels, (l) => l.textContent || '').join(' ');
    return '';
  }

  function isSensitiveField(el) {
    if (!el) return false;
    const type = attr(el, 'type').toLowerCase();
    if (type === 'password') return true;
    if (SENSITIVE_AC.test(attr(el, 'autocomplete'))) return true;
    const blob = [attr(el, 'name'), attr(el, 'id'), attr(el, 'placeholder'), attr(el, 'aria-label'), labelText(el), el.accessibleName || '']
      .join(' ');
    return SENSITIVE_TEXT.test(blob);
  }

  function isDestructive(step, el) {
    if (step && step.destructive === true) return true;
    const blob = [step && step.text, el && (el.name || attr(el, 'aria-label')), el && (el.text || el.innerText || el.textContent), el && attr(el, 'value')].join(' ');
    return DESTRUCTIVE.test(blob);
  }

  function isBlockedUrl(url) {
    return urlRefusal(url) !== null;
  }

  function urlRefusal(url) {
    let u;
    try { u = new URL(url); } catch (e) { return 'I cannot read this page address.'; }
    if (u.protocol !== 'http:' && u.protocol !== 'https:') return 'I do not work on browser or system pages.';
    const host = u.hostname.toLowerCase();
    if (BLOCKED_HOSTS.some((re) => re.test(host)) || BLOCKED_PATH.test(u.pathname)) {
      return 'This looks like a payment, banking or crypto page. I stay out of those: you do this part yourself.';
    }
    return null;
  }

  function isCaptchaLike(el) {
    if (!el) return false;
    const blob = [attr(el, 'src'), attr(el, 'class'), attr(el, 'className'), attr(el, 'id'), attr(el, 'title'), attr(el, 'data-sitekey'), attr(el, 'name')].join(' ');
    return CAPTCHA.test(blob);
  }

  function inCaptcha(el) {
    let n = el;
    for (let i = 0; n && i < 8; i++) {
      if (isCaptchaLike(n)) return true;
      n = n.parentElement;
    }
    return false;
  }

  function isTypeable(el) {
    const tag = String(el.tag || el.tagName || '').toLowerCase();
    const type = attr(el, 'type').toLowerCase();
    if (tag === 'textarea') return true;
    if (tag === 'input') return !['button', 'submit', 'checkbox', 'radio', 'file', 'image', 'reset', 'hidden', 'range', 'color'].includes(type);
    return attr(el, 'contenteditable') === 'true';
  }

  /**
   * Central decision. a = { action, el, step, url, approvals, value }
   * returns { ok, code, reason, required }
   */
  function checkAction(a) {
    const action = a.action;
    const step = a.step || {};
    const d = a.desc || a.el;
    const required = isDestructive(step, d) ? 2 : 1;
    const fail = (code, reason) => ({ ok: false, code, reason, required });
    if (!['click', 'type', 'scroll', 'open_url'].includes(action)) return fail('bad_action', 'This step is for you to read: there is nothing for me to do.');
    const ur = urlRefusal(a.url);
    if (ur) return fail('blocked_url', ur);
    if (action === 'open_url') {
      const target = String(a.value || '');
      const tr = urlRefusal(target);
      if (tr) return fail('blocked_url', tr);
    } else {
      if (!a.el) return fail('no_element', 'I cannot find that element any more. Ask me to look at the tab again.');
      if (inCaptcha(a.el) || ROBOT_TEXT.test(String(step.text || '') + ' ' + String((d && (d.name || d.text)) || ''))) {
        return fail('captcha', 'That is a CAPTCHA. I never solve those: you do it yourself.');
      }
      if (action === 'type') {
        if (isSensitiveField(a.el)) return fail('sensitive', 'You type this one yourself.');
        if (!isTypeable(a.el)) return fail('not_typeable', 'That is not a text box I can type into.');
        if (typeof a.value !== 'string' || a.value.length > 2000) return fail('bad_value', 'I have no valid text to type.');
      }
    }
    if ((a.approvals || 0) < required) return { ok: false, code: 'needs_approval', reason: 'Needs your approval.', required };
    return { ok: true, code: 'ok', reason: '', required };
  }

  const api = { isSensitiveField, isDestructive, isBlockedUrl, urlRefusal, isCaptchaLike, inCaptcha, isTypeable, checkAction };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.AmberSafety = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
