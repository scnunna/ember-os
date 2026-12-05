/* Amber Guide: injected into the current tab (isolated world) on demand. Needs lib/safety.js + lib/outline.js loaded first. */
(function () {
  'use strict';
  const S = globalThis.AmberSafety;
  const O = globalThis.AmberOutline;
  const OVERLAY = 'amber-guide-overlay';
  let current = null; // {el, box}
  let listenerOn = false;

  function find(ref) {
    if (!/^e\d+$/.test(String(ref || ''))) return null;
    return document.querySelector('[data-amber-ref="' + ref + '"]');
  }

  function describe(el) {
    const tag = el.tagName.toLowerCase();
    const outline = O.buildOutline({ querySelectorAll: () => [el] }, window, { max: 1 });
    const o = outline[0] || {};
    return { tag, type: (el.getAttribute('type') || '').toLowerCase(), role: o.role || '', name: o.name || '', text: o.text || '' };
  }

  function clearHighlight() {
    const old = document.getElementById(OVERLAY);
    if (old) old.remove();
    current = null;
  }

  function place() {
    if (!current) return;
    const r = current.el.getBoundingClientRect();
    const s = current.box.style;
    s.left = Math.max(0, r.left - 4) + 'px';
    s.top = Math.max(0, r.top - 4) + 'px';
    s.width = r.width + 8 + 'px';
    s.height = r.height + 8 + 'px';
  }

  function highlight(ref, label) {
    clearHighlight();
    const el = find(ref);
    if (!el) return { ok: false, reason: 'I cannot find that element any more. Ask me to look at the tab again.' };
    el.scrollIntoView({ block: 'center', inline: 'center', behavior: 'instant' });
    const box = document.createElement('div');
    box.id = OVERLAY;
    box.setAttribute('data-amber-ref-target', ref);
    box.style.cssText = 'position:fixed;z-index:2147483647;pointer-events:none;box-sizing:border-box;border:3px solid #ffb300;border-radius:8px;background:rgba(255,179,0,.12);';
    if (label) {
      const tag = document.createElement('div');
      tag.textContent = label;
      tag.style.cssText = 'position:absolute;left:0;top:-26px;background:#ffb300;color:#1b1200;font:600 12px system-ui,sans-serif;padding:3px 8px;border-radius:6px;white-space:nowrap;';
      box.appendChild(tag);
    }
    document.documentElement.appendChild(box);
    try {
      box.animate([{ boxShadow: '0 0 0 0 rgba(255,179,0,.8)' }, { boxShadow: '0 0 0 14px rgba(255,179,0,0)' }], { duration: 1100, iterations: Infinity });
    } catch (e) { /* animation optional */ }
    current = { el, box };
    place();
    if (!listenerOn) {
      listenerOn = true;
      window.addEventListener('scroll', place, true);
      window.addEventListener('resize', place);
    }
    return { ok: true };
  }

  function inspect(ref, step) {
    const el = find(ref);
    if (!el) return { found: false, url: location.href };
    const d = describe(el);
    return {
      found: true, url: location.href, desc: d,
      sensitive: S.isSensitiveField(el), captcha: S.inCaptcha(el), destructive: S.isDestructive(step || {}, d),
    };
  }

  function setValue(el, value) {
    const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    if (el.isContentEditable && el.tagName !== 'INPUT' && el.tagName !== 'TEXTAREA') { el.textContent = value; }
    else { Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, value); }
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  }

  // payload: {step, approvals}
  function act(payload) {
    const step = payload.step || {};
    const el = step.ref ? find(step.ref) : null;
    const d = el ? describe(el) : null;
    const verdict = S.checkAction({
      action: step.action, el,
      step, desc: d, url: location.href, approvals: payload.approvals || 0, value: step.value,
    });
    if (!verdict.ok) return verdict;
    clearHighlight();
    if (step.action === 'click') { el.scrollIntoView({ block: 'center', behavior: 'instant' }); el.click(); }
    else if (step.action === 'type') { el.focus(); setValue(el, step.value); }
    else if (step.action === 'scroll') {
      if (el) el.scrollIntoView({ block: 'center', behavior: 'smooth' }); else window.scrollBy({ top: Math.round(innerHeight * 0.8), behavior: 'smooth' });
    }
    return { ok: true, code: 'ok', reason: '' };
  }

  globalThis.AmberPage = {
    outline: () => O.buildOutline(document, window),
    meta: () => ({ url: location.href, title: document.title }),
    highlight, clearHighlight, inspect, act,
  };
})();
