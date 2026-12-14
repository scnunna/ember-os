# Continuation notes (start here in a new session)

## START HERE - 2026-12-03: new repo "Amber AI Assistant" + rename Ember -> Amber
- This project is now the private repo scnunna/Amber-AI-Assistant (local `C:\Users\scnun\Projects\Amber-AI-Assistant`), cloned from the old `ESP32 Projects\Projects\AMOLED Watch 2.06` folder (do not edit that one). Amber Desk + the server are still in the Life OS repo and move here next.
- Renamed everywhere: Ember OS/Companion/Gateway/Link -> Amber ..., `EMBER_*` -> `AMBER_*`, `ember_*` files -> `amber_*` (`tools/ember_test.py` became `tools/amber_os_test.py` because `amber_test.py` already existed), `docs/EMBER_LINK.md` -> `docs/AMBER_LINK.md`, `EMBER_OS.md` -> `AMBER_OS.md`, Kotlin packages -> `com.nunna.ambercompanion/ambergateway/ambershared` (source dirs moved with git mv).
- Versions: firmware 1.5.0, Companion 0.6.0 (versionCode 8), Gateway 0.4.0 (versionCode 4).
- **2026-12-14 Gateway 0.5.0 (versionCode 5), published on `/amber-apps/`**: new "Amber" icon = `AssistActivity` (in-app view of the laptop's `/assist` page, microphone only for the saved laptop address, phone voice reads answers). It handles `ACTION_ASSIST`, so Amber can be the digital assistant (hold the power button). An ACTION_ASSIST activity was chosen over a VoiceInteractionService so the phone's speech recognizer is not replaced. **Not yet tested on a phone.** USB setup: `adb install -r`, open `node amber-desk/amber-desk.mjs phone-link`, `adb shell cmd role add-role-holder android.app.role.ASSISTANT com.nunna.embergateway`.
- **Published 2026-12-03** on the Life OS install page `/amber-apps/` (VPS `amber-dist`): `amber-gateway.apk` 0.4.0 + `amber-companion.apk` 0.6.0 (debug-signed, update the installed Ember apps in place). The owner installs Gateway FIRST: Companion 0.6.0 binds to the renamed Gateway service class, so new Companion + old Gateway 0.3.0 will not connect. Old `ember-*.apk` files are still in the folder (not deleted; owner approval needed).
- Next steps: (1) owner installs both apps + checks Notification access; (2) flash firmware 1.5.0 when the watch is on USB (`cd firmware; .uild.ps1 flash`, then `python tools/amber_test.py <COM>` and `python tools/amber_os_test.py`); (3) RECORD label contrast in `ui/VoiceControls.kt`; (4) phase 2: move Amber server + Amber Desk here (plan in the Life OS repo `lifeos/docs/AMBER_CONTINUATION.md`).
- **NOT flashed / NOT installed yet:** the renamed firmware and the renamed Companion/Gateway builds are only built and unit-tested. The watch still runs the old firmware (advertises `EmberWatchOS`); the phone accepts both `AmberWatchOS` and `EmberWatchOS`.
- Kept for compatibility (owner's installed apps/watch keep their data):
  - Android `applicationId` `com.nunna.embercompanion` / `com.nunna.embergateway`; the Gateway permission `com.nunna.embergateway.permission.USE`, content authority `com.nunna.embergateway.files`, and `Contract.COMPANION_PACKAGE/GATEWAY_PACKAGE` (runtime binding checks).
  - Gateway URI scheme `embergateway://` (Life OS "Send to Gateway" links, Amber Desk); `ambergateway://` is also accepted.
  - Companion SharedPreferences file `ember`, Keystore alias `ember_companion_data`, Health Connect record ids `ember-steps-<date>`.
  - Watch Lua registry key `ember_kv`, HTTP header `X-Ember-Key`, BLE UUIDs, wire protocol fields, `Watch-XXXX` hotspot name.
  - Life OS install page: now `/amber-apps/`, `/ember/` stays as an alias (server side).
- Side effect: the notification listener class moved package, so after installing Companion 0.6.0 the owner may need to re-enable Notification access for Amber Companion.

## Update 2026-12-03 earlier (overrides the 12-02 table below where they differ)
- Companion 0.5.0 IS installed on the owner's Pixel 8 (2026-12-01, the owner asked for it over adb; launch + Amber screen checked, no crash).
  Recording, Pause, Play and Send on the phone were not exercised yet.
- Watch firmware 1.4.0 still NOT flashed (watch not on USB).
- Fix next: the Companion RECORD button label is dark purple on orange (low contrast) -> `ui/VoiceControls.kt`, ship 0.5.1.
- Server side (Onboarding Studio, Amber Desk tap recorder, voice everywhere): see the private Life OS repo, `lifeos/docs/AMBER_CONTINUATION.md`.
- If the owner reports that the microphone "sends silence" on the laptop: check the Windows mute state of the headset mic first (it was muted on 12-02).

## START HERE - state on 2026-12-02 (newest first; older sections below are history)

### What is LIVE
| Part | Version | Where | Live? |
|---|---|---|---|
| Watch firmware | 1.4.0 (tap-to-record voice) | `firmware/` | **NOT flashed yet**: the watch was not on USB on 12-02. Last flashed build is the 11-22 one (1.1 + Translate error display). |
| Amber Companion (phone) | 0.5.0 | `companion/app` | Published on the install page 12-02. **Owner installs it** (not installed by an agent). |
| Amber Gateway (phone) | 0.3.0 | `companion/gateway` | Published on the install page 12-02. Install BEFORE Companion. |
| Install page | - | Life OS server route `/amber-apps/` (`/ember/` stays as an alias) (served from the `ember-dist` folder (server-side name, unchanged) next to the server, NOT from the web build) | Restored 12-02 (it was wiped by a web deploy on 11-30). |
| Amber server | Life OS repo (private) | | Deployed. |

### Next steps (in order)
1. Owner: plug the watch in -> `cd firmware; .uild.ps1 flash` (aborts if the build fails), then `python tools/amber_test.py COM3`, `python tools/wake_test.py COM3`, and the watch's built-in `touch` self-test (shell command `touch`).
2. Owner: install Gateway, then Companion from the install page; in Companion -> Travel translate download the Gemma translation model (~2.6 GB, Wi-Fi + charging, tap Approve in Gateway); pick a better speech model in Settings.
3. Test Translate EN<->FR. Every phone-side failure now shows on the watch as a TR-xx code (TR-03 nothing heard, TR-06 model missing).
4. Battery: one real unplugged day, then read `diaglog` SNAP lines: `sleep=%` (meter fixed 11-18) and `block=` (why sleep was refused).
5. Open: /flash file system leak (~6.8 MB, see below) - reformat after backing up, needs owner OK.

### Known issues
- 11-22: simulated touches (shell `tap`/`hold`) stopped working until a reflash; a plain reset did not fix it. Cause unknown. New shell command `hit x y` shows which object a touch lands on. If the owner reports a dead touch screen, start there.
- Phone not visible to the laptop over USB on 11-22 (charge-only USB mode). For adb: USB mode = File transfer + accept "Allow USB debugging", or wireless debugging.

### Rules (owner)
- NEVER ring, call or ping the owner's phone without asking. Tests use `amber.open_watch()` which switches the watch radio OFF by default.
- Never install apps on the phone yourself; publish to the install page and tell the owner.
- This repo is PUBLIC: no hostnames, paths with user names, emails or keys in files or commits.
- C string literals with `
`: edit them with the Edit tool only (shell/Python edits turned them into real newlines several times).

### Handy commands
- Crash: diag shows `CRASHINFO core reason bt=...` -> `xtensa-esp32s3-elf-addr2line -pfiaC -e build/<app>.elf <addresses>`.
- Power: `pwr` (block= reason), `pmstats`, `lpforce <minutes>` (battery sleep rules on USB, turns itself off).
- Translate UI: tap the language pair = swap, gear = pick languages. Amber app: Voice/Text chip, BOOT click toggles.


## 2026-11-16 overnight (owner asleep: DO NOT touch his phone - no rings, no installs)
- BIGGEST battery bug found: the I2S driver's power lock (APB_FREQ_MAX) was held ~98 % of the time with no audio playing
  -> light sleep NEVER happened. Cause: the BSP enables both I2S channels behind esp_codec_dev's back; esp_codec_dev
  defers disabling one direction. Fix: hw_audio_park() at boot and after every mic close (not while a recording is
  only paused). Verified with `pmstats` (CONFIG_PM_PROFILING): both i2s locks released after boot/rec/beep/voice.
  The diag snapshot now logs sleep=% and wk/s per 5 min -> the next outing measures the real gain.
- Screen dark => all LVGL timers pause (300 ms after), mic apps (Tuner/Sound/Translate) close; recorder paused for
  Amber resumes by itself (rec_pause_for_mic).
- Crashes fixed: mic close by a stopped app (session tickets); mic-tap buffer freed during a send (mutex); task
  watchdog when parking I2S during a paused 44.1 kHz recording (park hold).
- All device tests take the phone off the link (amber.open_watch radio=False default). Ringer bug fixed on the phone
  (orphan looping ringtone; 60 s auto-stop). tools/clean_test_recs.py deletes test recordings (run after test sessions).
- Amber speaks (v1.5): firmware SPK + jitter buffer + Settings "Amber voice"; phone TTS side built (112 tests).
  New APKs are on the tailnet install page (NOT installed on the phone).
- Open for the owner: battery purchase (MX1.25 2-pin, 3.7 V, protected LiPo; measure the cavity first; Waveshare does
  not publish capacity/dimensions), 6 h/day recording sync plan (Wi-Fi bulk sync while charging; Google Drive needs
  either the Drive API in Gateway or Life OS/VPS + rclone - owner decision), install the new APKs.

## Battery (owner: "major concern") - first outing 2026-11-15 16:45-20:55, steps only
Data (diag.log): 4.2 h, 12,254 steps, BLE connected throughout (0 drops), 0 crashes, battery 100 -> 12 % = ~21 %/h,
screen on 52 % of the time (active_s 7882 of 15181), 95 wakes, 0 deep sleeps, 20:00 check-in logged missed.
Causes found: (1) raise-to-wake revived a DIMMED screen and reset its timer -> arm swing kept the screen on;
(2) phone link at 48 ms, latency 0 (~21 radio wakes/s); (3) 50 Hz IMU polling while walking.
Fixed 21:05: raise only from a dark screen + must hold face-up and still 400 ms (self-test "walking-swing"),
timeout 20+8 s -> 10+4 s, BLE idle params 120 ms latency 4 (Android accepted; fast 15-30 ms only during PTT, with a
1 s audio ring), SNAP now logs on_5min, raise count, itvl. NEXT: measure %/h on the next outing; then IMU 25 Hz/FIFO,
brightness default, check-in prompt timeout vs "missed".

## State
- Firmware 1.2 (Amber Link v1.4, Amber check-ins + voice): flashed. tools/amber_test.py 33/33 on the real watch.
- Phone apps: first real-phone run done (Pixel 8, Android 17). Crashes fixed (Keystore IV, recycled Message, Life OS
  shell intent link). Chain watch <-> Companion <-> Gateway <-> Life OS works. Speech model approved in Gateway.
- Life OS side: separate private repo (Amber server, migrations 0022/0023), deployed.

## Buttons (owner 2026-11-15, DONE + tested, tools/mic_test.py 7/7 + recording part skipped while storage is full)
- BOOT hold (450 ms) = talk to Amber while held, release sends (opens Amber from anywhere; closes Tuner/Sound/Translate with a toast)
- BOOT double = start/stop meeting recording (honest errors: "Storage full (x MB free)..." / "Mic in use: <who> (<what>)")
- BOOT short = back / screen off. No triple press.
- mic owner tracking + face "<who> listening"; meeting recording shares the mic with Amber; music recording -> sheet
  (Pause-talk-resume / Save & stop / Keep running)
- Amber replies are 1-4 short bullet lines (Life OS server cutReply + prompt); the watch keeps '
'.

## Power button (owner 2026-11-15, built): click = screen on/off, hold 6 s = device off/on. No Tuner shortcut.
- AXP2101: 0x27 OFFLEVEL=6 s, 0x22 bit1 long-press power-off (not restart), 0x41 bits 2/3 latch long/short press,
  status 0x49 bit3 = click (write-1-to-clear). Polled every 200 ms (pwr_task in buttons.c). Shell: `pmu`.
- Read back OK (r22=02 r27=14 r41=fc). Live click test with the owner pending. In deep sleep a power click does not
  wake the watch (no PMU IRQ line known to the ESP32); the BOOT button / wrist motion do.

## PROBLEM: /flash file system leaked ~6.8 MB (fs_free=0, files 13.8 MB of 20.6 MB, one garbled dir entry)
- Cause: likely writes cut by the many reboots/flashes on 11-15 (a meeting recording M_20261115_091121.wav 13.5 MB was being written).
- Fix plan (needs owner OK): owner downloads the recording via Companion > Meeting notes (also deletes it on the watch);
  back up /flash/apps + notes over USB; reformat the FAT partition; restore. Add a boot-time leak check.
- `du` shell command lists usage.

## 2026-11-18
- Greeting at power-on/restart ("Good morning/afternoon/evening" + weekday, 2 s); "Good bye" (2 s) when BOOT turns the screen off on the face; power held ~1 s -> "Good bye / Switching off..." + steps/log saved before the PMU cuts power at 6 s.
- Translate: tap the language pair to swap; gear -> two wheels (I speak / They speak, 30 languages) -> Save sends tr_cfg to the phone (phone saves + echoes).
- Amber app: Voice/Text chip; BOOT click inside Amber toggles spoken replies (mutes her mid-sentence). Hold still = talk.
- Battery: diag sleep% parse fixed (was always 0). Screen off + battery rules: 87% light sleep. Every SNAP now logs `block=` (usb / recording / wifi / setting_off / ok). Next: one real unplugged wear to read block= and sleep% with the phone linked.
- Crash capture verified: `CRASHINFO core reason bt=...` -> `xtensa-esp32s3-elf-addr2line -pfiaC -e build/*.elf <addrs>`.
- Translate on the phone: still needs the Gemma model (TR-06) and a USB/adb look at the phone; not verified yet.

## 2026-12-05 Companion 0.6.1 (versionCode 9): Amber screen upgrade (built, NOT installed, NOT published)
- RECORD label contrast fixed: app theme now uses AmberPalette (ui/Contrast.kt), every text/background pair >= 4.5:1 (checked by AmberUiLogicTest, light + dark). Old dark-purple-on-orange was 2.1:1-class failure.
- Amber screen: chronological thread (oldest first) with time stamps and status Sending / Waiting for Amber / Answered / Failed (link/AmberThread.kt, derived from existing AmberFlow state; no new network calls, Contract untouched). Buttons use min heights (no clipping at 200% font scale), page scrolls, timer is a live region, cards have merged content descriptions.
- Tests: 129 passed (124 + 5 new). APK: companion/app/build/outputs/apk/debug/app-debug.apk. Not checked on a device.

## 2026-12-05 Amber Guide browser extension v0.1.0 (`browser-extension/`)
- Chrome/Edge MV3 side-panel extension. Ask a question, Amber reads the current tab (outline + screenshot) via `POST {base}/api/amber/guide` (Life OS server, Supabase bearer token picked up by `content/lifeos-auth.js` from the Life OS tab), explains, highlights ("Show me") and optionally acts ("Do it for me") only after per-step approval; destructive = two approvals; refuses password/card fields, payment/banking/crypto URLs and CAPTCHAs.
- Load: chrome://extensions -> Developer mode -> Load unpacked -> `browser-extension/`. Options page sets the server address (default tailnet :8410).
- Tests: `npm test` (17 unit) and `npm run e2e` (Playwright, 13 checks, headless Chromium with the extension) inside `browser-extension/`.
- v0.2.0 (voice): Record/Pause/Resume/Send/Discard/Play back in the panel, `POST {base}/api/transcribe` (raw audio, bearer, response `{text}`), `permission.html` one-time mic grant, `lib/recorder.js` state machine. Tests now 23 unit + 18 E2E (fake mic + mock transcribe). Real-server voice round trip and real-Chrome mic prompt not tested.
- Not done: real-server round trip (tested against a mock only), Edge store packaging, icons are placeholders.
