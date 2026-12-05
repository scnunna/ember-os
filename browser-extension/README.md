# Amber Guide (Chrome/Edge extension, MV3)

Open the side panel on any tab, ask Amber what you are stuck on. She looks at the page, explains it, highlights where to click and tells you the next step. **Guide mode is the default: Amber points, you click.** She acts only after you approve that single step in the panel; destructive steps need two approvals (the second names what is affected and the page URL).

## Load it
1. `chrome://extensions` (or `edge://extensions`) -> Developer mode on -> **Load unpacked** -> pick this `browser-extension` folder.
2. Click the Amber Guide toolbar icon to open the side panel.
3. Open Life OS once in a tab and sign in. The extension picks up your session by itself (no tokens to paste). Server address: extension Options (default `https://ubuntu-vps-godsmustb.tail7451cd.ts.net:8410`, tailnet only, stored in `chrome.storage.sync`).

## How it works
- `content/lifeos-auth.js` runs only on the configured Life OS origin (registered dynamically), reads `sb-*-auth-token` from localStorage and hands `{access_token, expires_at}` to the service worker, which keeps it in `chrome.storage.session`. Tokens are never logged or shown; the worker accepts them only from the configured origin.
- `background.js` builds the page outline (`lib/outline.js`: up to 250 visible interactive/heading elements, text clipped to 80 chars, field values never included), takes a JPEG screenshot (quality 60, max 1280 px wide, under 1.5 MB, only when the target tab is the one on screen) and POSTs to `{base}/api/amber/guide`.
- `sidepanel.*` shows the answer and numbered steps. Per step: **Show me** (overlay box plus pulsing outline, element scrolled into view, removed on the next step) and, only when `action != none`, **Do it for me**.
- All approvals are in the panel, never `alert/confirm/prompt` on the page.

## Safety rules (enforced in code, unit tested)
- Never types into password, card (`cc-*`), `one-time-code`, or fields named/labelled card, cvv, cvc, iban, routing, ssn, sin, passport, otp, password: "You type this one yourself."
- Refuses on payment/checkout/banking/crypto-exchange URLs and on browser pages (`chrome://` etc.).
- Never solves CAPTCHAs (captcha/recaptcha/hcaptcha/turnstile in src/class/id, or "I'm not a robot").
- Delete/remove/erase/discard/empty trash/close account/unsubscribe/cancel subscription/reset/wipe/drop (or `step.destructive`) = two approvals.
- Switching tab or URL resets any pending approval. Typing never presses Enter; the only submit is the single approved click. The page-side script re-checks every rule and the approval count before acting.

## Why `<all_urls>`
`captureVisibleTab`, `scripting.executeScript` and the outline need access to whichever tab you are stuck on, and you cannot know which site in advance. `activeTab` alone would not cover tabs you did not click the icon on. Nothing is sent anywhere except to your Life OS server, and only when you press Ask / Look.

## Tests
- `npm test` (node:test, no installs): 23 unit tests for outline, safety, approval, recorder.
- `npm run e2e`: Playwright (borrowed from `LifeOS-Agency/lifeos/node_modules`, override with `PLAYWRIGHT_DIR`) launches headless Chromium with the extension, a local mock Life OS server and a test page. 18 checks (incl. voice with a fake mic and mock /api/transcribe): token pickup, highlight, one-approval Save, two-approval Delete, password refusal, reset on tab change. Closes browser and server when done.

## Voice (v0.2.0)
Big tap buttons, no hold-to-speak: **Record** -> **Pause/Resume** -> **Send** or **Discard** (Play back while paused). Max 5 minutes (auto-pauses). Clips under 0.6 s, or an empty transcript, give "I didn't catch that" and the guide is not called. Send POSTs the raw audio (Content-Type = recorder MIME, audio/webm;codecs=opus preferred) to `{base}/api/transcribe` with the stored bearer token; the JSON `text` fills the question box, shows as "Heard: ..." and is sent at once with the tab screenshot + outline. If `getUserMedia` fails with NotAllowedError, `permission.html` opens once in a tab to store the mic grant; allow it, return to the panel, press Record again (no loop).
