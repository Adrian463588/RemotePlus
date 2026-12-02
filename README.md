# RemotePlus (`v0.8.0`)

**Private, offline-first universal infrared remote and local smart-home controller for Android — built with Kotlin, Jetpack Compose (`Material 3` Clean Crayon), and memory-safe Rust.**

[![Release](https://img.shields.io/badge/Release-v0.8.0%20(code%208)-285C46.svg)](https://github.com/Adrian463588/RemotePlus/releases)
[![License: GPL v3+](https://img.shields.io/badge/License-GPLv3%2B-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Android-minSdk%2026%20%E2%86%92%20targetSdk%2036%20(16KB%20Page)-green.svg)
![Native Core](https://img.shields.io/badge/Native%20Engine-Rust%20%2B%20JNI%20ABI%20v1-orange.svg)

RemotePlus controls TVs, air conditioners, fans, audio systems, smart plugs, color bulbs, motorized curtains, locks, sensors, and home automations without cloud accounts, subscriptions, internet relays, or hidden telemetry. An optional on-device AI assistant (`Gemma 4 E2B IT` or user-supplied `.litertlm` models) runs offline via LiteRT-LM or a local loopback server (`127.0.0.1`).

---

## Quick Navigation by Reader Background

| Reader | Start Here | What You Will Learn |
| :--- | :--- | :--- |
| **Everyday Users (Pengguna Awam)** | [User Guide (3-Minute Setup)](#for-everyday-users-panduan-pengguna-awam) | How to back up your data folder, pair a TV/AC in 3 taps, add Wi-Fi devices, and stay safe with one-way IR vs two-way Wi-Fi. |
| **Freshman Students (Mahasiswa Baru)** | [How RemotePlus Works Inside](#for-freshman-students-konsep-dasar-teknologi) | Why IR pulses work like Morse code with light, why AC remotes resend checksums, and how apps safely hide Wi-Fi passwords in hardware. |
| **Android / Rust Developers** | [Architecture, Modules & Build Guide](#for-developers-architecture--build-guide) | Clean MVVM module boundaries, Rust-to-Kotlin JNI (`ABI v1`), `16 KB` alignment, CI/Release tags, and test commands. |
| **Doctoral & Security Researchers** | [Formal Verification, Datasets & Threat Model](#for-doctoral--academic-researchers) | Spec-Driven OpenSpec rigor, FFI bounds, dataset license gating & statistical reconciliation (`12,124` IR + `9,097` IoT), and verified vs `BLOCKED` hardware claims. |

---

## For Everyday Users (Panduan Pengguna Awam)

### What You Need Before Starting
- An Android phone running **Android 8.0 (API 26) or newer** (tested through Android 16).
- **For TVs, ACs, Fans, Projectors:** Your phone must have a built-in Infrared (IR) blaster at the top edge. RemotePlus detects this automatically in **Settings → Hardware & Native Engine Diagnostics**.
- **For Smart Plugs, Bulbs, Curtains, Switches:** Connect your phone to the same home Wi-Fi router as your smart devices.

### 3-Step Setup
1. **Pick Your `RemotePlus/` Folder (First Launch):**
   Choose a folder in Files/Downloads via **Select Storage Folder** (or **Use App-Private Storage**). Your remotes, rooms, energy logs, and offline AI models stay safely stored locally so updates do not erase your setup. Wi-Fi device keys stay locked inside Android's hardware vault and are never written as readable text.
2. **Add an Infrared Remote (`+ Add → Add Device → Infrared`):**
   Pick your appliance category (**Air Conditioner**, **Television**, **Set-top Box**, **Electric Fan**, etc.) → search or filter by brand (`12,124` offline profiles + `20` dedicated LG Standard/Dual Inverter/`e-Saver`, Daikin, Gree, Samsung, Panasonic, Mitsubishi, Sharp, TCL, Haier, Fujitsu, Midea, Toshiba, Kelvinator AC engines, with real LG **Energy Control `80% / 60% / 40% / OFF`** & **Quiet** mode) → point your phone at the appliance and press **Test Power** → tap **Yes, it worked** to save. Switch compatible AC variants in place via **More controls → Try another remote profile**.
3. **Add a Smart Home Device (`+ Add → Add Device → Wi-Fi / LAN`):**
   - Scan automatically on home Wi-Fi (**Scan Local Network**), scan a local **QR code**, browse **9,097** verified community device templates, or choose **Manual IP & Key**.
   - **Important Safety Honesty:**
     - Infrared is **one-way**: RemotePlus tells you `Signal sent (unverified)` because standard phones cannot read back whether a TV or AC actually responded.
     - Smart Wi-Fi devices with live telemetry show real `Online` / `Offline` / `Watt (W)` / `kWh` readbacks without guessing numbers.
     - High-risk categories (**Door Locks**, **Garage Doors**, **Water Heaters**, **Gas Valves**, **Ovens**, **Circuit Breakers**, **EV Chargers**, **Water Pumps**) always require an explicit safety confirmation dialog before turning on or unlocking.
4. **Optional Offline AI Assistant (`AI` / `Asisten` Tab):**
   Direct bilingual (`ID` / `EN`) home commands (such as *"nyalakan ac lg"*, *"hemat energi 60%"*, *"nyalakan lampu jam 7 malam"*) execute deterministically offline with **zero LLM wait** and AM/PM + safety confirmation cards (**Save schedule** / **Simpan jadwal**). Complex questions fall back to `Gemma 4 E2B IT` (~`2.41 GB` via **Download AI Model**, **Select `.litertlm`**, **Google AI Edge Gallery**, or `http://127.0.0.1:8080/v1`) with bucket-scoped tool schemas so prompts stay well inside LiteRT-LM token limits. Check latest IR packet + token metrics anytime in **Settings → Hardware & Native Engine Diagnostics**.

### Verified App Screenshots (Physical POCO X7 Pro, Android 16)

| Workspace Onboarding | Clean Crayon Home | 3-Step Mi Remote Grid | LG + LG2 Dual Inverter AC |
| :---: | :---: | :---: | :---: |
| ![Onboarding](output/sprint-06/evidence/01-storage-onboarding.png) | ![Clean Home](output/sprint-06/evidence/02-home-clean-crayon.png) | ![Add IR Categories](output/sprint-06/evidence/03-add-ir-categories.png) | ![LG AC Brands](output/sprint-06/evidence/04-add-ir-ac-brands.png) |

| Unified IoT Catalog (`9,097`) | Smart Curtain (`Open \| Stop \| Close`) | Smart Bulb (`Color Wheel + K`) | Diagnostics & `v0.7.0` Licenses |
| :---: | :---: | :---: | :---: |
| ![IoT Catalog 9097](output/sprint-07/evidence/01-iot-catalog-9097.png) | ![Curtain Crayon](output/sprint-07/evidence/02-smart-curtain-crayon.png) | ![Bulb Color Wheel](output/sprint-07/evidence/03-smart-bulb-colorwheel.png) | ![Settings Diagnostics](output/sprint-06/evidence/07-settings-diagnostics.png) |

| AI Multi-Model & Edge Gallery | Live Saved IoT Cards | Open-Source Attributions Dialog | Local Wi-Fi & BLE Discovery |
| :---: | :---: | :---: | :---: |
| ![AI Edge Gallery](output/sprint-06/evidence/06-ai-multi-model-edge-gallery.png) | ![Saved IoT Home](output/sprint-07/evidence/00-home-saved-iot.png) | ![Dataset Attributions](output/sprint-06/evidence/08-dataset-attributions.png) | ![Wi-Fi Discovery](output/sprint-06/evidence/05-add-iot-discovery.png) |

---

## For Freshman Students (Konsep Dasar Teknologi)

If you are studying computer science or engineering for the first time, RemotePlus demonstrates five real-world systems concepts in one codebase:

1. **How Infrared Blasters Talk (`Carrier Frequency` + `Microsecond Pulses`):**
   TVs don't receive "volume up" as English words; they watch invisible LED flashes blinking around `38,000` times per second (`38 kHz`). A signal array like `[9000, 4500, 560, 560, ...]` literally tells the LED *"stay ON for 9,000 microseconds, OFF for 4,500 microseconds..."*.
2. **Why Air Conditioners Are Different from TVs (`Stateful vs Stateless`):**
   A TV volume button sends one tiny code. An AC remote packs **your entire AC state** (Power + Temperature `24°C` + Cool mode + Fan speed + Swing + Checksum math) into a single long packet every time you tap `-` or `+`. That is why RemotePlus computes exact checksums inside Rust (`ac_protocols.rs`) across **15 stateful AC codecs** (`LG`, `LG2 Dual Inverter`, `Daikin`, `Coolix`, `Midea`, `Gree`, `Kelvinator`, `Panasonic`, `Mitsubishi`, `Sharp`, `Samsung`, `TCL`, `Haier`, `Toshiba`, `Fujitsu`).
3. **Separating Read-Only Catalogs from User Data (`SQLite` Isolation):**
   RemotePlus bundles **12,124 IR profiles** (`458,118` signals) and **9,097 IoT device schemas** (`38,454` entity definitions) inside compressed read-only SQLite databases (`unified_ir_catalog.db.gz`, `unified_iot_catalog.db.gz`). Your own saved devices live in a separate Room database (`remoteplus.db`). Updating community catalogs never overwrites your rooms or custom buttons, and pagination loads `30–40` items at a time instead of exhausting RAM.
4. **Why Passwords Never Go in Plain Databases (`Android Keystore AES-256-GCM`):**
   When you enter a Tuya `localKey` or Xiaomi 32-character token, `remoteplus.db` stores only a meaningless alias (`iot_<uuid>`). The secret stays encrypted inside Android's hardware-backed Keystore (`noBackupFilesDir/iot_vault`).
5. **Preventing AI Hallucinations & Context Overflow (`Router + Scoped Tools + Dispatcher`):**
   Direct commands (`AC`, `LG Eco`, `Bulb %`, `TV`, `Schedule`) are handled deterministically by `AssistantIntentRouter` without touching the LLM; natural-language queries pass only the relevant `AssistantIntentBucket` schemas (`<= 7` tools, `< 650` overhead tokens, sliding `6`-turn history capped at `1536` input tokens) to `LiteRtAiEngine`, which requests structured JSON validated by `RemoteToolExecutor` for ambiguity, child locks, and user approval.

### System Architecture Diagram

```mermaid
flowchart TD
    UI["Jetpack Compose 5-Tab UI (Home / Energy / Smart / Assistant / Settings + Clean Crayon Remotes)"] --> VM["ViewModels & Unidirectional StateFlow"]
    VM --> AI["core:ai (AssistantIntentRouter + Scoped Tool Buckets + LiteRtAiEngine 4096/2048 + Loopback Server)"]
    VM --> STT["core:speech (Offline ID / EN Push-to-Talk)"]
    VM --> IOT["core:iot (UniversalDeviceDispatcher, unified_iot_catalog.db.gz [9,097], 10+ LAN Transports, AutomationScheduler, Keystore Vault)"]
    VM --> IR["core:remote (IrDispatcher + unified_ir_catalog.db.gz [12,124] + 20 AC Profiles + 172 .ir Assets)"]
    VM --> DB["core:database (Room v7 MIGRATION_6_7 + SafWorkspaceManager + DataStore)"]
    AI --> IOT
    AI --> IR
    IOT --> IR
    IR --> BRIDGE["core:nativebridge (JNI ABI v1 / EncodeAcStateV2 + Eco Bits)"]
    IOT --> BRIDGE
    BRIDGE --> RUST["native/ir-core + ir-jni (Rust: 16 AC Codec Modes / LG Eco+Quiet+eSaver, Consumer Protocols, Validate CLI, Tuya CRC32)"]
```

---

## For Developers (Architecture & Build Guide)

### Tech Stack & Module Map
- **Android / Kotlin:** `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, Kotlin `2.3.0`, AGP `8.13.2`, Jetpack Compose BOM `2025.10.01`, Room `2.7.2` (`version = 7`), DataStore `1.1.3`, WorkManager `2.10.0`, Biometric `1.1.0` (`fragment-ktx 1.8.6`), ZXing `3.5.3`, LiteRT-LM `0.13.1`, R8 minification & resource shrinking, `16 KB` ELF & `zipalign -P 16`.
- **Native Rust:** `native/ir-core` (zero Android dependencies: stateful AC encoders incl. `LG_28BIT`/`LG2_DUAL_28BIT` Eco `80%/60%/40%/OFF`, Quiet & `LG_ESAVER_28BIT`, NEC/NECext/NEC42/NEC42ext/LG32/Kaseikyo/Samsung32/Sony SIRC/RC5/RC5X/RC6/JVC/Pioneer/RCA/Denon/Sanyo/Pronto Hex, Tuya 55AA & trapezoidal energy integrator, `validate_catalog` CLI) + `native/ir-jni` (`catch_unwind` FFI boundary, `ABI v1`).
- **Core Modules (`core/`):** `model` (pure JVM), `database` (Room `v1..v7`, `MIGRATION_6_7`, SAF workspace JSON sync, AI diagnostic snapshot persistence), `designsystem` (Crayon tokens, `CategorySketch`, `CurtainPreviewSketch`, shared `PermissionAndPickerHelper`), `nativebridge` (JNI wrapper), `remote` (`UnifiedIrCatalogDatabase`, lazy search/pagination, `UnifiedIrImporter` ZIP/XXE-safe parser, `IrDispatcher`, `20` dedicated AC engines), `iot` (`UnifiedIotCatalogDatabase`, `TuyaDynamicDpsCodec`, `MultiVendorLanTransports`, `LanSocketHttpClient`, `SolarCalculator`, `EnergyEngine`, `AutomationScheduler` w/ `ONCE` single-shot), `ai` (`AssistantIntentRouter`, `AssistantContextBudget`, bucket-scoped `RemoteToolExecutor`, `LiteRtAiEngine`), `speech`.
- **Feature Modules (`feature/`):** `devices`, `remote` (TV/STB/Audio/AC + dynamic Bulb Color Wheel, Curtain, Lock, Vacuum, Sensor, JSON DP controls), `energy`, `automation`, `assistant`, `settings`.
- **Reproducible Dataset Pipelines (`tools/`):** `build_unified_ir_db.py` & `build_unified_iot_db.py`.

### Prerequisites & Verification Commands
Requires **JDK 17**, **Android SDK (`compileSdk 36`, NDK `28.0.13004108`)**, stable **Rust toolchain** (`aarch64-linux-android`, `x86_64-linux-android`) with **`cargo-ndk`**, **Python 3.10+**, and **`npx` (`@fission-ai/openspec`)** for spec checks.

```powershell
# 1. Rust formatting, strict Clippy lints, and workspace unit tests
cargo fmt --manifest-path native/Cargo.toml --check
cargo clippy --manifest-path native/Cargo.toml --workspace --all-targets --locked -- -D warnings
cargo test --manifest-path native/Cargo.toml --workspace --locked

# 2. Strict OpenSpec validation across all sprints (01..08)
npx @fission-ai/openspec validate --all --strict

# 3. Kotlin JVM tests (Debug & Release), Android Lint across all modules, and Debug/Release APKs
.\gradlew.bat :core:model:test testDebugUnitTest testReleaseUnitTest lintDebug :app:assembleDebug :app:assembleRelease :app:assembleDebugAndroidTest --no-daemon

# 4. Physical Android device connected tests (example: POCO X7 Pro)
$env:ANDROID_SERIAL="QSWSEMRKNFZ9LJRC"
.\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest :app:connectedDebugAndroidTest --no-daemon
```

### CI & GitHub Release Pipeline
- `.github/workflows/ci.yml` runs on every PR and push to `main` (`rust-ir-core` -> `android-verify-and-r8`, checking zero committed `.litertlm` weights, `.jks`/`.keystore`, `.env`, or MCP secrets).
- `.github/workflows/release.yml` triggers automatically on semver tags (`v*.*.*`, e.g., `v0.7.0`), runs `zipalign -P 16`, verifies 16 KB alignment, signs with repository keystore secrets when present (or publishes an explicitly labeled unsigned R8 pre-release + `SHA256SUMS.txt` otherwise), and attaches assets to **GitHub Releases** (Google Play Store excluded).

---

## For Doctoral & Academic Researchers

### Methodological Guarantees & Epistemological Honesty
1. **Spec-Driven Verification (`OpenSpec`):** All behavioral requirements, negative bounds, and FR IDs (`sprint-01` through `sprint-08`, `12/12` validated) are tracked canonically under `openspec/changes/`, linked deterministically to implementation tasks and verification directories under `output/sprint-01`..`output/sprint-08`.
2. **Clean-Room Protocol Synthesis & Safety Envelopes:** Infrared timing generation runs exclusively in Rust (`native/ir-core`), enforcing positive microsecond pulses, checked arithmetic, `< 2,000,000 µs` Android `ConsumerIrManager` pattern length limits, explicit disclosure of Android's absent hardware carrier duty-cycle API, and `std::panic::catch_unwind` FFI guards.
3. **Reproducible Dataset Curation, Deduplication & License Isolation (`GPL-3.0-or-later`):**
   - **Infrared Catalog (`unified_ir_catalog.db.gz`, `27,289,761` B gz / `103,784,448` B SQLite):** Audited `23` candidate registries (`10` eligible repositories ingested under `MIT`/`CC0-1.0`/`GPL-3.0-or-later`; `4` code/encoder references `IRremoteESP8266`, `rdevz-ph/IR-Remote`, `xMasterX/flipper_ac`, `SwiftRemote`; `9` excluded datasets logged with explicit legal/HTTP/corruption grounds such as PolyForm-Noncommercial `IRShark`, custom-restricted `probonopd/irdb`, unlicensed `probonopd/lirc-remotes`, and `openinfrared`). Reconciled `12,124` accepted profiles (`10,800` distinct brand-model pairs, `26` categories, `2,448` brands, `458,118` validated signals across `183,652` unique frame blobs), after removing `20,684` duplicates (`20,217` exact SHA-256 + `467` signal fingerprint) and logging `3,196` validation failures (`FAILED_IMPORTS.csv`) plus `6,775` non-IR RF (`0xB2/0xB1/0x78/0x79/0x24`) / invalid records (`EXCLUDED_PROFILES.csv`).
   - **IoT Schema Catalog (`unified_iot_catalog.db.gz`, `3,071,911` B gz / `20,377,600` B SQLite):** Audited `19` sources; ingested `11` compatible sources yielding `9,097` profiles (`38,454` entities across `1,840` manufacturers); strictly excluded `XiaoMi/ha_xiaomi_home` (non-commercial HA restriction), `blakadder/templates` (`EPL-2.0` incompatibility), `project-chip/connectedhomeip` XML (CSA restrictive notice), and unlicensed Tuya template repos.
4. **Empirical Verification Boundary (`PASS` vs `BLOCKED`):**

| Domain | Verification Result (`v0.8.0`) | Measured Scope & Explicit Hardware Boundary |
| :--- | :---: | :--- |
| Rust Core & JNI (`ir-core` / `ir-jni`) | **PASS** | `22` + `3` = `25` tests (incl. LG `Eco`/`Quiet`/`LG_ESAVER_28BIT`), `cargo fmt --check`, `cargo clippy -- -D warnings` (`exit 0`). |
| OpenSpec Strict Contracts | **PASS** | `12 passed, 0 failed` (`npx @fission-ai/openspec validate --all --strict`). |
| JVM Unit Test Suites (`Debug + Release`) | **PASS** | `44` Debug/Core XML suites (`137` tests, incl. `108`-utterance `BilingualEvaluationSuiteTest`) + `43` Release XML suites (`134` tests), `0` failed, `0` skipped. |
| Android Lint & APKs (`16 KB` Aligned) | **PASS** | Full `lintDebug` across all `15` modules + `lintVitalRelease` exit `0`; Debug `113,986,373` B; R8 Release `87,180,669` B; `zipalign -c -P 16 4` exit `0`; release `arm64-v8a` `libremoteplus_ir.so` `PT_LOAD` `align 2**14`. |
| Room `v1..v7` & Keystore AES-256-GCM (`POCO X7 Pro`) | **PASS** | `v0.8.0` (`versionCode=8`) installed on `2412DPC0AG` (Android 16); `:core:database` (`10/10`) + `:core:iot` (`1/1`) connected instrumentation tests passed. |
| App E2E & Clean Crayon UI (`:app:connectedDebugAndroidTest`) | **BLOCKED** | Earlier unlocked run completed `28` cases (`22` passed, `1` skip, `5` Sprint 08 UI test assertion mismatches); all `4` updated UI tests compiled into `app-debug-androidTest.apk`, re-run & post-fix screenshots blocked by phone keyguard (`isKeyguardShowing=true`) / disconnect. |
| Live `.litertlm` Inference & Physical LG AC / Smart Lamp | **BLOCKED** | Deterministic router (`108/108`) & `< 650`-token scoped tool budget verified; live `gemma-4-E2B-it.litertlm` phone run and physical external AC/lamp targets unavailable on bench (`BLOCKED`). |

---

## Documentation, Audits & License

- **Sprint 08 (Clean Crayon AC Remote, LG Energy Control `80%/60%/40%`, Token Budget & Hybrid Bilingual Assistant):**
  - [summary.md](output/sprint-08/summary.md) | [checklist.md](output/sprint-08/checklist.md) | [test-results.md](output/sprint-08/test-results.md) | [AI_BENCHMARK.md](output/sprint-08/AI_BENCHMARK.md) | [screen-coverage.md](output/sprint-08/screen-coverage.md) | [device-compatibility.md](output/sprint-08/device-compatibility.md) | [openspec/sprint-08](openspec/changes/sprint-08-crayon-ac-eco-ai/proposal.md)
- **Sprint 07 (Unified IoT `9,097`, Multi-Protocol LAN, Dynamic Crayon Controllers & High-Risk Safety):**
  - [summary.md](output/sprint-07/summary.md) | [checklist.md](output/sprint-07/checklist.md) | [test-results.md](output/sprint-07/test-results.md) | [TEST_REPORT.md](output/sprint-07/TEST_REPORT.md) | [SECURITY_REVIEW.md](output/sprint-07/SECURITY_REVIEW.md) | [PERFORMANCE_REPORT.md](output/sprint-07/PERFORMANCE_REPORT.md) | [LICENSE_REPORT.md](output/sprint-07/LICENSE_REPORT.md) | [PROTOCOL_SUPPORT_MATRIX.md](output/sprint-07/PROTOCOL_SUPPORT_MATRIX.md) | [openspec/sprint-07](openspec/changes/sprint-07-universal-iot-profiles/proposal.md)
- **Sprint 06 (Unified IR `12,124`, `15` Rust AC Engines, Multi-Model Edge Gallery SAF & Clean Crayon UI):**
  - [summary.md](output/sprint-06/summary.md) | [checklist.md](output/sprint-06/checklist.md) | [test-results.md](output/sprint-06/test-results.md) | [TEST_REPORT.md](output/sprint-06/TEST_REPORT.md) | [SECURITY_REVIEW.md](output/sprint-06/SECURITY_REVIEW.md) | [PERFORMANCE_REPORT.md](output/sprint-06/PERFORMANCE_REPORT.md) | [DATASET_COVERAGE_REPORT.md](output/sprint-06/DATASET_COVERAGE_REPORT.md) | [DATASET_LICENSE_REPORT.md](output/sprint-06/DATASET_LICENSE_REPORT.md) | [openspec/sprint-06](openspec/changes/sprint-06-unified-ir-edge-ai-redesign/proposal.md)
- **Prior Sprints (`v0.1.0` – `v0.5.0`):** [Sprint 05](output/sprint-05/summary.md) | [Sprint 04 Rev 01](output/sprint-04/revision-01/summary.md) | [Sprint 04](output/sprint-04/summary.md) | [Sprint 03 Rev 03](output/sprint-03/revision-03/summary.md) | [Sprint 03 Rev 02](output/sprint-03/revision-02/summary.md) | [Sprint 03 Rev 01](output/sprint-03/revision-01/summary.md)
- **Architecture, Design, Security & Provenance:** [AGENTS.md](AGENTS.md) | [architecture.md](architecture.md) | [design.md](design.md) | [SECURITY.md](SECURITY.md) | [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

**Copyright © 2026 Adrian Syah Abidin** — Licensed under **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** ([LICENSE](LICENSE)).
