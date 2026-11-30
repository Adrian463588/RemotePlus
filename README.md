# RemotePlus

**Offline-first universal infrared remote (26 IR categories, 12,124 offline community profiles, 15 clean-room A/C engines), Manual IR Lab, Universal Smart Home IoT controller (9,097 device schemas across 10+ local LAN/Bridge transports), energy monitoring, bilingual speech-to-text, and multi-model Local AI (`Gemma 4 E2B IT` / SAF / Google AI Edge Gallery) for Android.**

[![License: GPL v3+](https://img.shields.io/badge/License-GPLv3%2B-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Platform-Android%20(minSdk%2026%2C%20targetSdk%2036)-green.svg)
![Core](https://img.shields.io/badge/Native%20Engine-Rust%20%2B%20JNI-orange.svg)

RemotePlus pairs a memory-safe Rust core (`native/ir-core` + `native/ir-jni`) with a modular Kotlin + Jetpack Compose Android client (`Material 3` hand-drawn paper & crayon aesthetic). It runs entirely offline on local Wi-Fi and built-in Android IR hardware without cloud relays, analytics telemetry, subscriptions, or bundled AI weights.

---

## Core Features

1. **Unified Universal Infrared Remote & Full-State A/C Checksums (26 Categories, 12,124 Profiles)**
   - Covers all core Mi Remote IR categories (`Mi TV / Mi Box`, `TV`, `Set-top Box`, `AC`, `Fan`, `Smart Box`, `A/V Receiver`, `DVD / Blu-ray`, `Projector`, `Chinese Satellite TV`, `Camera`, `Soundbar`, `Home Theater`, `HDMI Switch`, `Lighting`, `Air Purifier`, `Water Heater / Heater`, `Custom IR Remote`) plus extended appliance categories (`Robot Vacuum`, `Humidifier`, `Fireplace`, `Speakers / Audio`, `Monitor / Display`, `VCR / Legacy Tape`, `Game Console`, `Car Multimedia`).
   - Packages a prebuilt gzipped indexed SQLite IR catalog (`core/remote/src/main/assets/unified_ir_catalog.db.gz`) containing **12,124** deduplicated community profiles (**458,118** Rust-validated signals across **2,448** brands from 10 audited `GPL-3.0-or-later`-compatible repositories), unpacked atomically into `noBackupFilesDir/catalog/` cleanly isolated from user Room data, alongside **172** legacy `.ir` assets and **19** native AC entries powered by **15 clean-room stateful Rust A/C encoders** (`LG 28-bit`, `LG2 Dual Inverter 28-bit 3200/9900 us`, `Coolix 24-bit`, `Midea 48-bit`, `Gree 64-bit`, `Kelvinator 64-bit`, `Daikin ARC433`, `Daikin2`, `Panasonic 27-byte Kaseikyo`, `Mitsubishi 144-bit`, `Sharp 13-byte`, `Samsung 14-byte`, `TCL/Hisense 112-bit`, `Haier 9-byte`, `Fujitsu 16-byte`) and extended consumer decoders/encoders (`NEC`, `NECext`, `NEC42`, `NEC42ext`, `LG32`, `Kaseikyo`, `Samsung32`, `Sony SIRC`, `Philips RC5/RC5X/RC6`, `JVC`, `Pioneer`, `RCA`, `Denon`, `Sanyo`, `Pronto Hex`, bounded `Raw`).
   - Features a clean Mi Remote 3-step `Category Grid -> Searchable Single Brand Selector -> Guided Test` pairing funnel (`AddDeviceScreen` & `PairDeviceScreen` with `< [Test Power] >`), ZIP-bomb-safe `.ir`/`.json`/`.girr`/`.zip`/SAF folder IR import & `.ir` export, normalized TV `*_arrow` D-pad keys, Water Heater confirmation prompts, `IrDispatcher` rapid-tap debounce, and Room `v7` + SAF persistence.
2. **Manual IR Lab, Guided Discovery & Custom Remote Editor (`Easy Mode`, `Advanced`, `Sequence`)**
   - Accessible via **Settings → Open Manual IR Lab** or **+ Add → Infrared → Open Manual IR Lab**.
   - Reports `ConsumerIrManager.hasIrEmitter()`, exact disjoint carrier intervals in Hz, and explicitly discloses `Optical wavelength: Not measured or configurable via Android APIs`.
   - Includes **Global IR Code Discovery Search** across unified SQLite + native AC profiles, **4-step Guided Discovery** (`Step 1..4 of 4`, live `kHz` waveform preview, `Prev`/`Retry`/`Skip`/`Pause`/`Stop`, secondary command verification), **Sequence Builder** (ordered IR signal steps + bounded `50..10000 ms` waits, `Run Sequence`/`Step`/`Stop`, session history), **Custom IR Remote Layout Editor** (`Add`/`Rename`/`Move`/`Remove`/`Reset` + SAF JSON export), and honest `UsbManager` IR-receiver gating.
3. **Universal Smart Home IoT Engine (`9,097` Device Schemas & `10+` Local Transports)**
   - Packages a prebuilt gzipped indexed SQLite IoT schema catalog (`core/iot/src/main/assets/unified_iot_catalog.db.gz`) containing **9,097** verified community device profiles (**38,454** DP/entity schemas across **1,840** manufacturers) plus custom `tuya-local` YAML/JSON/ZIP SAF import & export, completely separate from Room `v7` user devices and encrypted credentials.
   - Implements real local adapters and schema-driven `TuyaDynamicDpsCodec` across **Tuya LAN (`3.1`–`3.5`)**, **Shelly Gen1/Gen2/3 HTTP & RPC**, **Tasmota & OpenBeken HTTP**, **ESPHome REST / SSE**, **TP-Link Kasa TCP 9999**, **Sonoff DIY LAN 8081**, **Xiaomi MiIO UDP 54321 (32-char token)**, **Local MQTT & Zigbee2MQTT bridge**, and **Home Assistant Local REST/WS**, with explicit, honest protocol boundaries for Tapo KLAP / Matter uncommissioned fabrics / vendor cloud bridges (zero simulated control).
   - Dynamic Crayon controllers in `:feature:remote` adapt automatically to device category and entity capabilities: **Smart Plug** (`:feature:energy` 4-tab monitor), **Smart Bulb RGBCW** (Canvas HSV `CrayonColorWheelPicker` + `2700–6500 K` gradient slider + presets), **Smart Curtain** (animated `CurtainPreviewSketch` + non-wrapping `Open | Stop | Close` + position slider), **Robot Vacuum**, **Smart Thermostat**, **Sensors**, generic JSON-schema DP toggles/sliders, and mandatory confirmation interlocks for high-risk appliances (`SMART_DOOR_LOCK`, `SMART_GARAGE_DOOR`, `SMART_OVEN`, `WATER_HEATER`, `SMART_CIRCUIT_BREAKER`, `SMART_GAS_VALVE`, `EV_CHARGER`, `SMART_PUMP`).
   - Contextual pairing guides, bounded LAN discovery (`Tuya UDP 6666/6667`, `NSD/mDNS`, `SSDP`), Camera2 + `zxing-core` offline QR provisioning, RFC1918/loopback host allowlisting (`LanAddressValidator`), and **Android Keystore AES-256-GCM** secret encryption (`CredentialStore`) with zero plaintext secrets in Room or SAF backups.
4. **4-Tab Smart Plug Control & Energy Monitoring (`:feature:energy`)**
   - **Power** (side-by-side `Live power` + `Today` tiles and **2×2 `Quick controls` grid**), 6-mode **Timer** (`Countdown`, `Schedule`, `Circulate`, `Random`, `Inching` DP 44, `Astronomical` offline NOAA sunrise/sunset), **Electricity** (`Statistics` `< Prev / Next >` + `Operation Monitoring` 24h `TelemetryTrendChart`, PF, DP 26 fault state), and **Settings** (Threshold/Obs/Grace Smart Off + confirmed `Clear Power Data` + SAF CSV export).
5. **Automation Engine, Templates & Defense-in-Depth Child Lock (`:feature:automation`)**
   - **Tap-to-Run Scenes**, Recommended Local Templates, `1. IF Trigger -> 2. Conditions (ALL AND / ANY OR) -> 3. THEN Actions` builder (`DELAY_SECONDS`, `TRIGGER_SCENE`, `SEND_LOCAL_NOTIFICATION`, startup grace & stale telemetry guards), `AlarmManager` + 15-min `WorkManager` reconciliation + `BOOT_COMPLETED` recovery, and **Child Lock** (`BiometricPrompt` + salted SHA-256 PIN).
6. **Multi-Model Local AI (`Gemma 4 E2B IT` / Edge Gallery / Loopback Server) & Bilingual Push-to-Talk (`ID / EN`)**
   - Uses `com.google.ai.edge.litertlm:litertlm-android` (`0.13.1`) with resumable WorkManager HTTP `Range` download OR multi-model `.litertlm` SAF library switcher across `RemotePlus/models/` and external user-granted SAF folders (supporting Gemma 4 E2B IT, Gemma 3n, Qwen, or models exported from **Google AI Edge Gallery** `com.google.ai.edge.gallery`).
   - Adds optional loopback-only (`http://127.0.0.1:8080/v1`) OpenAI-compatible client (`LocalOpenAiServerAiClient`) for local Edge AI servers, backed by **31 allowlisted tools** (`RemoteToolExecutor`) enforcing confirmation interlocks for high-risk appliances, `1500 ms` duplicate suppression, `"Name (Room)"` disambiguation, and Room `v7` session persistence.
7. **Storage Access Framework Persistence, Diagnostics & Release Hardening**
   - First-launch **Workspace Folder** (`RemotePlus/{models,devices,profiles,automation,energy,ai/sessions,backups}`), **Settings → Hardware & Native Engine Diagnostics** + live **Open-source licenses & notices** attribution dialog, shared Compose permission & ActivityResult safety (`androidx.fragment:fragment-ktx:1.8.6`), zero startup permission prompts, global `cleartextTrafficPermitted="false"` (`network_security_config.xml` permitting loopback-only Edge AI HTTP), and `16 KB` ELF / `zipalign -P 16` R8 Release verification.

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

### Sprint 06 & Sprint 07 Highlights (POCO X7 Pro, Unified IR/IoT SQLite + Clean Crayon)

| Clean Crayon Home | 3-Step Mi Remote Funnel | LG + Dual Inverter (`LG2`) AC | Unified IoT Catalog (`9,097`) |
| :---: | :---: | :---: | :---: |
| ![Clean Home](output/sprint-06/evidence/02-home-clean-crayon.png) | ![Add IR Categories](output/sprint-06/evidence/03-add-ir-categories.png) | ![LG AC Brands](output/sprint-06/evidence/04-add-ir-ac-brands.png) | ![IoT Catalog 9097](output/sprint-07/evidence/01-iot-catalog-9097.png) |

| Smart Curtain (`Open \| Stop \| Close`) | Smart Bulb (`Color Wheel + K`) | AI Multi-Model & Edge Gallery | Settings Diagnostics & Licenses |
| :---: | :---: | :---: | :---: |
| ![Curtain Crayon](output/sprint-07/evidence/02-smart-curtain-crayon.png) | ![Bulb Color Wheel](output/sprint-07/evidence/03-smart-bulb-colorwheel.png) | ![AI Edge Gallery](output/sprint-06/evidence/06-ai-multi-model-edge-gallery.png) | ![Dataset Attributions](output/sprint-06/evidence/08-dataset-attributions.png) |

### Sprint 05 Critical Fixes, SAF Persistence & Clean Crayon Highlights (POCO X7 Pro, v0.5.0)

| Storage Onboarding | Persisted AC on Home | Pair Air Conditioner | Clean AI Onboarding |
| :---: | :---: | :---: | :---: |
| ![Onboarding](output/sprint-05/evidence/01-storage-onboarding.png) | ![Persisted Home](output/sprint-05/evidence/06-home-persisted-after-relaunch.png) | ![Pair AC](output/sprint-05/evidence/04-pair-ac-lg.png) | ![AI Clean](output/sprint-05/evidence/11-ai-assistant-clean.png) |

---

## Architecture & Room v7 Schema

```mermaid
flowchart TD
    UI["Jetpack Compose 5-Tab UI (Home / Energy / Smart / AI / Settings + Dynamic IoT Screens)"] --> VM["ViewModels & StateFlow"]
    VM --> AI["core:ai (LiteRtAiEngine + LocalOpenAiServerAiClient + Multi-Model SAF + 31 Tools)"]
    VM --> STT["core:speech (ID / EN Push-to-Talk)"]
    VM --> IOT["core:iot (UniversalDeviceDispatcher, unified_iot_catalog.db.gz [9,097], 10+ LAN/Bridge Transports, Keystore Vault)"]
    VM --> IR["core:remote (IrDispatcher + unified_ir_catalog.db.gz [12,124] + 19 Native AC Entries + 172 .ir Assets)"]
    VM --> DB["core:database (Room v7 MIGRATION_6_7 + SafWorkspaceManager + DataStore Preferences)"]
    AI --> IOT
    AI --> IR
    IOT --> IR
    IR --> BRIDGE["core:nativebridge (JNI ABI v1 / EncodeAcStateV2)"]
    IOT --> BRIDGE
    BRIDGE --> RUST["native/ir-jni + ir-core (15 AC Encoders, Consumer Protocols, Validate CLI, Tuya CRC32)"]
```

Room `v7` (`MIGRATION_6_7` in `core/database/schemas/.../7.json`) adds schema-driven IoT catalog metadata (`catalog_profile_key`, `protocol_family`, `schema_json`, `requires_high_risk_confirm`, and `dynamic_dp_values_json`) without destructive migration fallback, while keeping both prebuilt SQLite catalogs (`unified_ir_catalog.db.gz` and `unified_iot_catalog.db.gz`) isolated in `noBackupFilesDir/catalog/`.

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

- **Sprint 07 (Universal Smart Home IoT Catalog `9,097`, Multi-Protocol LAN, Dynamic Crayon Controllers & High-Risk Safety):**
  - [output/sprint-07/summary.md](output/sprint-07/summary.md) | [output/sprint-07/checklist.md](output/sprint-07/checklist.md) | [output/sprint-07/test-results.md](output/sprint-07/test-results.md)
  - [output/sprint-07/SECURITY_REVIEW.md](output/sprint-07/SECURITY_REVIEW.md) | [output/sprint-07/PERFORMANCE_REPORT.md](output/sprint-07/PERFORMANCE_REPORT.md) | [output/sprint-07/TEST_REPORT.md](output/sprint-07/TEST_REPORT.md)
  - [output/sprint-07/LICENSE_REPORT.md](output/sprint-07/LICENSE_REPORT.md) | [output/sprint-07/PROTOCOL_SUPPORT_MATRIX.md](output/sprint-07/PROTOCOL_SUPPORT_MATRIX.md) | [openspec/changes/sprint-07-universal-iot-profiles/proposal.md](openspec/changes/sprint-07-universal-iot-profiles/proposal.md)
- **Sprint 06 (Unified IR Database `12,124`, 15 Rust AC Engines, Multi-Model Edge Gallery SAF & Clean Crayon UI):**
  - [output/sprint-06/summary.md](output/sprint-06/summary.md) | [output/sprint-06/checklist.md](output/sprint-06/checklist.md) | [output/sprint-06/test-results.md](output/sprint-06/test-results.md)
  - [output/sprint-06/SECURITY_REVIEW.md](output/sprint-06/SECURITY_REVIEW.md) | [output/sprint-06/PERFORMANCE_REPORT.md](output/sprint-06/PERFORMANCE_REPORT.md) | [output/sprint-06/TEST_REPORT.md](output/sprint-06/TEST_REPORT.md)
  - [output/sprint-06/DATASET_LICENSE_REPORT.md](output/sprint-06/DATASET_LICENSE_REPORT.md) | [output/sprint-06/PROTOCOL_SUPPORT_MATRIX.md](output/sprint-06/PROTOCOL_SUPPORT_MATRIX.md) | [openspec/changes/sprint-06-unified-ir-edge-ai-redesign/proposal.md](openspec/changes/sprint-06-unified-ir-edge-ai-redesign/proposal.md)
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

- **Offline Rust (`21` `ir-core` + `3` `ir-jni` = `24` tests, `fmt`, `clippy --all-targets -- -D warnings`), JVM Unit Tests (`81` XML suites / `249` executions: `41` debug suites/`126` tests + `40` release suites/`123` tests, `0` failed, `0` skipped via `:core:model:test testDebugUnitTest testReleaseUnitTest`), OpenSpec (`11/11` strict), `:app:lintDebug`, Room `v1->v7` (`10/10`), Keystore AES-GCM (`1/1`), POCO X7 Pro `:app` UI & End-to-End Tests (`25` XML cases: `24` passed including `Sprint06And07EndToEndAndroidTest`, `TuyaParityAndroidTest`, `Sprint05FixesAndPermissionsAndroidTest`, `Sprint04ContinuationAndroidTest`, `Sprint04UiRedesignAndroidTest`, `Sprint03EndToEndAndroidTest`, `MiRemoteParityAndroidTest`, `TvPairingAndRemoteAndroidTest`; `1` expected non-IR skip `actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`; `0` failed), Live Onboarding / Unified IR & IoT SQLite / Curtain & Bulb / Diagnostics & Attribution / Logcat Checks (`CRASH_OR_ANR_COUNT=0`), Debug APK (`114,488,954` B), and R8 Release (`87,131,805` B, `zipalign -c -P 16` exit `0`, all 6 `arm64-v8a` `.so` `16384` `PT_LOAD` aligned):** `PASS`
- **External Physical Appliance IR Reception & Live Physical LAN Smart Device Hardware Actuation:** `BLOCKED` pending external physical IR receivers and live subnet devices on the test desk (verified via 15 clean-room Rust AC encoders, hardware `ConsumerIrManager` transmission on POCO X7 Pro, and loopback `UniversalDeviceDispatcher` tests).
- **On-Device `.litertlm` Token Generation & Loopback Edge AI Server:** `BLOCKED` until external model weights (`.litertlm` in `RemotePlus/models/` / Edge Gallery SAF) or a local loopback server (`http://127.0.0.1:8080/v1`) are provisioned on the physical device.
- **GitHub Release & Signing Boundary:** Google Play Store excluded per spec; unsigned R8 pre-releases (`zipalign -P 16` + `SHA256SUMS.txt`) are published via GitHub Actions unless `ANDROID_KEYSTORE_*` secrets are configured.

---

## License & Author

**Copyright © 2026 Adrian Syah Abidin**

RemotePlus is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
