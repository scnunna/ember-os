# Amber AI Assistant

Amber is the owner's personal assistant, reachable from the watch OS, the phone and the laptop. This private repo holds:

- `firmware/`: **Amber OS**, the watch OS (ESP-IDF, C, Lua apps), AmberWatchOS over BLE.
- `companion/`: the Android apps **Amber Companion** (`app`), **Amber Gateway** (`gateway`) and `shared`.
- `browser-extension/`: **Amber Guide**, a Chrome/Edge side-panel extension that explains the current tab and highlights where to click (guide mode: she points, you click; every action needs your approval). See its README.
- `docs/`, `tools/`: protocol (`docs/AMBER_LINK.md`), continuation notes, test scripts.

Amber Desk and the Amber server still live in the Life OS repo for now and move here next.

**Renamed Ember -> Amber (2026-12-03, firmware 1.5.0, Companion 0.6.0, Gateway 0.4.0).** A few identifiers deliberately keep the old name so installed apps and the paired watch keep their data: see the 2026-12-03 entry in `docs/CONTINUATION.md`.

---

# Amber OS: a power-first, programmable OS for the Waveshare ESP32-S3-Touch-AMOLED-2.06 watch

Amber OS runs on ESP-IDF 5.5, FreeRTOS and LVGL 9.5. You write watch apps in **Lua** and install them over USB or from your phone over the watch's own Wi-Fi hotspot. No reflashing, no cloud, no account.

- **Power:** three states.
  - ACTIVE: screen on, CPU capped at 160 MHz.
  - DOZE: panel asleep, automatic light sleep, interrupt-driven button and touch.
  - DEEP: deep sleep after 30 minutes of stillness. Wakes on wrist motion or the BOOT button.
- **Apps:** Lua 5.4, sandboxed. Each callback is limited to 250 ms, the heap to 256 KB, and timers pause while the screen is dark.
- **Built in:** watch face, steps, recorder, guitar tuner, metronome, timer, sound meter, phone link (Chronos BLE), music remote and settings, plus sample Lua apps.

Start with [AMBER_OS.md](AMBER_OS.md), which covers the hardware, the power design and the app API. [OS_RESEARCH.md](OS_RESEARCH.md) explains why the existing firmware options didn't fit. Current state is in [STATUS.md](STATUS.md).

## Build and flash (Windows, ESP-IDF v5.5.x)
```powershell
cd firmware
.\build.ps1 flash                         # finds the watch's USB port, flashes, sets the clock
python tools\amber.py push myapp.lua --run
python tools\apps_test.py                 # every app, every button, real taps
python tools\amber_os_test.py                # OS checks (power, sandbox, audio, memory)
python tools\e2e.py COM3 150              # layout / touch / navigation stress
```
Back up your board's factory flash before the first flash (see STATUS.md). The flash dumps are deliberately not in this repo.

Third-party code: Lua 5.4.7 (MIT) in `firmware/components/lua`. The Waveshare BSP, LVGL and other dependencies come from the ESP component registry via `dependencies.lock`.
