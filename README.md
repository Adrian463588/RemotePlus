<p align="center">
  <img src="design/exports/remoteplus-banner-pastel.jpg" alt="RemotePlus Pastel Banner" width="100%" />
</p>

<h1 align="center">RemotePlus (v0.9.2)</h1>

<p align="center">
  <strong>Offline-first Android universal infrared remote, local Wi-Fi smart home controller, home screen widgets, and on-device bilingual AI assistant.</strong>
</p>

<p align="center">
  <a href="https://github.com/Adrian463588/RemotePlus/releases"><img src="https://img.shields.io/badge/Release-v0.9.2%20(code%2013)-285C46.svg" alt="Release v0.9.2" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3%2B-blue.svg" alt="GPL-3.0-or-later" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36%20%C2%B7%2016KB%20Page)-green.svg" alt="Android 8.0+ (16KB)" />
  <img src="https://img.shields.io/badge/Core-Kotlin%20Compose%20%2B%20Rust%20JNI-orange.svg" alt="Kotlin Compose + Rust JNI" />
</p>

---

## 1. Installation

### Prerequisites
- **Android Device:** Android 8.0+ (`minSdk 26`, `targetSdk 36`, `arm64-v8a` or `x86_64`). Phones with a hardware IR blaster (`ConsumerIrManager`, such as Xiaomi, POCO, or Redmi) can control IR appliances directly; Wi-Fi LAN IoT devices work on any phone on the same local network.
- **Build Toolchain (from source):**
  - JDK 17
  - Android SDK (`compileSdk 36`) and Android NDK `28.0.13004108`
  - Rust `1.100.0` with targets `aarch64-linux-android` and `x86_64-linux-android`
  - `cargo-ndk`

### Build and Install from Source

```bash
# 1. Clone the repository
git clone https://github.com/Adrian463588/RemotePlus.git
cd RemotePlus

# 2. Run Rust checks (formatting, unit tests, clippy)
cd native
cargo fmt --all -- --check
cargo test --workspace --locked
cargo clippy --workspace --all-targets --locked -- -D warnings
cd ..

# 3. Run Android unit tests, lint, and build the debug APK
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug

# 4. Install onto a connected device via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For a minified release build (`R8`), run `./gradlew :app:assembleRelease`.

---

## 2. APK Download

Prebuilt APK packages and SHA-256 checksums are published on GitHub Releases:

- **Latest Releases:** [github.com/Adrian463588/RemotePlus/releases](https://github.com/Adrian463588/RemotePlus/releases)
- **Current Release Tag:** [`v0.9.2`](https://github.com/Adrian463588/RemotePlus/releases/tag/v0.9.2)

### Sideloading Steps
1. Open the [Releases page](https://github.com/Adrian463588/RemotePlus/releases) and download `RemotePlus-v0.9.2-release-signed.apk` (or the unsigned verification APK if signing keys are not configured for a build) along with `SHA256SUMS.txt`.
2. Optional checksum check on Linux/macOS/PowerShell:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. Open the downloaded `.apk` on Android, allow installation from your browser or file manager if prompted, and complete installation.
4. All release APKs are 16 KB ELF page-aligned (`zipalign -P 16`) for Android 15 and Android 16 compatibility.

> **Optional AI model note:** RemotePlus does not bundle `.litertlm` weights inside the APK. Direct voice/text commands (`"matikan ac lg"`, `"set ac to 24°C"`, `"daftar jadwal"`) execute offline right away using the built-in intent router. Open-ended conversational questions require importing a local `.litertlm` file (or pointing to a loopback `127.0.0.1` OpenAI-compatible runtime) in **Settings → AI & Storage**.

---

## 3. Project Overview

RemotePlus combines an offline infrared remote library, a local Wi-Fi smart home controller, and an on-device assistant (`Indonesian` / `English`) into one private Android application without cloud accounts or telemetry.

- **For Everyday Users:** Add your TV, air conditioner, fan, or projector from `12,124` offline IR profiles (`458,118` IR signals), pair local Tuya LAN smart plugs, smart bulbs, and curtains from `9,097` community device schemas, and pin **Device Remote** or **AI Assistant** widgets directly on your Home Screen without opening the app. Everything runs on your phone, even without internet access.
- **For Students & Learners:** See how a real Android app coordinates clean MVVM state flows, native C/Rust FFI over JNI (`libremoteplus_ir_jni.so`), encrypted local credentials via Android Keystore, deterministic protocol bitpacking (NEC, LG 28-bit/e-Saver, Samsung 21-byte extended Power / 14-byte state, Daikin, Sony, Kaseikyo, RC5/RC6), and bounded local LLM tool calling.
- **For Engineers & Researchers:** Inspect spec-driven requirements under `openspec/`, Room `v7` non-destructive migrations decoupled from gzipped SQLite reference catalogs, high-risk actuation confirmation interlocks, RFC1918/loopback network confinement (`LanAddressValidator`), and reproducible Rust/Gradle verification pipelines.

---

## 4. Tech Stack & Frameworks

| Layer | Technologies Used | Purpose |
| :--- | :--- | :--- |
| **Android UI & Widgets** | Kotlin, Jetpack Compose, Material 3 (`Clean Crayon` palette), Android `AppWidgetProvider` + `RemoteViews` | Adaptive screens, dark/light themes, multi-instance remote & AI launcher widgets |
| **Architecture & Concurrency** | Multi-module Gradle, MVVM, Kotlin Coroutines & `StateFlow`, Navigation Compose | Feature isolation, reactive UI states, lifecycle-safe collection |
| **Native IR Engine** | Rust (`native/ir-core`, `native/ir-jni`), `cargo-ndk`, NDK `28.0.13004108` | Deterministic timing generation and AC packet encoding (`ABI v1`) |
| **Persistence & Catalogs** | Room (`v7`), SAF Workspace (`RemotePlus/`), Gzipped SQLite (`unified_ir_catalog.db.gz`, `unified_iot_catalog.db.gz`) | Offline user state separated cleanly from `12,124` IR & `9,097` IoT schemas |
| **Local Smart Home** | Kotlin Sockets / UDP / LAN Transport, ZXing / CameraX QR scan | Discovery and local control of Tuya LAN, Matter/Wi-Fi schemas, and scenes |
| **On-Device AI & Speech** | Deterministic `AssistantIntentRouter`, LiteRT-LM (`com.google.ai.edge.litertlm`), `AndroidSpeechRecognizerAdapter` (`id-ID` / `en-US` with `RecognitionService` & `ACTION_RECOGNIZE_SPEECH` fallback) | Instant offline IR/IoT/schedule execution + reliable voice dictation + optional local Gemma 4 E2B IT chat |
| **Security & Hardening** | Android Keystore AES-256-GCM, `LanAddressValidator`, R8 minification | Encrypted device keys, RFC1918/loopback confinement, child locks & pump confirmations |
| **Quality & CI/CD** | JUnit4, Compose UI Tests, `cargo fmt/test/clippy`, OpenSpec CLI, GitHub Actions | Automated Rust + Android verification and tag-triggered release packaging |

---

## 5. Architecture & Diagrams

RemotePlus separates domain models, storage, protocol transports, and UI screens into focused Gradle modules plus a Rust native workspace:

- **Application Shell:** `:app` (`MainActivity`, navigation graph, dependency container, instrumentation UI tests)
- **Core Libraries:** `:core:model`, `:core:database`, `:core:designsystem`, `:core:nativebridge`, `:core:remote`, `:core:iot`, `:core:ai`, `:core:speech`
- **Feature Modules:** `:feature:devices` (Home & Pairing), `:feature:remote` (AC / TV / Bulb / Curtain remotes), `:feature:energy` (Smart Plug & Power analytics), `:feature:automation` (Smart schedules & scenes), `:feature:assistant` (AI chat & voice), `:feature:settings` (Storage, Diagnostics, Security)
- **Native Rust Workspace:** `native/ir-core` (protocol & AC checksum engines) + `native/ir-jni` (JNI glue)

### User Flow Diagram

```mermaid
flowchart TD
    Launch["App Launch / SAF Workspace Check"] --> Home["Home Tab: Rooms & Saved Devices"]

    Home --> AddDevice["+ Add Device"]
    AddDevice --> IrCatalog["IR Catalog (12,124 profiles)"]
    AddDevice --> IotDiscovery["Wi-Fi / LAN Discovery & QR"]
    IrCatalog --> PreTest["Pre-Pair Signal Test -> Save to Room v7"]
    IotDiscovery --> KeystoreSave["Validate RFC1918 + Store Key in Keystore"]

    Home --> RemoteScreen["Remote Screen (AC / TV / Bulb / Curtain / Plug)"]
    RemoteScreen --> Control["Tap Control (Temp, Mode, Eco, Power)"]
    RemoteScreen --> OpenAiFromRemote["Ask Assistant Footer CTA"]

    Home --> AssistantTab["AI Assistant Tab (ID / EN)"]
    OpenAiFromRemote --> AssistantTab

    AssistantTab --> UserInput["Voice or Text Input"]
    UserInput --> IntentRouter{"Deterministic Router Match?"}
    IntentRouter -- "Yes (Direct IR / IoT / Schedules)" --> ToolValidator["RemoteToolExecutor Validation (Range / Child Lock / Approval)"]
    IntentRouter -- "No (Open-Ended Chat)" --> LlmCheck{"Local LiteRT-LM or 127.0.0.1 Ready?"}
    LlmCheck -- "Yes" --> LocalLlm["Bounded Inference (Scoped Tools)"]
    LocalLlm --> ToolValidator
    LlmCheck -- "No" --> OfflineHint["Actionable Offline Hint (No Duplicate Spam)"]

    Control --> ToolValidator
    ToolValidator -- "IR Frame" --> RustBridge["Rust JNI (EncodeAcStateV2 / Frame Timing)"] --> IrBlaster["ConsumerIrManager Blaster"]
    ToolValidator -- "LAN Packet" --> LanValidator["LanAddressValidator"] --> LocalSocket["Local TCP / UDP Appliance"]
    ToolValidator -- "Schedule Proposal" --> ApproveCard["User Approves Card"] --> AlarmScheduler["Android Alarm / Automation Engine"]
```

### Entity Relationship Diagram (ERD)

The Room database (`RemotePlusDatabase`, `version = 7`, `exportSchema = true`) persists all user state locally, separate from read-only prebuilt IR (`unified_ir_catalog.db.gz`) and IoT (`unified_iot_catalog.db.gz`) SQLite assets unpacked to `noBackupFilesDir/catalog/`.

```mermaid
erDiagram
    homes {
        INTEGER id PK
        TEXT name
        TEXT timezone_id
        INTEGER is_default
        INTEGER created_at_epoch_ms
    }
    home_rooms {
        INTEGER id PK
        INTEGER home_id FK
        TEXT name
        INTEGER sort_order
    }
    device_groups {
        INTEGER id PK
        INTEGER home_id FK
        TEXT name
        TEXT room_name
        TEXT category
        TEXT member_device_ids_json
    }
    paired_devices {
        INTEGER id PK
        TEXT pairing_id UK
        TEXT profile_id
        TEXT brand
        TEXT model
        TEXT name
        TEXT room
        TEXT category
        TEXT protocol_label
        INTEGER is_favorite
        INTEGER created_at_epoch_ms
    }
    desired_states {
        INTEGER device_id PK
        TEXT protocol
        INTEGER power_on
        INTEGER temperature_c
        TEXT mode
        TEXT fan_speed
        INTEGER swing
        INTEGER eco_mode
        INTEGER quiet_mode
        INTEGER updated_at_epoch_ms
    }
    command_receipts {
        INTEGER id PK
        INTEGER device_id
        TEXT device_name
        TEXT action_label
        TEXT status_label
        TEXT detail
        INTEGER timestamp_epoch_ms
    }
    custom_profiles {
        TEXT profile_id PK
        TEXT name
        TEXT room
        TEXT category
        TEXT signals_json
        INTEGER is_favorite
        INTEGER created_at_epoch_ms
    }
    iot_devices {
        INTEGER id PK
        INTEGER home_id FK
        TEXT external_id
        TEXT name
        TEXT room
        TEXT category
        TEXT transport_type
        TEXT ip_address
        TEXT credential_ref
        TEXT catalog_profile_key
        TEXT protocol_family
        INTEGER app_child_lock
        INTEGER is_high_risk_load
    }
    iot_device_states {
        INTEGER device_id PK
        INTEGER online
        INTEGER power_on
        REAL watts
        INTEGER cover_position_pct
        TEXT dynamic_dp_values_json
        INTEGER updated_at_epoch_ms
    }
    energy_samples {
        INTEGER id PK
        INTEGER device_id
        REAL watts
        REAL total_kwh
        INTEGER timestamp_epoch_ms
    }
    energy_aggregates {
        INTEGER id PK
        INTEGER device_id
        TEXT period_key
        REAL total_kwh
        REAL peak_watts
    }
    automation_rules {
        INTEGER id PK
        INTEGER home_id FK
        TEXT name
        TEXT rule_type
        INTEGER enabled
        INTEGER hour
        INTEGER minute
        INTEGER days_of_week_mask
        TEXT actions_json
    }
    scenes {
        INTEGER id PK
        INTEGER home_id FK
        TEXT name
        TEXT actions_json
    }
    execution_logs {
        INTEGER id PK
        TEXT execution_id UK
        TEXT source
        TEXT target_summary
        TEXT action_summary
        TEXT status
        INTEGER timestamp_epoch_ms
    }
    ai_sessions {
        INTEGER id PK
        TEXT title
        INTEGER created_at_epoch_ms
        INTEGER updated_at_epoch_ms
    }
    ai_messages {
        INTEGER id PK
        INTEGER session_id FK
        INTEGER from_user
        TEXT text
        TEXT tool_results_json
        TEXT origin_prompt
        INTEGER timestamp_epoch_ms
    }
    model_metadata {
        TEXT model_id PK
        TEXT file_name
        TEXT local_path
        INTEGER size_bytes
    }

    homes ||--o{ home_rooms : "contains"
    homes ||--o{ device_groups : "groups"
    homes ||--o{ iot_devices : "owns"
    homes ||--o{ automation_rules : "schedules"
    homes ||--o{ scenes : "defines"
    paired_devices ||--o| desired_states : "tracks_ac_state"
    paired_devices ||--o{ command_receipts : "records_ir"
    iot_devices ||--o| iot_device_states : "mirrors_state"
    iot_devices ||--o{ energy_samples : "logs_telemetry"
    iot_devices ||--o{ energy_aggregates : "summarizes"
    ai_sessions ||--o{ ai_messages : "contains"
```

---

## 6. Screenshots

| Surface | Preview | Highlights |
| :--- | :---: | :--- |
| **Home** | <img src="output/sprint-06/evidence/02-home-clean-crayon.png" width="240" alt="Home Screen" /> | Clean Crayon room tiles, saved IR & IoT cards, quick add flow |
| **Energy** | <img src="output/sprint-04/evidence/after/09-energy-dark.png" width="240" alt="Energy Screen" /> | Live power monitoring, cost estimates, tabular numerals |
| **Smart** | <img src="output/sprint-04/evidence/after/10-smart-hub-dark.png" width="240" alt="Smart Automation Screen" /> | Local Tap-to-Run scenes, schedules, and execution logs |
| **AI** | <img src="output/sprint-08/evidence/after/02-ai-direct-command.png" width="240" alt="AI Assistant Screen" /> | Bilingual `ID \| EN` toggle, offline direct IR control without LLM lag |
| **Settings** | <img src="output/sprint-06/evidence/07-settings-diagnostics.png" width="240" alt="Settings & Diagnostics Screen" /> | SAF workspace status, hardware IR & Rust JNI diagnostics, local AI setup |
| **Remote Control** | <img src="output/sprint-08/evidence/after/01-ac-remote-refined.png" width="240" alt="AC Remote Control Screen" /> | Mi-style temperature cluster, Eco leaf control, docked Ask Assistant bar |

---

## 7. Author & License

- **Author:** Adrian Syah Abidin ([@Adrian463588](https://github.com/Adrian463588))
- **Copyright:** © 2026 Adrian Syah Abidin
- **License:** GNU General Public License v3.0 or later ([`GPL-3.0-or-later`](LICENSE)). Third-party attribution notices for bundled open-source datasets and libraries are listed in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
