// Tiny fake DOM for the pure outline tests.
function el(tag, attrs = {}, o = {}) {
  const a = { ...attrs };
  return {
    tagName: tag.toUpperCase(), id: a.id || '', hidden: !!o.hidden, innerText: o.text || '', labels: o.labels || null,
    style: o.style || {},
    getAttribute: (k) => (k in a ? a[k] : null),
    setAttribute: (k, v) => { a[k] = String(v); },
    hasAttribute: (k) => k in a,
    getBoundingClientRect() { const r = o.rect || { left: 10, top: 10, width: 100, height: 30 }; return { ...r, right: r.left + r.width, bottom: r.top + r.height }; },
  };
}
function fakeDoc(els) { return { querySelectorAll: () => els }; }
function fakeWin(styleFor = () => ({})) {
  return { innerWidth: 1000, innerHeight: 800, getComputedStyle: (e) => ({ display: 'block', visibility: 'visible', opacity: '1', ...styleFor(e) }) };
}
module.exports = { el, fakeDoc, fakeWin };
