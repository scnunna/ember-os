/* Runs only on the configured Life OS origin (registered dynamically by background.js).
   Reads the Supabase session from localStorage and hands it to the service worker. Never logs the token. */
(function () {
  'use strict';
  function read() {
    try {
      for (let i = 0; i < localStorage.length; i++) {
        const k = localStorage.key(i);
        if (!/^sb-.*-auth-token$/.test(k)) continue;
        const v = JSON.parse(localStorage.getItem(k));
        const s = v && v.access_token ? v : v && v.currentSession;
        if (s && s.access_token) return { access_token: s.access_token, expires_at: Number(s.expires_at) || 0 };
      }
    } catch (e) { /* ignore */ }
    return null;
  }
  function send() {
    const t = read();
    if (t) chrome.runtime.sendMessage({ type: 'amber-token', origin: location.origin, access_token: t.access_token, expires_at: t.expires_at }).catch(() => {});
  }
  send();
  window.addEventListener('storage', send);
  setInterval(send, 60000);
})();
