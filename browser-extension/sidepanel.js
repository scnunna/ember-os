/* Amber Guide side panel. All approvals happen here, never in the page. */
(function () {
  'use strict';
  const S = globalThis.AmberSafety;
  const A = globalThis.AmberApproval;
  const $ = (id) => document.getElementById(id);
  const send = (m) => chrome.runtime.sendMessage(m);
  let history = [];
  let steps = [];
  let ctx = { tabId: null, url: null };
  let appr = A.create();
  let activeIdx = -1;

  function setStatus(msg, err) { const s = $('status'); s.textContent = msg || ''; s.className = err ? 'err' : ''; }

  async function refreshSignin() {
    const st = await send({ type: 'status' });
    $('signin').hidden = !!(st && st.signedIn);
    return !!(st && st.signedIn);
  }

  function dispatch(ev) { appr = A.reduce(appr, ev); render(); return appr; }

  async function ask(question) {
    setStatus('Looking at the tab...');
    $('send').disabled = $('look').disabled = true;
    try {
      if (!(await refreshSignin())) { setStatus('Open Life OS and sign in, then come back.', true); return; }
      const r = await send({ type: 'ask', question, history });
      if (!r || r.error) { setStatus((r && r.error && r.error.message) || 'Something went wrong.', true); if (r && r.error && r.error.code === 'signin') $('signin').hidden = false; return; }
      ctx = { tabId: r.tabId, url: r.url };
      appr = A.create();
      const res = r.result || {};
      steps = Array.isArray(res.steps) ? res.steps : [];
      history.push({ q: question || 'Look at this tab', a: res.say || '' });
      history = history.slice(-4);
      $('say').textContent = res.say || '';
      $('done').hidden = !res.done;
      $('answer').hidden = false;
      setStatus(typeof res.usd === 'number' ? '' : '');
      activeIdx = -1;
      render();
    } finally { $('send').disabled = $('look').disabled = false; }
  }

  async function show(step, idx) {
    const r = await send({ type: 'show', tabId: ctx.tabId, url: ctx.url, ref: step.ref, label: 'Step ' + step.n });
    setStatus(r && r.ok ? 'Highlighted on the page.' : (r && r.reason) || 'I could not highlight that.', !(r && r.ok));
  }

  async function requestAct(step, idx) {
    activeIdx = idx;
    const insp = step.ref ? await send({ type: 'inspect', tabId: ctx.tabId, url: ctx.url, ref: step.ref, step }) : { found: false, url: ctx.url };
    const elLike = insp && insp.found ? Object.assign({}, insp.desc, { name: insp.desc.name, text: insp.desc.text }) : null;
    const verdict = S.checkAction({ action: step.action, el: elLike && Object.assign({ tagName: elLike.tag }, elLike), step, desc: elLike, url: ctx.url, approvals: 99, value: step.value });
    if (!verdict.ok && verdict.code !== 'needs_approval') {
      // the panel only has a description, so the page-side field flags are authoritative too
      return dispatch({ type: 'request', step, tabId: ctx.tabId, url: ctx.url, refusal: verdict.reason });
    }
    if (insp && insp.found && insp.sensitive && step.action === 'type') return dispatch({ type: 'request', step, tabId: ctx.tabId, url: ctx.url, refusal: 'You type this one yourself.' });
    if (insp && insp.found && insp.captcha) return dispatch({ type: 'request', step, tabId: ctx.tabId, url: ctx.url, refusal: 'That is a CAPTCHA. I never solve those: you do it yourself.' });
    if (insp && insp.url && insp.url !== ctx.url) return dispatch({ type: 'request', step, tabId: ctx.tabId, url: ctx.url, refusal: 'The page changed. Ask me to look again.' });
    const destructive = S.isDestructive(step, elLike) || (insp && insp.destructive) || step.destructive === true;
    appr = Object.assign(A.reduce(A.create(), { type: 'request', step, tabId: ctx.tabId, url: ctx.url, destructive }), {
      target: elLike ? (elLike.name || elLike.text || elLike.tag) : '', elLike });
    render();
  }

  async function approve() {
    const target = appr.target, elLike = appr.elLike;
    appr = Object.assign(A.reduce(appr, { type: 'approve' }), { target, elLike });
    if (appr.phase === 'run') {
      const step = appr.step;
      const r = await send({ type: 'act', tabId: appr.tabId, url: appr.url, step, approvals: appr.approvals });
      const ok = !!(r && r.ok);
      appr = Object.assign(A.reduce(appr, { type: 'finished', ok, message: ok ? 'Done.' : (r && r.reason) || 'That did not work.' }), { failed: !ok });
    }
    render();
  }

  function cancel() { send({ type: 'clear', tabId: ctx.tabId }); appr = A.create(); activeIdx = -1; render(); }

  function btn(text, cls, fn, id) { const b = document.createElement('button'); b.textContent = text; if (cls) b.className = cls; if (id) b.dataset.testid = id; b.addEventListener('click', fn); return b; }

  function render() {
    const ol = $('steps'); ol.replaceChildren();
    steps.forEach((step, idx) => {
      const li = document.createElement('li');
      const p = document.createElement('p'); p.className = 't';
      const n = document.createElement('span'); n.className = 'n'; n.textContent = step.n + '.';
      p.append(n, document.createTextNode(step.text || ''));
      li.appendChild(p);
      const row = document.createElement('div'); row.className = 'row';
      if (step.ref) row.appendChild(btn('Show me', 'ghost', () => show(step, idx), 'show-' + step.n));
      if (step.action && step.action !== 'none') row.appendChild(btn('Do it for me', '', () => requestAct(step, idx), 'do-' + step.n));
      li.appendChild(row);
      if (idx === activeIdx && appr.phase !== 'idle') li.appendChild(confirmBox());
      ol.appendChild(li);
    });
  }

  function confirmBox() {
    const box = document.createElement('div'); box.className = 'confirm';
    const p = document.createElement('p');
    const what = appr.target ? '"' + appr.target + '"' : 'that element';
    if (appr.phase === 'refused') {
      box.className = 'refused'; box.textContent = appr.message; box.dataset.testid = 'refused';
      box.appendChild(btn('OK', 'ghost', cancel, 'dismiss')); return box;
    }
    if (appr.phase === 'confirm1') {
      const verb = ({ click: 'Click', type: 'Type into', scroll: 'Scroll to', open_url: 'Open' })[appr.step.action] || 'Do';
      p.textContent = appr.destructive ? `${verb} ${what}? This looks destructive, so I will ask once more.` : `${verb} ${what}${appr.step.action === 'type' ? ': "' + appr.step.value + '"' : ''}${appr.step.action === 'open_url' ? ': ' + appr.step.value : ''}?`;
      box.dataset.testid = 'confirm1';
      box.append(p, btn('Approve', '', approve, 'approve'), btn('Cancel', 'ghost', cancel, 'cancel'));
    } else if (appr.phase === 'confirm2') {
      box.className = 'confirm d2'; box.dataset.testid = 'confirm2';
      p.textContent = `Second approval. This will affect ${what} on ${appr.url}. It may not be undoable. Go ahead?`;
      box.append(p, btn('Yes, do it', 'danger', approve, 'approve2'), btn('Cancel', 'ghost', cancel, 'cancel'));
    } else if (appr.phase === 'run') {
      p.textContent = 'Working...'; box.append(p);
    } else if (appr.phase === 'done') {
      box.className = appr.failed ? 'refused' : 'ok'; box.dataset.testid = appr.failed ? 'failed' : 'done'; box.textContent = appr.message;
    }
    return box;
  }

  // Any tab switch or URL change resets approvals.
  chrome.tabs.onActivated.addListener(({ tabId }) => { dispatch({ type: 'tabChanged', tabId, url: appr.url }); });
  chrome.tabs.onUpdated.addListener((tabId, info, tab) => {
    if (tabId === appr.tabId && (info.url || info.status === 'loading')) dispatch({ type: 'tabChanged', tabId, url: info.url || tab.url });
  });

  $('send').addEventListener('click', () => ask($('q').value.trim()));
  $('look').addEventListener('click', () => ask(''));
  $('open-lifeos').addEventListener('click', () => send({ type: 'openLifeOs' }));
  $('recheck').addEventListener('click', async () => { setStatus((await refreshSignin()) ? 'Signed in.' : 'Still not signed in.'); });
  refreshSignin();
})();
