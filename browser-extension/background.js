/* Amber Guide service worker: token store, tab capture, API call, injected page scripts. */
importScripts('lib/safety.js', 'lib/outline.js');

const DEFAULT_BASE = 'https://ubuntu-vps-godsmustb.tail7451cd.ts.net:8410';
const LIBS = ['lib/safety.js', 'lib/outline.js', 'content/page-actions.js'];
let lastWebTabId = null;

async function getBase() {
  const { baseUrl } = await chrome.storage.sync.get('baseUrl');
  return String(baseUrl || DEFAULT_BASE).replace(/\/+$/, '');
}
function originPattern(base) {
  const u = new URL(base);
  return `${u.protocol}//${u.hostname}/*`; // match patterns ignore ports
}

async function registerAuthScript() {
  try {
    const base = await getBase();
    const matches = [originPattern(base)];
    try { await chrome.scripting.unregisterContentScripts({ ids: ['lifeos-auth'] }); } catch (e) { /* none yet */ }
    await chrome.scripting.registerContentScripts([{ id: 'lifeos-auth', matches, js: ['content/lifeos-auth.js'], runAt: 'document_idle', persistAcrossSessions: true }]);
  } catch (e) { console.warn('Amber Guide: auth script registration failed', e && e.message); }
}
chrome.runtime.onInstalled.addListener(() => { registerAuthScript(); chrome.sidePanel.setPanelBehavior({ openPanelOnActionClick: true }).catch(() => {}); });
chrome.runtime.onStartup.addListener(registerAuthScript);
chrome.storage.onChanged.addListener((c, area) => { if (area === 'sync' && c.baseUrl) registerAuthScript(); });

// Track the last normal web tab (the side panel itself is not a tab in the real UI, but is one in tests).
chrome.tabs.onActivated.addListener(async ({ tabId }) => { try { const t = await chrome.tabs.get(tabId); if (/^https?:/.test(t.url || '')) lastWebTabId = tabId; } catch (e) {} });
chrome.tabs.onUpdated.addListener((tabId, info, t) => { if (t.active && /^https?:/.test(t.url || '')) lastWebTabId = tabId; });

async function getToken() {
  const { token } = await chrome.storage.session.get('token');
  if (!token || !token.access_token) return null;
  if (token.expires_at && token.expires_at * 1000 < Date.now() + 15000) return null;
  return token;
}

async function injectIntoLifeOsTabs() {
  try {
    const base = await getBase();
    const tabs = await chrome.tabs.query({ url: originPattern(base) });
    for (const t of tabs) {
      if (new URL(t.url).origin !== new URL(base).origin) continue;
      await chrome.scripting.executeScript({ target: { tabId: t.id }, files: ['content/lifeos-auth.js'] }).catch(() => {});
    }
  } catch (e) {}
}

async function status() {
  let token = await getToken();
  if (!token) { await injectIntoLifeOsTabs(); await new Promise((r) => setTimeout(r, 400)); token = await getToken(); }
  return { signedIn: !!token, base: await getBase() };
}

async function targetTab() {
  const [active] = await chrome.tabs.query({ active: true, currentWindow: true });
  if (active && /^https?:/.test(active.url || '')) return active;
  if (active && !/^chrome-extension:/.test(active.url || '')) return active; // chrome:// etc: refused later
  if (lastWebTabId != null) { try { return await chrome.tabs.get(lastWebTabId); } catch (e) {} }
  return active || null;
}

async function inject(tabId) {
  await chrome.scripting.executeScript({ target: { tabId }, files: LIBS });
}
async function runInPage(tabId, fn, args) {
  const [r] = await chrome.scripting.executeScript({ target: { tabId }, func: fn, args: args || [] });
  return r && r.result;
}

function blobToBase64(blob) {
  return blob.arrayBuffer().then((buf) => {
    const bytes = new Uint8Array(buf); let s = '';
    for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    return btoa(s);
  });
}
async function screenshot(tab) {
  try {
    const [active] = await chrome.tabs.query({ active: true, windowId: tab.windowId });
    if (!active || active.id !== tab.id) return undefined; // only capture when the target tab is what the owner sees
    const dataUrl = await chrome.tabs.captureVisibleTab(tab.windowId, { format: 'jpeg', quality: 60 });
    const bmp = await createImageBitmap(await (await fetch(dataUrl)).blob());
    const scale = Math.min(1, 1280 / bmp.width);
    const c = new OffscreenCanvas(Math.round(bmp.width * scale), Math.round(bmp.height * scale));
    c.getContext('2d').drawImage(bmp, 0, 0, c.width, c.height);
    for (const q of [0.6, 0.45, 0.3]) {
      const b64 = await blobToBase64(await c.convertToBlob({ type: 'image/jpeg', quality: q }));
      if (b64.length <= 1.5 * 1024 * 1024) return b64;
    }
  } catch (e) { /* screenshot is best effort */ }
  return undefined;
}

async function ask({ question, history, withScreenshot }) {
  const token = await getToken();
  if (!token) return { error: { code: 'signin', message: 'Open Life OS and sign in, then come back.' } };
  const tab = await targetTab();
  if (!tab) return { error: { code: 'no_tab', message: 'I cannot find a tab to look at.' } };
  const refusal = self.AmberSafety.urlRefusal(tab.url || '');
  if (refusal) return { error: { code: 'blocked', message: refusal } };
  const q = String(question || '').trim().slice(0, 2000) || 'What am I looking at, and what should I do next?';
  await inject(tab.id);
  const page = await runInPage(tab.id, () => globalThis.AmberPage.meta());
  const outline = await runInPage(tab.id, () => globalThis.AmberPage.outline());
  const body = { question: q, page, outline };
  if (withScreenshot !== false) { const s = await screenshot(tab); if (s) body.screenshot = s; }
  if (Array.isArray(history) && history.length) body.history = history.slice(-4).map((h) => ({ q: String(h.q).slice(0, 2000), a: String(h.a).slice(0, 2000) }));
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 90000);
  try {
    const res = await fetch((await getBase()) + '/api/amber/guide', {
      method: 'POST', signal: ctrl.signal,
      headers: { 'Authorization': 'Bearer ' + token.access_token, 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    let json = null; try { json = await res.json(); } catch (e) {}
    if (res.status === 401) { await chrome.storage.session.remove('token'); return { error: { code: 'signin', message: 'Sign in to Life OS again, then come back.' } }; }
    if (res.status === 429) return { error: { code: 'cap', message: (json && json.error && json.error.message) || 'Daily limit reached. Try again tomorrow.' } };
    if (!res.ok) return { error: { code: 'server', message: (json && json.error && json.error.message) || `Server error (${res.status}).` } };
    return { tabId: tab.id, url: tab.url, result: json };
  } catch (e) {
    return { error: { code: 'network', message: e.name === 'AbortError' ? 'Amber took too long to answer.' : 'I could not reach Life OS. Is the tailnet on?' } };
  } finally { clearTimeout(timer); }
}

async function withTab(msg, fn) {
  const tab = msg.tabId != null ? await chrome.tabs.get(msg.tabId).catch(() => null) : await targetTab();
  if (!tab) return { ok: false, reason: 'I cannot find that tab.' };
  if (msg.url && tab.url !== msg.url) return { ok: false, reason: 'The page changed. Ask me to look again.' };
  const refusal = self.AmberSafety.urlRefusal(tab.url || '');
  if (refusal) return { ok: false, reason: refusal };
  await inject(tab.id);
  return fn(tab);
}

async function transcribe({ b64, mime }) {
  const token = await getToken();
  if (!token) return { error: { code: 'signin', message: 'Open Life OS and sign in, then come back.' } };
  const bin = atob(String(b64 || '')); const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 190000);
  try {
    const res = await fetch((await getBase()) + '/api/transcribe', {
      method: 'POST', signal: ctrl.signal,
      headers: { 'Authorization': 'Bearer ' + token.access_token, 'Content-Type': mime || 'audio/webm' },
      body: bytes,
    });
    let json = null; try { json = await res.json(); } catch (e) {}
    if (res.status === 401) { await chrome.storage.session.remove('token'); return { error: { code: 'signin', message: 'Sign in to Life OS again, then come back.' } }; }
    if (!res.ok) return { error: { code: 'server', message: (json && (json.message || (json.error && json.error.message))) || `Could not transcribe (${res.status}).` } };
    return { text: String((json && json.text) || '').trim() };
  } catch (e) {
    return { error: { code: 'network', message: e.name === 'AbortError' ? 'Transcription took too long.' : 'I could not reach Life OS. Is the tailnet on?' } };
  } finally { clearTimeout(timer); }
}

const handlers = {
  transcribe: (m) => transcribe(m),
  openMicPermission: async () => { await chrome.tabs.create({ url: chrome.runtime.getURL('permission.html') }); return { ok: true }; },
  status: () => status(),
  openLifeOs: async () => { await chrome.tabs.create({ url: await getBase() }); return { ok: true }; },
  ask: (m) => ask(m),
  show: (m) => withTab(m, (tab) => runInPage(tab.id, (ref, label) => globalThis.AmberPage.highlight(ref, label), [m.ref, m.label || ''])),
  clear: (m) => withTab(m, (tab) => runInPage(tab.id, () => { globalThis.AmberPage.clearHighlight(); return { ok: true }; })),
  inspect: (m) => withTab(m, async (tab) => ({ tabId: tab.id, ...(await runInPage(tab.id, (ref, step) => globalThis.AmberPage.inspect(ref, step), [m.ref, m.step])) })),
  act: (m) => withTab(m, async (tab) => {
    const step = m.step || {};
    if (step.action === 'open_url') {
      const v = self.AmberSafety.checkAction({ action: 'open_url', step, url: tab.url, value: step.value, approvals: m.approvals });
      if (!v.ok) return v;
      await chrome.tabs.update(tab.id, { url: step.value });
      return v;
    }
    return runInPage(tab.id, (p) => globalThis.AmberPage.act(p), [{ step, approvals: m.approvals }]);
  }),
};

chrome.runtime.onMessage.addListener((msg, sender, send) => {
  if (msg && msg.type === 'amber-token') {
    // only trust tokens from the configured Life OS origin
    getBase().then((base) => {
      if (sender.tab && sender.url && new URL(sender.url).origin === new URL(base).origin && msg.access_token) {
        return chrome.storage.session.set({ token: { access_token: msg.access_token, expires_at: msg.expires_at || 0 } });
      }
    });
    return false;
  }
  if (msg && handlers[msg.type] && sender.id === chrome.runtime.id && String(sender.url || '').startsWith(chrome.runtime.getURL(''))) {
    handlers[msg.type](msg).then(send, (e) => send({ ok: false, error: { code: 'internal', message: String(e && e.message || e) } }));
    return true;
  }
  return false;
});
