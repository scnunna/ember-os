/* Playwright E2E: loads the unpacked extension in Chromium, mocks the Life OS server locally.
   Run: node tests/e2e.js   (uses Playwright from the LifeOS-Agency/lifeos checkout) */
const path = require('path'), http = require('http'), os = require('os'), fs = require('fs'), assert = require('assert');
const PW = process.env.PLAYWRIGHT_DIR || 'C:/Users/scnun/Projects/_monorepos/LifeOS-Agency/lifeos/node_modules/playwright';
const { chromium } = require(PW);
const EXT = path.resolve(__dirname, '..');

const TEST_PAGE = `<!doctype html><title>Test page</title><body style="font:16px sans-serif">
<h1>Settings</h1>
<label>Password <input id="pw" type="password"></label>
<button id="save" onclick="window.saved=(window.saved||0)+1">Save</button>
<button id="del" onclick="window.deleted=(window.deleted||0)+1">Delete account</button>`;
const LIFEOS_PAGE = `<!doctype html><title>Life OS</title><body>Life OS
<script>localStorage.setItem('sb-abcdef-auth-token', JSON.stringify({access_token:'test-token-123', expires_at: Math.floor(Date.now()/1000)+3600}));</script>`;

const requests = [];
const tr = [];
const server = http.createServer((req, res) => {
  if (req.url === '/test.html') { res.setHeader('content-type', 'text/html'); return res.end(TEST_PAGE); }
  if (req.url === '/lifeos.html') { res.setHeader('content-type', 'text/html'); return res.end(LIFEOS_PAGE); }
  if (req.url === '/api/amber/guide' && req.method === 'POST') {
    let b = ''; req.on('data', (c) => (b += c)); req.on('end', () => {
      const body = JSON.parse(b); requests.push({ auth: req.headers.authorization, body });
      const ref = (re) => (body.outline.find((o) => re.test((o.name + ' ' + o.text).trim())) || {}).ref;
      res.setHeader('content-type', 'application/json');
      res.end(JSON.stringify({ say: 'Here is what to do.', done: false, steps: [
        { n: 1, text: 'Click Save', ref: ref(/^Save/), action: 'click', destructive: false },
        { n: 2, text: 'Click Delete account', ref: ref(/Delete account/), action: 'click', destructive: false },
        { n: 3, text: 'Type your password', ref: ref(/Password/i), action: 'type', value: 'hunter2', destructive: false },
      ] }));
    });
    return;
  }
  if (req.url === '/api/transcribe' && req.method === 'POST') {
    const chunks = []; req.on('data', (c) => chunks.push(c)); req.on('end', () => {
      tr.push({ auth: req.headers.authorization, type: req.headers['content-type'], bytes: Buffer.concat(chunks).length });
      res.setHeader('content-type', 'application/json'); res.end(JSON.stringify({ text: 'where do I save this', language: 'en', seconds: 1.5 }));
    }); return;
  }
  res.statusCode = 404; res.end('no');
});

let passed = 0;
function ok(cond, name) { assert.ok(cond, name); passed++; console.log('  ok -', name); }

(async () => {
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const port = server.address().port;
  const base = `http://127.0.0.1:${port}`;
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'amber-e2e-'));
  const ctx = await chromium.launchPersistentContext(profile, {
    channel: 'chromium', headless: true,
    args: [`--disable-extensions-except=${EXT}`, `--load-extension=${EXT}`, '--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream'],
  });
  try {
    let sw = ctx.serviceWorkers()[0] || await ctx.waitForEvent('serviceworker', { timeout: 20000 });
    const id = new URL(sw.url()).host;
    const opts = await ctx.newPage();
    await opts.goto(`chrome-extension://${id}/options.html`);
    await opts.evaluate((b) => chrome.storage.sync.set({ baseUrl: b }), base);
    await opts.waitForTimeout(800);

    const life = await ctx.newPage();
    await life.goto(`${base}/lifeos.html`);
    for (let i = 0; i < 30; i++) { if (await sw.evaluate(() => chrome.storage.session.get('token').then((r) => !!r.token))) break; await life.waitForTimeout(300); }
    ok(await sw.evaluate(() => chrome.storage.session.get('token').then((r) => !!r.token)), 'auth content script stored the token');

    const page = await ctx.newPage();
    await page.goto(`http://localhost:${port}/test.html`);
    const panel = await ctx.newPage();
    await panel.goto(`chrome-extension://${id}/sidepanel.html`);
    await panel.click('#look');
    await panel.waitForSelector('[data-testid=show-1]', { timeout: 8000 }).catch(async (e) => { console.log('STATUS:', await panel.textContent('#status'), 'reqs', requests.length); throw e; });
    ok(requests.length === 1 && requests[0].auth === 'Bearer test-token-123', 'API called with bearer token');
    const names = requests[0].body.outline.map((o) => o.name + o.text).join('|');
    ok(/Save/.test(names) && /Delete account/.test(names) && requests[0].body.page.url.endsWith('/test.html'), 'outline + page sent');

    await panel.click('[data-testid=show-1]');
    await page.waitForSelector('#amber-guide-overlay', { timeout: 5000 });
    ok(true, 'Show me draws the highlight overlay');

    await panel.click('[data-testid=do-1]');
    await panel.waitForSelector('[data-testid=confirm1]');
    ok((await page.evaluate(() => window.saved || 0)) === 0, 'nothing clicked before approval');
    await panel.click('[data-testid=approve]');
    await panel.waitForSelector('[data-testid=done]');
    ok((await page.evaluate(() => window.saved)) === 1, 'one approval clicks Save exactly once');

    await panel.click('[data-testid=do-2]');
    await panel.waitForSelector('[data-testid=confirm1]');
    await panel.click('[data-testid=approve]');
    await panel.waitForSelector('[data-testid=confirm2]');
    ok((await page.evaluate(() => window.deleted || 0)) === 0, 'Delete not executed after first approval');
    ok(/test\.html/.test(await panel.textContent('[data-testid=confirm2]')), 'second approval names the page URL');
    await panel.click('[data-testid=approve2]');
    await panel.waitForSelector('[data-testid=done]');
    ok((await page.evaluate(() => window.deleted)) === 1, 'Delete runs only after two approvals');

    await panel.click('[data-testid=do-3]');
    await panel.waitForSelector('[data-testid=refused]');
    ok(/You type this one yourself/.test(await panel.textContent('[data-testid=refused]')), 'password typing refused with message');
    ok((await page.inputValue('#pw')) === '', 'password field stayed empty');

    await panel.click('[data-testid=dismiss]');
    await panel.click('[data-testid=do-2]');
    await panel.waitForSelector('[data-testid=confirm1]');
    await life.bringToFront();
    await panel.waitForSelector('[data-testid=confirm1]', { state: 'detached', timeout: 5000 });
    ok(true, 'switching tab resets the pending approval');
    ok((await page.evaluate(() => window.deleted)) === 1, 'no extra delete after reset');

    // ---- voice: Record -> Pause -> Resume -> Send -> transcript -> guide answer ----
    await panel.fill('#q', '');
    await panel.evaluate(async () => { document.getElementById('rec').click(); while (document.getElementById('rec-controls').hidden) await new Promise((r) => setTimeout(r, 20)); document.getElementById('rec-send').click(); });
    await panel.waitForFunction(() => /didn't catch that/.test(document.getElementById('status').textContent), null, { timeout: 8000 }).catch(async (e) => { console.log('STATUS:', await panel.textContent('#status')); throw e; });
    ok(tr.length === 0, 'short clip rejected with I did not catch that, transcribe not called');
    const before = requests.length;
    await panel.click('#rec');
    await panel.waitForSelector('#rec-controls:not([hidden])');
    await panel.waitForTimeout(900);
    await panel.click('#rec-pause');
    ok((await panel.textContent('#rec-pause')) === 'Resume', 'Pause switches the button to Resume');
    await panel.click('#rec-pause');
    await panel.waitForTimeout(900);
    await panel.click('#rec-send');
    await panel.waitForFunction(() => !document.getElementById('heard').hidden, null, { timeout: 15000 });
    ok(/Heard: where do I save this/.test(await panel.textContent('#heard')) && (await panel.inputValue('#q')) === 'where do I save this', 'transcript fills the box and shows "Heard: ..."');
    ok(tr.length === 1 && tr[0].auth === 'Bearer test-token-123' && /^audio\//.test(tr[0].type) && tr[0].bytes > 0, 'transcribe called with bearer token, audio MIME and bytes');
    for (let i = 0; i < 50 && requests.length === before; i++) await panel.waitForTimeout(300);
    await panel.waitForFunction(() => document.getElementById('say').textContent === 'Here is what to do.', null, { timeout: 15000 });
    ok(requests.length === before + 1 && requests[requests.length - 1].body.question === 'where do I save this', 'transcript sent to the guide, answer shown');
    console.log(`E2E passed: ${passed} checks`);
  } finally {
    await ctx.close().catch(() => {});
    server.close();
    try { fs.rmSync(profile, { recursive: true, force: true }); } catch (e) {}
  }
})().catch((e) => { console.error('E2E FAILED:', e && e.stack || e); server.close(); process.exit(1); });
