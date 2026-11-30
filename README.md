# RemotePlus

**Offline-first universal infrared remote (18 IR categories, 9 clean-room A/C engines), Manual IR Lab, Local Smart Home IoT controller (Tuya LAN / MQTT / Home Assistant), energy monitoring, bilingual speech-to-text, and local AI assistant (`Gemma 4 E2B IT`) for Android.**

[![License: GPL v3+](https://img.shields.io/badge/License-GPLv3%2B-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Platform-Android%20(minSdk%2026%2C%20targetSdk%2036)-green.svg)
![Core](https://img.shields.io/badge/Native%20Engine-Rust%20%2B%20JNI-orange.svg)

RemotePlus pairs a memory-safe Rust core (`native/ir-core` + `native/ir-jni`) with a modular Kotlin + Jetpack Compose Android client (`Material 3` hand-drawn paper aesthetic). It runs entirely offline on local Wi-Fi and built-in Android IR hardware without cloud relays, analytics telemetry, subscriptions, or bundled AI weights.

---

## Core Features

1. **Universal Infrared Remote & Full-State A/C Checksums (18 Categories)**
   - Covers all 18 Mi Remote IR categories (`Mi TV / Mi Box`, `TV`, `Set-top Box`, `AC`, `Fan`, `Smart Box`, `A/V Receiver`, `DVD / Blu-ray`, `Projector`, `Chinese Satellite TV`, `Camera`, `Soundbar`, `Home Theater`, `HDMI Switch`, `Lighting`, `Air Purifier`, `Water Heater / Heater`, and `Custom IR Remote`).
   - Bundles **48** SHA-256 verified `CC0-1.0` `.ir` profiles (`Lucaslhm/Flipper-IRDB`) plus **14** A/C catalog entries powered by **9 clean-room stateful Rust A/C encoders** (`LG 28-bit`, `Coolix 24-bit`, `Gree 64-bit`, `Daikin ARC433`, `Panasonic 27-byte Kaseikyo`, `Mitsubishi 144-bit`, `Sharp 13-byte`, `Samsung 14-byte`, `TCL/Hisense 112-bit`), alongside `NEC`/`NECext`, `Kaseikyo`, `Samsung32`, `Sony SIRC` (3-burst repeat), `Philips RC5/RC6`, `JVC`, and bounded `Raw`.
   - Includes guided multi-profile pairing (`Test Power` -> `Profile 1 of N` switching -> secondary key test), capability-gated AC controls (`More AC Controls` + `Timer` sheets), Water Heater confirmation prompts, `IrDispatcher` rapid-tap debounce + async inter-frame cooldown, and Room `v4` state persistence.
2. **Manual IR Lab & Calibration (`Easy` & `Advanced`)**
   - Accessible via **Settings → Open Manual IR Lab** or **+ Add → Infrared → Open Manual IR Lab**.
   - Reports `ConsumerIrManager.hasIrEmitter()`, exact disjoint carrier intervals in Hz, and explicitly discloses `Optical wavelength: Not measured or configurable via Android APIs`.
   - Includes Easy Mode, Advanced Mode (disjoint-validated carrier slider + protocol encoder + live `µs` waveform canvas + SAF JSON import/export), and honest `UsbManager` IR-receiver gating.
3. **Local Smart Home IoT Control (`Tuya LAN v3.1–v3.5`, `MQTT`, `Home Assistant LAN`)**
   - Bounded LAN discovery (`Tuya UDP 6666/6667`, `NSD/mDNS`, `SSDP`) and RFC1918/loopback validation (`LanAddressValidator`) blocking public internet hosts.
   - `TuyaLocal` (`3.1`, `3.3`, `3.4` session HMAC-SHA256, `3.5` 6699 AES-GCM) and SAF JSON credential import, with all `localKey` / broker secrets / bearer tokens encrypted at rest in **Android Keystore AES-256-GCM** (`CredentialStore`) and never stored in Room SQLite.
   - Multi-home / Room organization and **Device Groups** for simultaneous multi-bulb/multi-device control and scheduling.
4. **Energy Monitoring & Cost Estimation (`:feature:energy`)**
   - Displays live Watt (`W`), Voltage (`V`), Current (`mA`), and Cumulative `kWh` (non-metering plugs show `—`; never fabricated).
   - Computes hardware cumulative deltas or gap-aware trapezoidal Watt integration across **Day / Week / Month / Year** bar charts, user-configured IDR/kWh tariff estimates, submeter non-double-counting, and timezone-aware SAF CSV export.
5. **Automation Engine & Defense-in-Depth Child Lock (`:feature:automation`)**
   - **Tap-to-Run Scenes** and persistent **Automation Rules** (`Schedule M–S`, `Countdown`, `Auto-Off`, `Circulate`, `Overcharge Cutoff <3W/40m`, `Power Overload Guard`) via `AlarmManager` + 15-min `WorkManager` reconciliation + `BOOT_COMPLETED` recovery and `SKIP_STALE_ON` guard.
   - **Child Lock Security:** Distinct **Physical Button Lock** (Tuya DP 41), **App Child Lock** (`BiometricPrompt` + salted SHA-256 PIN across UI, Scenes, and AI), and **Anti Rapid-Tap** per-plug cooldown.
6. **Local Agentic AI (`Gemma 4 E2B IT`) & Bilingual Push-to-Talk (`ID / EN`)**
   - Uses `com.google.ai.edge.litertlm:litertlm-android` (`0.13.1`) with SAF `.litertlm` model import (no weights bundled in repo/APK).
   - Allowlisted `RemoteToolExecutor` supports all 9 AC protocols, IR key normalization, Water Heater safety confirmation, Smart Plugs, Room Groups, live wattage, energy usage queries, scenes, and schedule proposals requiring explicit user confirmation in UI.
7. **Release Hardening & Security**
   - Zero startup runtime permission popups; zero automatic App Settings redirects.
   - `networkSecurityConfig` enforces `cleartextTrafficPermitted="false"`; R8 minification & resource shrinking verified on physical Android 16 ARM64 hardware (`16 KB` ELF `PT_LOAD` and `zipalign -P 16` aligned).

---

## Live Physical Device Screenshots (POCO X7 Pro, Android 16)

Captured on physical **POCO X7 Pro (`2412DPC0AG`, Android 16, `arm64-v8a`)**:

| 18-Category Add Grid | Multi-Profile Pairing | AC Remote (9 Rust Engines) | More AC Sheet (Capability-Gated) |
| :---: | :---: | :---: | :---: |
| ![Add 18 Categories](output/sprint-03/revision-02/evidence/01-add-18-categories.png) | ![Pair Multi-Profile](output/sprint-03/revision-02/evidence/02-pair-multi-profile.png) | ![AC Remote](output/sprint-03/revision-02/evidence/03-ac-remote-main.png) | ![AC More Sheet](output/sprint-03/revision-02/evidence/04-ac-remote-more-sheet.png) |

| Saved Remotes 2-Col Grid | Category Remote (`LG TV`) | Manual IR Lab (18 Categories) | Smart Home Dashboard |
| :---: | :---: | :---: | :---: |
| ![Home Grid](output/sprint-03/revision-02/evidence/05-home-saved-remotes-grid.png) | ![LG TV](output/sprint-03/revision-02/evidence/06-category-remote-tv.png) | ![Manual IR Lab](output/sprint-03/revision-02/evidence/07-manual-ir-lab.png) | ![Home](output/sprint-03/revision-01/evidence/01-home-dashboard.png) |

---

## Architecture & Room v4 Schema

```mermaid
flowchart TD
    UI["Jetpack Compose 5-Tab UI (Home / Energy / Smart / AI / Settings)"] --> VM["ViewModels & StateFlow"]
    VM --> AI["core:ai (LiteRtAiEngine + RemoteToolExecutor)"]
    VM --> STT["core:speech (ID / EN Push-to-Talk)"]
    VM --> IOT["core:iot (UniversalDeviceDispatcher, Tuya LAN 3.1-3.5, EnergyEngine, AutomationScheduler, Keystore Vault)"]
    VM --> IR["core:remote (IrDispatcher + 48 Flipper-IRDB + 14 AC Catalog)"]
    VM --> DB["core:database (Room v4 + DataStore Preferences)"]
    AI --> IOT
    AI --> IR
    IOT --> IR
    IR --> BRIDGE["core:nativebridge (JNI ABI v1 / EncodeAcStateV2)"]
    IOT --> BRIDGE
    BRIDGE --> RUST["native/ir-jni + ir-core (9 AC Encoders, Kaseikyo/SIRC/JVC, Tuya CRC32/Frame Validator, Energy Integrator)"]
```

Room `v4` (`MIGRATION_3_4` in `core/database/schemas/.../4.json`) extends `v3` by persisting full AC desired state columns (`horizontal_swing`, `airflow_direction`, `timer_minutes`, `sleep_mode`, `turbo_mode`, `eco_mode`, `quiet_mode`, `display_led_on`, `last_commanded_summary`) on `desired_states` alongside all Smart Home / Energy / Automation tables.

---

## Build & Verification Commands

Prerequisites: JDK 17, Android SDK (`compileSdk 36`, NDK `28.0.13004108`), stable Rust toolchain, and `cargo-ndk`.

```powershell
# 1. Rust core & JNI checks
cd native
cargo fmt --all -- --check
cargo test --workspace --locked
cargo clippy --workspace --all-targets --locked -- -D warnings

# 2. Android module unit tests, lint, Debug APK, and R8 Release APK
cd ..
.\gradlew.bat test testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease

# 3. Connected instrumentation tests on physical Android device (e.g. POCO X7 Pro)
$env:ANDROID_SERIAL="QSWSEMRKNFZ9LJRC"
.\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

### Importing Optional Gemma 4 E2B IT Weights (Offline AI)

1. Download a compatible `gemma-4-E2B-it-litert-lm` `.litertlm` bundle from [Hugging Face](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) (`~1.5–2.5 GB`, subject to Google Gemma Terms of Use).
2. Open **RemotePlus → AI (or Settings) → Select `.litertlm` file**.
3. RemotePlus checks internal storage, copies the bundle atomically into app-private files, verifies SHA-256, and initializes LiteRT-LM locally.

---

## Documentation, Security & Verification Reports

- **Sprint 03 Rev 02 (Mi Remote IR Parity):**
  - [output/sprint-03/revision-02/summary.md](output/sprint-03/revision-02/summary.md)
  - [output/sprint-03/revision-02/checklist.md](output/sprint-03/revision-02/checklist.md)
  - [output/sprint-03/revision-02/test-results.md](output/sprint-03/revision-02/test-results.md)
  - [output/sprint-03/revision-02/feature-parity-matrix.md](output/sprint-03/revision-02/feature-parity-matrix.md)
  - [output/sprint-03/revision-02/device-compatibility.md](output/sprint-03/revision-02/device-compatibility.md)
  - [output/sprint-03/revision-02/screen-coverage.md](output/sprint-03/revision-02/screen-coverage.md)
  - [output/sprint-03/revision-02/MANUAL_GUIDE.md](output/sprint-03/revision-02/MANUAL_GUIDE.md)
- **Sprint 03 Rev 01 (Smart Home IoT Baseline):** [output/sprint-03/revision-01/summary.md](output/sprint-03/revision-01/summary.md)
- **Sprint 03 IR Baseline:** [output/sprint-03/summary.md](output/sprint-03/summary.md)
- **Security Policy & Notices:** [SECURITY.md](SECURITY.md) | [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

---

## Current Verification Status

- **Offline Rust (`18` `ir-core` + `2` `ir-jni` = `20`), JVM Unit Tests (`82` debug + `82` release), OpenSpec (`5/5`), Room `v1->v4` (`5/5`), Keystore AES-GCM (`1/1`), POCO X7 Pro Consumer IR & Mi Remote 18-Category UI (`13` passed, `1` non-IR skipped), and R8 Release (`889 ms` cold launch / `0` crashes / `16 KB` ELF aligned):** `PASS`
- **External Physical Appliance IR Reception & Physical Tuya Smart Plug / Bulb LAN Actuation:** `BLOCKED` pending physical external receivers and Tuya LAN hardware endpoints in testbench.
- **On-Device `.litertlm` Token Generation:** `BLOCKED` until external model bundle is imported on physical phone.
- **Play Store / Signed Public Release Distribution:** Excluded from scope; release APK verification performed with temporary debug keystore deleted after smoke test.

---

## License & Author

**Copyright © 2026 Adrian Syah Abidin**

RemotePlus is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
