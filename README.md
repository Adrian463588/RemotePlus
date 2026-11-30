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
   - Bundles **172** SHA-256 verified `CC0-1.0` Flipper-IRDB universal profiles (170 expanded category `.ir` assets + 2 legacy TV profiles) plus **14** A/C catalog entries powered by **9 clean-room stateful Rust A/C encoders** (`LG 28-bit`, `Coolix 24-bit`, `Gree 64-bit`, `Daikin ARC433`, `Panasonic 27-byte Kaseikyo`, `Mitsubishi 144-bit`, `Sharp 13-byte`, `Samsung 14-byte`, `TCL/Hisense 112-bit`), alongside `NEC`/`NECext`, `Kaseikyo`, `Samsung32`, `Sony SIRC` (3-burst repeat), `Philips RC5/RC6`, `JVC`, and bounded `Raw`.
   - Includes strict `(category + brand)` pairing with a clean `< [Test Power] >` stepper, normalized TV `*_arrow` D-pad keys, Save-to-Home return with stale filter reset, capability-gated AC controls (`More AC Controls` + `Timer` sheets), Water Heater confirmation prompts, `IrDispatcher` rapid-tap debounce + async inter-frame cooldown, and Room `v6` + SAF persistence.
2. **Manual IR Lab, Guided Discovery & Custom Remote Editor (`Easy Mode`, `Advanced`, `Sequence`)**
   - Accessible via **Settings → Open Manual IR Lab** or **+ Add → Infrared → Open Manual IR Lab**.
   - Reports `ConsumerIrManager.hasIrEmitter()`, exact disjoint carrier intervals in Hz, and explicitly discloses `Optical wavelength: Not measured or configurable via Android APIs`.
   - Includes **Global IR Code Discovery Search** across bundled Flipper-IRDB + native AC profiles, **4-step Guided Discovery** (`Step 1..4 of 4`, live `kHz` waveform preview, `Prev`/`Retry`/`Skip`/`Pause`/`Stop`, secondary command verification), **Sequence Builder** (ordered IR signal steps + bounded `50..10000 ms` waits, `Run Sequence`/`Step`/`Stop`, session history), **Custom IR Remote Layout Editor** (`Add`/`Rename`/`Move`/`Remove`/`Reset` + SAF JSON export while keeping bundled presets immutable), and honest `UsbManager` IR-receiver gating.
3. **Local Smart Home IoT Control (`Tuya LAN v3.1–v3.5`, `MQTT`, `Home Assistant LAN`)**
   - Tuya-style Smart Home dashboard with `Favorites | All | Unassigned` tabs, a 5-item `+ Add` dropdown (`Add Device`, `Create Automation`, `Create Tap-to-Run`, `Add Card`, `Scan QR Code`), customizable dashboard cards (`Add Card`), honest offline `Indoor Environment` telemetry (shows `No local sensor paired` without fabricating weather), `Ask Local AI` shortcut bar, device availability badges (`Online`, `Offline`, `Connecting...`, `Unavailable`), favorites, and high-risk confirmation for `SMART_PUMP` / pump loads.
   - Contextual **Protocol-Specific Pairing Guides** (`Tuya Wi-Fi EZ/AP`, `Local MQTT`, `Home Assistant LAN`) + honest BLE/Matter capability disclosure inside `AddDeviceScreen`, bounded LAN discovery (`Tuya UDP 6666/6667`, `NSD/mDNS`, `SSDP`), on-demand Camera2 + `zxing-core` offline QR provisioning (`remoteplus://pair?...` and JSON with honest `MT:` Matter rejection), and RFC1918/loopback validation (`LanAddressValidator`).
   - `TuyaLocal` (`3.1`, `3.3`, `3.4` session HMAC-SHA256, `3.5` 6699 AES-GCM) and SAF JSON credential import, with all `localKey` / broker secrets / bearer tokens encrypted at rest in **Android Keystore AES-256-GCM** (`CredentialStore`) and never stored in Room SQLite.
   - Multi-home / Room organization and **Device Groups** for simultaneous multi-bulb/multi-device control and scheduling.
4. **4-Tab Smart Plug Control & Energy Monitoring (`:feature:energy`)**
   - Organizes smart plugs into 4 tabs: **Power** (side-by-side `Live power` + `Today` tiles and **2×2 `Quick controls` grid** for `Schedule`, `Countdown`, `Child lock`, and `Smart Off`), 6-mode `Timer` (`Countdown`, `Schedule`, `Circulate`, `Random`, `Inching` DP 44, `Astronomical` offline NOAA sunrise/sunset with persisted coordinates), 2-subtab `Electricity` (`Statistics` with `< Prev / Next >` historical navigation + interactive bar chart tooltips + `Today`/`Month` kWh, and `Operation Monitoring` with 24h `TelemetryTrendChart`, PF, Min/Avg/Max W, active minutes, and DP 26 fault status), and 5-section `Settings` (including Smart Off **Threshold (`W`) / Obs (`min`) / Grace (`min`, `0..60`)** with stale-telemetry rejection & high-risk pump warnings).
   - Displays live Watt (`W`), Voltage (`V`), Current (`mA`), and Cumulative `kWh` (non-metering plugs show `—`; never fabricated), submeter non-double-counting, and timezone-aware SAF CSV export.
5. **Automation Engine, Templates & Defense-in-Depth Child Lock (`:feature:automation`)**
   - **Tap-to-Run Scenes**, **Recommended Local Templates** (`Evening Living Room Lights`, `Sunset Porch`, `Overcharge Cutoff`, `Safe Water Pump Timer`), and a structured `1. IF Trigger -> 2. Conditions (ALL AND / ANY OR) -> 3. THEN Actions` builder supporting `DELAY_SECONDS`, `TRIGGER_SCENE`, `SEND_LOCAL_NOTIFICATION`, startup grace period + stale telemetry guard on `OVERCHARGE_CUTOFF`, and live conflict advisories via `AlarmManager` + 15-min `WorkManager` reconciliation + `BOOT_COMPLETED` recovery.
   - **Child Lock Security:** Distinct **Physical Button Lock** (Tuya DP 41, disclosing hardware firmware 4-press/power-cycle override behavior), **App Child Lock** (`BiometricPrompt` + salted SHA-256 PIN across UI, Scenes, and AI), and **Anti Rapid-Tap** per-plug cooldown.
6. **Local Agentic AI (`Gemma 4 E2B IT`) & Bilingual Push-to-Talk (`ID / EN`)**
   - Uses `com.google.ai.edge.litertlm:litertlm-android` (`0.13.1`) with one-click resumable `WorkManager` download (`LocalModelDownloader`, HTTP `Range`, SHA-256 verification, Pause/Resume/Cancel/Retry) OR manual SAF `.litertlm` import into `RemotePlus/models/` (no weights bundled in repo/APK).
   - Allowlisted `RemoteToolExecutor` exposes **31 typed tools** across all 9 AC protocols, IR key normalization, IR catalog search, Water Heater safety confirmation, Smart Plugs, Smart Off proposals, pairing guidance, Room Groups, live wattage, energy usage queries, scenes, `1500 ms` identical-call deduplication (`DUPLICATE_SUPPRESSED`), `"Name (Room)"` disambiguation chips, `ActionFeedbackCard` verification without raw JSON, dynamic Room prompt suggestions, streaming token replies with `Stop` / `Regenerate` / `New chat` / `Clear session`, and Room `v6` chat history persistence.
7. **Storage Access Framework Persistence, Stability & Release Hardening**
   - First-launch **Workspace Folder** onboarding (`RemotePlus/{models,devices,profiles,automation,energy,ai/sessions,backups}`) with atomic checksummed sync/restore and Android Keystore key isolation (LAN secrets never exported in plaintext).
   - Shared Compose permission & ActivityResult safety (`androidx.fragment:fragment-ktx:1.8.6` pinning eliminating `requestCode` overflow crashes, `Context.findActivity()` unwrapping, `ON_RESUME` permission sync, guarded Camera2 YUV QR buffer decoding & lifecycle release).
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
| ![Home Grid](output/sprint-03/revision-02/evidence/05-home-saved-remotes-grid.png) | ![LG TV](output/sprint-03/revision-02/evidence/06-category-remote-tv.png) | ![Manual IR Lab](output/sprint-03/revision-02/evidence/07-manual-ir-lab.png) | ![Home](output/sprint-03/revision-03/evidence/screenshots/01-home-tuya-dashboard.png) |

| Home `+ Add` Menu | Offline Scan QR | Smart Plug `Timer` (Solar) | Plug `Operation Monitoring` |
| :---: | :---: | :---: | :---: |
| ![Add Menu](output/sprint-03/revision-03/evidence/screenshots/02-home-add-dropdown.png) | ![Scan QR](output/sprint-03/revision-03/evidence/screenshots/03-scan-qr-offline.png) | ![Plug Timer](output/sprint-03/revision-03/evidence/screenshots/04-smart-plug-4tab-timer.png) | ![Plug Stats](output/sprint-03/revision-03/evidence/screenshots/05-smart-plug-electricity.png) |

### Sprint 04 UI/UX Redesign Highlights (POCO X7 Pro, Paper Light & Slate Dark)

| Redesigned Home (`Paper`) | Single-Viewport AC Remote | 4-Tab Smart Plug (`108dp` Power) | Pinned AI Composer (`adjustResize`) |
| :---: | :---: | :---: | :---: |
| ![Home Light](output/sprint-04/evidence/after/14-home-light.png) | ![AC Remote Dark](output/sprint-04/evidence/after/06-ac-remote-dark.png) | ![Smart Plug Dark](output/sprint-04/evidence/after/08-smart-plug-4tabs-dark.png) | ![AI IME Dark](output/sprint-04/evidence/after/12-ai-ime-dark.png) |

### Sprint 04 Continuation Highlights (POCO X7 Pro)

| IR Lab Guided Waveform | IR Lab Sequence Builder | Plug 2×2 Quick Controls (`Pompa Air`) | AI Dynamic Prompts & IME |
| :---: | :---: | :---: | :---: |
| ![IR Lab Easy](output/sprint-04/revision-01/evidence/01-ir-lab-easy-light.png) | ![IR Lab Sequence](output/sprint-04/revision-01/evidence/03-ir-lab-sequence.png) | ![Plug Quick Controls](output/sprint-04/revision-01/evidence/05-smart-plug-power-light.png) | ![AI IME Dynamic](output/sprint-04/revision-01/evidence/07-assistant-ime-light.png) |

### Sprint 05 Critical Fixes, SAF Persistence & Clean Crayon Highlights (POCO X7 Pro, v0.5.0)

| Storage Onboarding | Persisted AC on Home | Pair Air Conditioner | Clean AI Onboarding |
| :---: | :---: | :---: | :---: |
| ![Onboarding](output/sprint-05/evidence/01-storage-onboarding.png) | ![Persisted Home](output/sprint-05/evidence/06-home-persisted-after-relaunch.png) | ![Pair AC](output/sprint-05/evidence/04-pair-ac-lg.png) | ![AI Clean](output/sprint-05/evidence/11-ai-assistant-clean.png) |

---

## Architecture & Room v6 Schema

```mermaid
flowchart TD
    UI["Jetpack Compose 5-Tab UI (Home / Energy / Smart / AI / Settings)"] --> VM["ViewModels & StateFlow"]
    VM --> AI["core:ai (LiteRtAiEngine + LocalModelDownloader + 31 Tools)"]
    VM --> STT["core:speech (ID / EN Push-to-Talk)"]
    VM --> IOT["core:iot (UniversalDeviceDispatcher, Tuya LAN 3.1-3.5, SolarCalculator, EnergyEngine, AutomationScheduler, Keystore Vault)"]
    VM --> IR["core:remote (IrDispatcher + 172 Flipper-IRDB + 14 AC Catalog)"]
    VM --> DB["core:database (Room v6 + SafWorkspaceManager + DataStore Preferences)"]
    AI --> IOT
    AI --> IR
    IOT --> IR
    IR --> BRIDGE["core:nativebridge (JNI ABI v1 / EncodeAcStateV2)"]
    IOT --> BRIDGE
    BRIDGE --> RUST["native/ir-jni + ir-core (9 AC Encoders, Kaseikyo/SIRC/JVC, Tuya CRC32/Frame Validator, Energy Integrator)"]
```

Room `v6` (`MIGRATION_5_6` in `core/database/schemas/.../6.json`) extends `v5` with `ai_sessions` and `ai_messages` chat history tables, synchronized alongside portable workspace data into user-selected `RemotePlus/` SAF storage folders (`SafWorkspaceManager`).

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

- **Sprint 05 (v0.5.0 — SAF Persistence, One-Click Local AI, Expanded IR Catalog, Permission Fixes & Clean Crayon UI):**
  - [output/sprint-05/summary.md](output/sprint-05/summary.md)
  - [output/sprint-05/checklist.md](output/sprint-05/checklist.md)
  - [output/sprint-05/test-results.md](output/sprint-05/test-results.md)
  - [openspec/changes/sprint-05-critical-fixes-saf-ai-ui/proposal.md](openspec/changes/sprint-05-critical-fixes-saf-ai-ui/proposal.md)
- **Sprint 04 Rev 01 (Continuation — Agentic AI, IR Lab Sequence & Search, Smart Off Grace, Pairing Guides):**
  - [output/sprint-04/revision-01/summary.md](output/sprint-04/revision-01/summary.md)
  - [output/sprint-04/revision-01/checklist.md](output/sprint-04/revision-01/checklist.md)
  - [output/sprint-04/revision-01/test-results.md](output/sprint-04/revision-01/test-results.md)
  - [output/sprint-04/revision-01/screen-coverage.md](output/sprint-04/revision-01/screen-coverage.md)
  - [output/sprint-04/revision-01/feature-parity-matrix.md](output/sprint-04/revision-01/feature-parity-matrix.md)
  - [output/sprint-04/revision-01/device-capability-matrix.md](output/sprint-04/revision-01/device-capability-matrix.md)
  - [output/sprint-04/revision-01/ai-tool-registry.md](output/sprint-04/revision-01/ai-tool-registry.md)
  - [output/sprint-04/revision-01/MANUAL_GUIDE.md](output/sprint-04/revision-01/MANUAL_GUIDE.md)
- **Sprint 04 (UI/UX Redesign, Anti-AI Slop & Full IR / Tuya Regression):**
  - [output/sprint-04/summary.md](output/sprint-04/summary.md)
  - [output/sprint-04/checklist.md](output/sprint-04/checklist.md)
  - [output/sprint-04/test-results.md](output/sprint-04/test-results.md)
  - [output/sprint-04/screen-coverage.md](output/sprint-04/screen-coverage.md)
  - [output/sprint-04/feature-parity-matrix.md](output/sprint-04/feature-parity-matrix.md)
  - [output/sprint-04/MANUAL_GUIDE.md](output/sprint-04/MANUAL_GUIDE.md)
- **Sprint 03 Rev 03 (Tuya Smart Life Feature Parity & IoT Regression):**
  - [output/sprint-03/revision-03/summary.md](output/sprint-03/revision-03/summary.md)
  - [output/sprint-03/revision-03/checklist.md](output/sprint-03/revision-03/checklist.md)
  - [output/sprint-03/revision-03/test-results.md](output/sprint-03/revision-03/test-results.md)
  - [output/sprint-03/revision-03/tuya-parity-matrix.md](output/sprint-03/revision-03/tuya-parity-matrix.md)
  - [output/sprint-03/revision-03/screen-coverage.md](output/sprint-03/revision-03/screen-coverage.md)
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

- **Offline Rust (`18` `ir-core` + `2` `ir-jni` = `20` tests, `fmt`, `clippy`), JVM Unit Tests (`72` XML suites / `218` tests: `109` debug + `109` release, `0` failed, `0` skipped via `:core:model:test testDebugUnitTest testReleaseUnitTest`), OpenSpec (`9/9`), `:app:lintDebug`, Room `v1->v6` (`8/8`), Keystore AES-GCM (`1/1`), POCO X7 Pro `:app` UI & Parity Tests (`22` total: `21` passed including `Sprint05FixesAndPermissionsAndroidTest`, `Sprint04ContinuationAndroidTest`, `Sprint04UiRedesignAndroidTest`, `Sprint03EndToEndAndroidTest`, `MiRemoteParityAndroidTest`, `TvPairingAndRemoteAndroidTest`, `TuyaParityAndroidTest`; `1` expected non-IR skip on physical IR phone; `0` failed), Live SAF/Camera/BLE/Force-Stop Persistence Checks (zero Logcat crashes), and R8 Release (`56,106,248` B, `zipalign -c -P 16` exit `0`, all 6 `arm64-v8a` `.so` `16384` `PT_LOAD` aligned):** `PASS`
- **External Physical Appliance IR Reception & Live Physical Tuya Smart Plug / Bulb LAN Actuation:** `BLOCKED` pending physical external IR targets and Tuya port-6668 hardware on the local subnet (verified via clean-room encoders, hardware `ConsumerIrManager` transmission on POCO X7 Pro, and loopback `UniversalDeviceDispatcher`).
- **On-Device `.litertlm` Token Generation:** `BLOCKED` until external `gemma-4-E2B-it-litert-lm` weights (~2.41 GB) are downloaded in-app or imported via SAF on the physical phone.
- **GitHub Release & Signing Boundary:** Google Play Store excluded per spec; unsigned R8 pre-releases (`zipalign -P 16` + `SHA256SUMS.txt`) are published via GitHub Actions unless `ANDROID_KEYSTORE_*` secrets are configured.

---

## License & Author

**Copyright © 2026 Adrian Syah Abidin**

RemotePlus is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
