# RemotePlus

**Offline-first universal infrared remote, Manual IR Lab, Local Smart Home IoT controller (Tuya LAN / MQTT / Home Assistant), energy monitoring, bilingual speech-to-text, and local AI assistant (`Gemma 4 E2B IT`) for Android.**

[![License: GPL v3+](https://img.shields.io/badge/License-GPLv3%2B-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Platform-Android%20(minSdk%2026%2C%20targetSdk%2036)-green.svg)
![Core](https://img.shields.io/badge/Native%20Engine-Rust%20%2B%20JNI-orange.svg)

RemotePlus pairs a memory-safe Rust core (`native/ir-core` + `native/ir-jni`) with a modular Kotlin + Jetpack Compose Android client (`Material 3` hand-drawn paper aesthetic). It runs entirely offline on local Wi-Fi and built-in Android IR hardware without cloud relays, analytics telemetry, subscriptions, or bundled AI weights.

---

## Core Features

1. **Universal Infrared Remote & Full-State A/C Checksums (15 Categories)**
   - Covers all 15 PRD device categories (`AC`, `TV`, `Fan`, `Set-top Box`, `Projector`, `DVD / Blu-ray`, `AV Receiver`, `Soundbar`, `HDMI Switch`, `Camera`, `Smart Box`, `Lighting`, `Air Purifier`, `Heater / Water Heater`, and `Custom IR Remote`).
   - Bundles 16 SHA-256 verified `CC0-1.0` starter profiles from `Lucaslhm/Flipper-IRDB` plus clean-room stateful Rust A/C encoders (`LG AC 28-bit` nibble checksum and `Coolix AC 24-bit` complementary bytes).
   - Separates desired A/C state (`DesiredAcState`) from durable `command_receipts` (`SENT_UNVERIFIED` / `FAILED`).
2. **Manual IR Lab & Calibration (`Easy` & `Advanced`)**
   - Accessible via **Settings → Open Manual IR Lab** or **+ Add → Infrared → Open Manual IR Lab**.
   - Reports `ConsumerIrManager.hasIrEmitter()`, exact disjoint carrier intervals in Hz, and explicitly discloses `Optical wavelength: Not measured or configurable via Android APIs`.
   - Includes Easy Mode (1s cooldown, 20-test session cap), Advanced Mode (disjoint-validated carrier slider + 8 protocols/Raw + live `µs` waveform canvas + SAF JSON import/export), and honest `UsbManager` IR-receiver gating.
3. **Local Smart Home IoT Control (`Tuya LAN v3.1–v3.5`, `MQTT`, `Home Assistant LAN`)**
   - Bounded LAN discovery (`Tuya UDP 6666/6667`, `NSD/mDNS`, `SSDP`) and RFC1918/loopback validation (`LanAddressValidator`) blocking public internet hosts.
   - `TuyaLocal` (`3.1`, `3.3`, `3.4` session HMAC-SHA256, `3.5` 6699 AES-GCM), verified DPS profiles (`TUYA_PLUG_METERING_V1`, `TUYA_PLUG_BASIC`, `TUYA_BULB_RGBCW`), and SAF JSON credential import.
   - All `localKey` / broker secrets / bearer tokens are encrypted at rest with **Android Keystore AES-256-GCM** (`CredentialStore`) and never stored in Room SQLite.
   - Multi-home / Room organization and **Device Groups** (e.g., controlling multiple Living Room bulbs together for ON/OFF, brightness, or dusk-to-dawn schedules).
4. **Energy Monitoring & Cost Estimation (`:feature:energy`)**
   - Displays live Watt (`W`), Voltage (`V`), Current (`mA`), and Cumulative `kWh` (non-metering plugs show `—`; never fabricated).
   - Computes hardware cumulative deltas (safe counter-reset handling) or gap-aware trapezoidal Watt integration across **Day / Week / Month / Year** bar charts, user-configured IDR/kWh tariff estimates, submeter non-double-counting, and timezone-aware SAF CSV export.
5. **Automation Engine & Defense-in-Depth Child Lock (`:feature:automation`)**
   - **Tap-to-Run Scenes** and persistent **Automation Rules** (`Schedule M–S`, `Countdown`, `Auto-Off`, `Circulate`, `Overcharge Cutoff <3W/40m`, `Power Overload Guard`) via `AlarmManager` + 15-min `WorkManager` reconciliation + `BOOT_COMPLETED` recovery and `SKIP_STALE_ON` guard.
   - **Child Lock Security:** Distinct **Physical Button Lock** (Tuya DP 41), **App Child Lock** (`BiometricPrompt` + salted SHA-256 PIN across UI, Scenes, and AI), and **Anti Rapid-Tap** per-plug cooldown.
6. **Local Agentic AI (`Gemma 4 E2B IT`) & Bilingual Push-to-Talk (`ID / EN`)**
   - Uses `com.google.ai.edge.litertlm:litertlm-android` (`0.13.1`) with SAF `.litertlm` model import (no weights bundled in repo/APK).
   - 11-tool allowlisted `RemoteToolExecutor` supports IR, Smart Plugs, Room Groups, live wattage, energy usage queries, scenes, and schedule proposals requiring explicit user confirmation in UI (AI is strictly blocked from disabling Child Lock).
7. **Release Hardening & Security**
   - Zero startup runtime permission popups; zero automatic App Settings redirects.
   - `networkSecurityConfig` enforces `cleartextTrafficPermitted="false"`; R8 minification & resource shrinking verified on physical Android 16 ARM64 hardware (`16 KB` ELF `PT_LOAD` and `zipalign -P 16` aligned).

---

## Live Physical Device Screenshots (POCO X7 Pro, Android 16)

Captured on physical **POCO X7 Pro (`2412DPC0AG`, Android 16, `arm64-v8a`)**:

| Home Dashboard | Energy Monitor | Smart Automation |
| :---: | :---: | :---: |
| ![Home](output/sprint-03/revision-01/evidence/01-home-dashboard.png) | ![Energy](output/sprint-03/revision-01/evidence/02-energy-monitor.png) | ![Smart](output/sprint-03/revision-01/evidence/03-smart-automation.png) |

| Local AI Assistant | Tools & Settings | Wi-Fi / LAN Add Device | Manual IR Lab (Live IR Hardware) |
| :---: | :---: | :---: | :---: |
| ![AI](output/sprint-03/revision-01/evidence/04-ai-assistant.png) | ![Settings](output/sprint-03/revision-01/evidence/05-tools-settings.png) | ![Add IoT](output/sprint-03/revision-01/evidence/06-add-device-iot-lan.png) | ![Manual IR Lab](output/sprint-03/revision-01/evidence/07-manual-ir-lab.png) |

---

## Architecture & Room v3 Schema

```mermaid
flowchart TD
    UI["Jetpack Compose 5-Tab UI (Home / Energy / Smart / AI / Settings)"] --> VM["ViewModels & StateFlow"]
    VM --> AI["core:ai (LiteRtAiEngine + 11-Tool RemoteToolExecutor)"]
    VM --> STT["core:speech (ID / EN Push-to-Talk)"]
    VM --> IOT["core:iot (UniversalDeviceDispatcher, Tuya LAN 3.1-3.5, EnergyEngine, AutomationScheduler, Keystore Vault)"]
    VM --> IR["core:remote (IrDispatcher + 15-Category Flipper-IRDB Catalog)"]
    VM --> DB["core:database (Room v3 + DataStore Preferences)"]
    AI --> IOT
    AI --> IR
    IOT --> IR
    IR --> BRIDGE["core:nativebridge (JNI ABI v1)"]
    IOT --> BRIDGE
    BRIDGE --> RUST["native/ir-jni + ir-core (IR Encoders, Tuya CRC32/Frame Validator, Energy Integrator)"]
```

Room `v3` (`Migration(2, 3)` in `core/database/schemas/.../3.json`) extends `v2` (`paired_devices`, `custom_profiles`, `desired_states`, `command_receipts`, `model_metadata`) with `homes`, `home_rooms`, `device_groups`, `iot_devices` (alias `credential_ref` only — zero plaintext keys), `iot_device_states`, `energy_samples`, `energy_aggregates`, `automation_rules`, `scenes`, and `execution_logs`.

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

- **Sprint 03 Rev 01 Guide & Reports:**
  - [output/sprint-03/revision-01/summary.md](output/sprint-03/revision-01/summary.md)
  - [output/sprint-03/revision-01/checklist.md](output/sprint-03/revision-01/checklist.md)
  - [output/sprint-03/revision-01/test-results.md](output/sprint-03/revision-01/test-results.md)
  - [output/sprint-03/revision-01/device-compatibility.md](output/sprint-03/revision-01/device-compatibility.md)
  - [output/sprint-03/revision-01/screen-coverage.md](output/sprint-03/revision-01/screen-coverage.md)
  - [output/sprint-03/revision-01/MANUAL_GUIDE.md](output/sprint-03/revision-01/MANUAL_GUIDE.md)
- **Sprint 03 IR Baseline Summary:** [output/sprint-03/summary.md](output/sprint-03/summary.md)
- **Security Policy & Notices:** [SECURITY.md](SECURITY.md) | [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

---

## Current Verification Status

- **Offline Unit Tests, Rust Tests/Clippy, Room `v1->v2->v3`, Keystore AES-GCM, Consumer IR Emitter & 5-Tab UI on POCO X7 Pro, R8 Release (`485 ms` launch / `0` crashes / `16 KB` ELF aligned):** `PASS`
- **Live Physical Tuya Smart Plug / Bulb LAN Actuation:** `BLOCKED` pending physical Tuya LAN endpoint in local hardware testbench (codec & V3.4 loopback verified `PASS`).
- **On-Device `.litertlm` Token Generation:** `BLOCKED` until external model bundle is imported on physical phone.
- **Public GitHub Push / Release Signing:** Requires explicit user authorization and release keystore credentials.

---

## License & Author

**Copyright © 2026 Adrian Syah Abidin**

RemotePlus is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**. See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
