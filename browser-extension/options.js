const DEFAULT_BASE = 'https://ubuntu-vps-godsmustb.tail7451cd.ts.net:8410';
const $ = (id) => document.getElementById(id);
chrome.storage.sync.get('baseUrl').then(({ baseUrl }) => { $('base').value = baseUrl || DEFAULT_BASE; });
$('save').addEventListener('click', async () => {
  let v = $('base').value.trim().replace(/\/+$/, '');
  try { const u = new URL(v); if (!/^https?:$/.test(u.protocol)) throw 0; v = u.origin; } catch (e) { $('msg').textContent = 'That is not a valid http(s) address.'; return; }
  await chrome.storage.sync.set({ baseUrl: v });
  await chrome.storage.session.remove('token');
  $('msg').textContent = 'Saved. Open Life OS once so Amber can pick up your sign-in.';
});
$('reset').addEventListener('click', async () => { await chrome.storage.sync.remove('baseUrl'); await chrome.storage.session.remove('token'); $('base').value = DEFAULT_BASE; $('msg').textContent = 'Reset.'; });
