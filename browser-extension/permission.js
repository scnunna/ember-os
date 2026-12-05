/* One-time microphone grant for the extension origin (side panels cannot always show the prompt). Runs once, never loops. */
(async function () {
  const msg = document.getElementById('msg');
  try {
    const s = await navigator.mediaDevices.getUserMedia({ audio: true });
    s.getTracks().forEach((t) => t.stop());
    msg.textContent = 'Microphone allowed. Close this tab and go back to the Amber Guide panel, then press Record.';
    msg.dataset.result = 'granted';
  } catch (e) {
    msg.textContent = 'Microphone was not allowed (' + (e && e.name || 'error') + '). Allow it from the lock icon in the address bar, close this tab, and press Record again.';
    msg.dataset.result = 'denied';
  }
})();
