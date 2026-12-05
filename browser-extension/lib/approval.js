/* Amber Guide: approval state machine (pure reducer).
   idle -> confirm1 -> (destructive ? confirm2 : run) -> done. Any tab/URL change resets to idle. */
(function (root) {
  'use strict';

  function create() {
    return { phase: 'idle', step: null, tabId: null, url: null, destructive: false, approvals: 0, message: '' };
  }

  /* events:
     {type:'request', step, tabId, url, destructive, refusal?}
     {type:'approve'} {type:'cancel'} {type:'tabChanged', tabId, url} {type:'finished', ok, message} */
  function reduce(state, ev) {
    switch (ev.type) {
      case 'request':
        if (ev.refusal) return { ...create(), phase: 'refused', step: ev.step, tabId: ev.tabId, url: ev.url, message: ev.refusal };
        return { phase: 'confirm1', step: ev.step, tabId: ev.tabId, url: ev.url, destructive: !!ev.destructive, approvals: 0, message: '' };
      case 'approve':
        if (state.phase === 'confirm1') {
          if (state.destructive) return { ...state, phase: 'confirm2', approvals: 1 };
          return { ...state, phase: 'run', approvals: 1 };
        }
        if (state.phase === 'confirm2') return { ...state, phase: 'run', approvals: 2 };
        return state;
      case 'cancel':
        return create();
      case 'tabChanged':
        if (state.phase === 'idle') return state;
        if (ev.tabId !== state.tabId || ev.url !== state.url) return create();
        return state;
      case 'finished':
        if (state.phase !== 'run') return state;
        return { ...state, phase: 'done', message: ev.message || '' };
      default:
        return state;
    }
  }

  const api = { create, reduce };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.AmberApproval = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
