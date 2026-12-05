/* Amber Guide: voice recorder state machine (pure reducer). No hold-to-speak: tap Record, tap Pause/Resume, tap Send or Discard.
   idle -> recording <-> paused -> idle (send/discard). Max 5 minutes of recorded time; clips under 0.6 s are rejected. */
(function (root) {
  'use strict';
  const MAX_MS = 5 * 60 * 1000;
  const MIN_MS = 600;

  function create() { return { phase: 'idle', ms: 0, capped: false, outcome: null }; }

  /* events: {type:'start'} {type:'pause'} {type:'resume'} {type:'tick', ms} {type:'send'} {type:'discard'}
     outcome (set only on the event that returns to idle): 'send' | 'short' | 'discard' */
  function reduce(s, ev) {
    switch (ev && ev.type) {
      case 'start': return s.phase === 'idle' ? { phase: 'recording', ms: 0, capped: false, outcome: null } : s;
      case 'pause': return s.phase === 'recording' ? Object.assign({}, s, { phase: 'paused', outcome: null }) : s;
      case 'resume': return s.phase === 'paused' && !s.capped ? Object.assign({}, s, { phase: 'recording', outcome: null }) : s;
      case 'tick': {
        if (s.phase !== 'recording') return s;
        const ms = Math.max(s.ms, Number(ev.ms) || 0);
        if (ms >= MAX_MS) return { phase: 'paused', ms: MAX_MS, capped: true, outcome: null };
        return Object.assign({}, s, { ms });
      }
      case 'send':
        if (s.phase === 'idle') return s;
        return { phase: 'idle', ms: 0, capped: false, outcome: s.ms < MIN_MS ? 'short' : 'send' };
      case 'discard':
        if (s.phase === 'idle') return s;
        return { phase: 'idle', ms: 0, capped: false, outcome: 'discard' };
      default: return s;
    }
  }

  function format(ms) { const t = Math.floor(ms / 1000); return Math.floor(t / 60) + ':' + String(t % 60).padStart(2, '0'); }
  function pickMime(isSupported) {
    for (const m of ['audio/webm;codecs=opus', 'audio/webm', 'audio/ogg;codecs=opus', 'audio/mp4']) { try { if (isSupported(m)) return m; } catch (e) {} }
    return '';
  }

  const api = { create, reduce, format, pickMime, MAX_MS, MIN_MS };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.AmberRecorder = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
