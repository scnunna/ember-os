/* Amber Guide: builds the page outline from a DOM (or a fake DOM in tests).
   Needs only: doc.querySelectorAll, el.getBoundingClientRect/getAttribute/setAttribute, win.getComputedStyle/innerWidth/innerHeight. */
(function (root) {
  'use strict';

  const SELECTOR = [
    'a[href]', 'button', 'input:not([type=hidden])', 'select', 'textarea', 'summary', 'h1', 'h2', 'h3',
    '[role=button]', '[role=link]', '[role=checkbox]', '[role=radio]', '[role=tab]', '[role=menuitem]', '[role=switch]',
    '[role=option]', '[role=combobox]', '[role=textbox]', '[contenteditable=true]', '[onclick]', '[tabindex]:not([tabindex="-1"])',
  ].join(',');
  const MAX = 250;
  const TEXT_MAX = 80;

  function clip(s, n) {
    s = String(s == null ? '' : s).replace(/\s+/g, ' ').trim();
    return s.length > n ? s.slice(0, n - 1) + '…' : s;
  }
  function a(el, n) { const v = el.getAttribute ? el.getAttribute(n) : null; return v == null ? '' : v; }

  function roleOf(el, tag, type) {
    const r = a(el, 'role');
    if (r) return r;
    if (/^h[1-6]$/.test(tag)) return 'heading';
    if (tag === 'a') return 'link';
    if (tag === 'button' || tag === 'summary') return 'button';
    if (tag === 'select') return 'combobox';
    if (tag === 'textarea') return 'textbox';
    if (tag === 'input') {
      if (['button', 'submit', 'reset', 'image'].includes(type)) return 'button';
      if (type === 'checkbox' || type === 'radio') return type;
      return 'textbox';
    }
    return '';
  }

  function nameOf(el, tag, type) {
    const parts = [a(el, 'aria-label')];
    if (!parts[0] && el.labels && el.labels.length) parts.push(Array.prototype.map.call(el.labels, (l) => l.textContent || '').join(' '));
    if (tag === 'input' && ['button', 'submit', 'reset'].includes(type)) parts.push(a(el, 'value'));
    parts.push(a(el, 'alt'), a(el, 'placeholder'), a(el, 'title'), a(el, 'name'));
    return clip(parts.find((p) => p && String(p).trim()) || '', TEXT_MAX);
  }

  function isVisible(el, win, rect) {
    if (!rect || rect.width <= 0 || rect.height <= 0) return false;
    if (el.hidden) return false;
    if (a(el, 'aria-hidden') === 'true') return false;
    const cs = win.getComputedStyle(el);
    if (!cs) return true;
    if (cs.display === 'none' || cs.visibility === 'hidden' || cs.visibility === 'collapse') return false;
    if (parseFloat(cs.opacity) === 0) return false;
    return true;
  }

  function buildOutline(doc, win, opts) {
    const max = (opts && opts.max) || MAX;
    const els = Array.prototype.slice.call(doc.querySelectorAll(SELECTOR));
    let next = 1;
    els.forEach((el) => {
      const m = /^e(\d+)$/.exec(a(el, 'data-amber-ref'));
      if (m) next = Math.max(next, Number(m[1]) + 1);
    });
    const items = [];
    for (const el of els) {
      if (el.id === 'amber-guide-overlay') continue;
      const rect = el.getBoundingClientRect();
      if (!isVisible(el, win, rect)) continue;
      const tag = String(el.tagName || '').toLowerCase();
      const type = a(el, 'type').toLowerCase();
      let ref = a(el, 'data-amber-ref');
      if (!/^e\d+$/.test(ref)) { ref = 'e' + next++; el.setAttribute('data-amber-ref', ref); }
      const isField = tag === 'input' || tag === 'textarea' || tag === 'select';
      const inView = rect.bottom > 0 && rect.right > 0 && rect.top < win.innerHeight && rect.left < win.innerWidth;
      items.push({
        _in: inView,
        ref, tag, role: roleOf(el, tag, type), name: nameOf(el, tag, type),
        // never include field values: only visible label text of non-fields
        text: isField ? '' : clip(el.innerText != null ? el.innerText : el.textContent, TEXT_MAX),
        type,
        x: Math.round(rect.left), y: Math.round(rect.top), w: Math.round(rect.width), h: Math.round(rect.height),
      });
    }
    items.sort((p, q) => (q._in ? 1 : 0) - (p._in ? 1 : 0));
    return items.slice(0, max).map(({ _in, ...rest }) => rest);
  }

  const api = { buildOutline, clip, SELECTOR, MAX };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.AmberOutline = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
