<p align="center">
  <img src="design/exports/remoteplus-banner-pastel.jpg" alt="RemotePlus — Offline Universal IR, Smart Home & Local AI Pastel Banner" width="100%" />
</p>

<h1 align="center">RemotePlus (<code>v0.8.0</code>)</h1>

<p align="center">
  <strong>Control your TV, air conditioner, smart lights, and home schedules completely offline — no accounts, no cloud, and no subscriptions.</strong>
</p>

<p align="center">
  <a href="https://github.com/Adrian463588/RemotePlus/releases"><img src="https://img.shields.io/badge/Release-v0.8.0%20(code%208)-285C46.svg" alt="Release v0.8.0" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3%2B-blue.svg" alt="GPL v3+" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%86%9236%20%C2%B7%2016KB%20Page)-green.svg" alt="Android 8.0+ (16KB)" />
  <img src="https://img.shields.io/badge/Native%20Engine-Rust%20%2B%20Jetpack%20Compose-orange.svg" alt="Rust + Jetpack Compose" />
</p>

RemotePlus combines three everyday tools in one private Android app styled in calm **Clean Crayon** pastels:
- **Universal Infrared Remote** (`12,124` offline profiles + `20` dedicated stateful AC engines, including LG **Energy Control `80% / 60% / 40% / OFF`**, **Quiet**, and legacy **`e-Saver`**).
- **Local Smart Home Hub** (`9,097` community device schemas over local Wi-Fi / LAN — smart plugs, bulbs with a color wheel, curtains, switches, and live Watt/kWh tracking).
- **Bilingual Offline AI Assistant (`ID` / `EN`)** — handles fast daily commands (`"nyalakan ac lg"`, `"turunkan suhu ac"`, `"nyalakan lampu jam 7 malam"`, `"daftar jadwal"`) directly on-device, with optional local **Gemma 4 E2B IT** (`LiteRT-LM` or `127.0.0.1`) for natural conversation.

---

## Where Should You Start?

| Who You Are | Jump To | What You'll Find |
| :--- | :--- | :--- |
| **Everyday User (Pengguna Awam)** | [5-Minute User Guide](#quick-start-for-everyday-users) | Plain-language phone requirements, 3-step setup, example Assistant phrases, FAQ, and UI screenshots. |
| **Student / New Learner (Mahasiswa)** | [How RemotePlus Works Inside](#how-remoteplus-works-inside) | Simple explanations of IR light flashes, AC checksums, split SQLite catalogs, Android Keystore, and safe AI tools. |
| **Android / Rust Developer** | [Developer & Build Guide](#for-developers-architecture--build-guide) | Module structure, Rust JNI `ABI v1`, Gradle/Cargo test commands, and GitHub Actions CI & Releases. |
| **Researcher / Security Auditor** | [Verification & Dataset Audits](#for-researchers--security-auditors) | OpenSpec spec-driven guarantees, GPLv3 dataset licensing, and exact verified `PASS` vs `BLOCKED` numbers. |

---

## Quick Start for Everyday Users

### Will It Work on My Phone?
- **Android version:** Any phone running **Android 8.0 or newer** (tested up to Android 16).
- **For TVs, ACs, Fans, Projectors:** Your phone needs a built-in Infrared (**IR blaster**) sensor at the top edge (common on Xiaomi / POCO / Redmi phones). Open **Settings → Hardware & Native Engine Diagnostics** to check in one tap.
- **For Wi-Fi Smart Plugs, Bulbs & Curtains:** No IR sensor needed — just keep your phone on the same home Wi-Fi network.

### 3-Step Setup
1. **Choose a Backup Folder (`RemotePlus/`):**
   On first launch, tap **Select Storage Folder** (recommended) or **Use App-Private Storage**. Your paired remotes, rooms, energy logs, and offline AI weights stay in that local folder so app updates never wipe your setup. Wi-Fi keys stay locked inside Android's encrypted hardware vault.
2. **Add a TV or Air Conditioner (`+ Add → Infrared`):**
   - Pick the appliance type (**Air Conditioner**, **Television**, **Fan**, **Set-top Box**, etc.) and search your brand (`LG`, `Daikin`, `Samsung`, `Gree`, `Panasonic`, etc.).
   - Point the phone at the appliance, tap **Test Power**, and tap **Yes, it worked** to save.
   - *AC tip:* If a button doesn't respond on variant #1, open **More → Try another remote profile** to switch compatible variants without losing your room name.
3. **Add Smart Wi-Fi Devices or Try Assistant (`ID | EN`):**
   - Use **+ Add → Wi-Fi / LAN** to scan your local router, scan a local QR code, or enter device details manually.
   - Switch to the **Assistant** (`Asisten`) tab anytime to type or speak commands in **Indonesian or English** — no internet needed:

| Say or Type This | What RemotePlus Does |
| :--- | :--- |
| `"nyalakan ac lg"` / `"turn on ac lg"` | Sends the IR power-on frame right away (`0` AI wait). |
| `"turunkan suhu ac"` / `"set ac to 23°C"` | Steps AC temperature cleanly and shows an **Open remote** shortcut. |
| `"hemat energi 60%"` / `"quiet mode ac lg"` | Activates LG 60% Energy Control or Quiet mode natively. |
| `"nyalakan lampu jam 7 malam"` | Builds a **Create schedule** preview card (`19.00 WIB · Today · Once`) and saves only after you tap **Save schedule**. |
| `"daftar jadwal"` / `"list schedules"` | Lists active automations and links directly to the **Smart** tab (**Open Smart**). |
| `"kenapa tagihan listrik bulan ini naik?"` | Routes open-ended reasoning cleanly to local **Gemma 4 E2B IT** (when loaded). |

<details>
<summary><strong>Common Questions (FAQ) — Tap to expand</strong></summary>

- **Why does my AC say "Signal sent" instead of "Turned ON"?**
  Standard phone IR blasters are **one-way** transmitters — they send light flashes out just like a normal plastic remote, so the phone cannot read back whether the AC physically turned on or what temperature the room is. Wi-Fi smart plugs, by contrast, report live `Online` / `Offline` / `Watt (W)` state honestly.
- **Do I have to download the ~2.4 GB AI model?**
  No. All manual remotes, Wi-Fi controls, schedules, and direct Assistant commands (`"nyalakan ac lg"`, `"matikan lampu"`) work completely without downloading any LLM weights. Only conversational explanations require importing or downloading a `.litertlm` model (or connecting **Google AI Edge Gallery** / a local server on `127.0.0.1`).
- **Why does a Smart Pump or Door Lock ask me twice?**
  High-risk appliances (`Door Locks`, `Garage Doors`, `Water Heaters`, `Gas Valves`, `Ovens`, `Circuit Breakers`, `EV Chargers`, `Water Pumps`) enforce confirmation dialogs and Child Lock checks so neither accidental taps nor voice commands can toggle them unexpectedly.
- **How do I troubleshoot or share device info without leaking Wi-Fi passwords?**
  Open **Settings → Hardware & Native Engine Diagnostics → Copy Diagnostics Summary**. It copies only safe runtime facts (Android version, IR frequencies, Rust ABI version, latest IR hex code, and AI token telemetry) with zero passwords or secrets.

</details>

### Clean Crayon Screenshots (`POCO X7 Pro`, Android 16)

| Workspace Onboarding | Clean Crayon Home | 3-Step Mi Remote Grid | LG + LG2 Dual Inverter AC |
| :---: | :---: | :---: | :---: |
| ![Onboarding](output/sprint-06/evidence/01-storage-onboarding.png) | ![Clean Home](output/sprint-06/evidence/02-home-clean-crayon.png) | ![Add IR Categories](output/sprint-06/evidence/03-add-ir-categories.png) | ![LG AC Brands](output/sprint-06/evidence/04-add-ir-ac-brands.png) |

| Unified IoT Catalog (`9,097`) | Smart Curtain (`Open \| Stop \| Close`) | Smart Bulb (`Color Wheel + K`) | Diagnostics & Licenses |
| :---: | :---: | :---: | :---: |
| ![IoT Catalog 9097](output/sprint-07/evidence/01-iot-catalog-9097.png) | ![Curtain Crayon](output/sprint-07/evidence/02-smart-curtain-crayon.png) | ![Bulb Color Wheel](output/sprint-07/evidence/03-smart-bulb-colorwheel.png) | ![Settings Diagnostics](output/sprint-06/evidence/07-settings-diagnostics.png) |

| AI Multi-Model & Edge Gallery | Live Saved IoT Cards | Open-Source Attributions | Local Wi-Fi & BLE Discovery |
| :---: | :---: | :---: | :---: |
| ![AI Edge Gallery](output/sprint-06/evidence/06-ai-multi-model-edge-gallery.png) | ![Saved IoT Home](output/sprint-07/evidence/00-home-saved-iot.png) | ![Dataset Attributions](output/sprint-06/evidence/08-dataset-attributions.png) | ![Wi-Fi Discovery](output/sprint-06/evidence/05-add-iot-discovery.png) |

---

## How RemotePlus Works Inside

For students or curious developers, five core engineering ideas power RemotePlus:

1. **Infrared Light as Morse Code (`Carrier Frequency` + `Microsecond Pulses`):**
   TVs and ACs read invisible LED flashes blinking around `38,000` times per second (`38 kHz`). A timing pattern like `[9000, 4500, 560, 560, ...]` tells the emitter *"stay ON for 9,000 µs, OFF for 4,500 µs..."*.
2. **Stateful AC Packets vs Single-Key TV Codes (`Rust ir-core`):**
   A TV volume key sends a tiny single command. An AC remote packs **your entire AC state** (Power + `24°C` + Cool + Fan + Swing + Eco/Quiet + Checksum math) into one packet on every tap — encoded safely in Rust across **15 stateful AC codecs**.
3. **Separate Read-Only Catalogs & User Database (`SQLite` Isolation):**
   Bundled catalogs (`12,124` IR profiles + `9,097` IoT schemas in `unified_ir_catalog.db.gz` and `unified_iot_catalog.db.gz`) stay isolated from your saved Room database (`remoteplus.db`), loading `30–40` items at a time so phone RAM stays low.
4. **Encrypted Hardware Vault (`Android Keystore AES-256-GCM`):**
   Local Tuya `localKey` and Xiaomi tokens never sit as plaintext inside Room or SAF backups — only meaningless UUID aliases exist in the database while secrets stay locked inside Android Keystore.
5. **Hybrid Router + Scoped AI Tool Buckets (`No Context Overflow`):**
   Fast everyday commands run deterministically in `AssistantIntentRouter`. Open-ended prompts go to `LiteRtAiEngine`, passing only the relevant `AssistantIntentBucket` schemas (`<= 7` tools, `< 650` overhead tokens, sliding `6`-turn history capped at `1536` tokens) so small local LLMs never hit prompt overflow.

```mermaid
flowchart TD
    UI["Jetpack Compose 5-Tab UI (Home / Energy / Smart / Assistant / Settings)"] --> VM["ViewModels & Unidirectional StateFlow"]
    VM --> AI["core:ai (AssistantIntentRouter + Scoped Buckets + LiteRtAiEngine 4096/2048)"]
    VM --> STT["core:speech (Offline ID / EN Push-to-Talk)"]
    VM --> IOT["core:iot (UniversalDeviceDispatcher, 9,097 IoT DB, 10+ LAN Adapters, Keystore Vault)"]
    VM --> IR["core:remote (IrDispatcher, 12,124 IR DB, 20 AC Profiles, 172 .ir Assets)"]
    VM --> DB["core:database (Room v7 MIGRATION_6_7 + SafWorkspaceManager + DataStore)"]
    AI --> IOT
    AI --> IR
    IOT --> IR
    IR --> BRIDGE["core:nativebridge (JNI ABI v1 / EncodeAcStateV2 + Eco Bits)"]
    IOT --> BRIDGE
    BRIDGE --> RUST["native/ir-core + ir-jni (Rust AC & Consumer Codecs, Validate CLI, Tuya CRC32)"]
```

---

## For Developers: Architecture & Build Guide

### Module Overview
- **Android / Kotlin:** `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, Kotlin `2.3.0`, AGP `8.13.2`, Compose BOM `2025.10.01`, Room `2.7.2` (`v7`), DataStore `1.1.3`, WorkManager `2.10.0`, Biometric `1.1.0`, ZXing `3.5.3`, LiteRT-LM `0.13.1`, R8 shrinking, `16 KB` ELF & `zipalign -P 16`.
- **Native Rust (`native/`):** `ir-core` (pure Rust IR & IoT codecs + `validate_catalog` CLI) & `ir-jni` (`catch_unwind` FFI boundary, pinned `ABI v1`).
- **Core Modules (`core/`):** `model`, `database`, `designsystem`, `nativebridge`, `remote`, `iot`, `ai`, `speech`.
- **Feature Modules (`feature/`):** `devices`, `remote`, `energy`, `automation`, `assistant`, `settings`.
- **Dataset Scripts (`tools/`):** `build_unified_ir_db.py` & `build_unified_iot_db.py`.

### Prerequisites & Verification Commands
Requires **JDK 17**, **Android SDK (`compileSdk 36`, NDK `28.0.13004108`)**, stable **Rust (`1.100.0`+, targets `aarch64-linux-android`, `x86_64-linux-android`)** with **`cargo-ndk`**, **Python 3.10+**, and **`npx` (`@fission-ai/openspec`)**.

```powershell
# 1. Rust formatting, strict Clippy lints, and workspace unit tests
cargo fmt --manifest-path native/Cargo.toml --check
cargo clippy --manifest-path native/Cargo.toml --workspace --all-targets --locked -- -D warnings
cargo test --manifest-path native/Cargo.toml --workspace --locked

# 2. Strict OpenSpec validation across all sprints (01..08)
npx @fission-ai/openspec validate --all --strict

# 3. Full JVM tests, Android Lint, R8 Release APK, and AndroidTest compilation
.\gradlew.bat --no-daemon :core:model:test testDebugUnitTest lintDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin

# 4. Physical Android device connected tests (example: POCO X7 Pro)
$env:ANDROID_SERIAL="<DEVICE_SERIAL>"
.\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest :app:connectedDebugAndroidTest --no-daemon
```

### CI & Releases
- `.github/workflows/ci.yml` runs on every PR and push to `main` (`rust-ir-core` -> `android-verify-and-r8`, ensuring zero committed `.litertlm`, `.jks`, `.keystore`, `.env`, or `.mcp.json`).
- `.github/workflows/release.yml` builds `zipalign -P 16` R8 APKs on semver tags (`v*.*.*`).

---

## For Researchers & Security Auditors

### Spec-Driven Rigor & Dataset Provenance (`GPL-3.0-or-later`)
- **OpenSpec Canon:** `12/12` validated change specs across `openspec/changes/` (`sprint-01`..`sprint-08`), traced cleanly to `output/sprint-01`..`output/sprint-08`.
- **IR Catalog (`unified_ir_catalog.db.gz`, `27,289,761` B gz / `103,784,448` B SQLite):** `12,124` validated profiles across `26` categories and `2,448` brands (`458,118` signals) curated from `10` license-verified sources (`MIT`/`CC0-1.0`/`GPL-3.0-or-later`), excluding `9` non-commercial/unlicensed sources and `20,684` deduplicated records.
- **IoT Catalog (`unified_iot_catalog.db.gz`, `3,071,911` B gz / `20,377,600` B SQLite):** `9,097` profiles (`38,454` entity schemas across `1,840` manufacturers) from `11` license-compatible upstream repos, excluding `XiaoMi/ha_xiaomi_home`, `blakadder/templates` (`EPL-2.0`), CSA `connectedhomeip` XML, and unlicensed template repos.

### Verified vs `BLOCKED` Boundaries (`v0.8.0`)

| Domain | Status (`v0.8.0`) | Observed Scope & Hardware Boundary |
| :--- | :---: | :--- |
| Rust Core & JNI (`ir-core` / `ir-jni`) | **PASS** | `22 + 3 = 25` tests (incl. LG `Eco`/`Quiet`/`LG_ESAVER_28BIT`), `cargo fmt --check`, `cargo clippy -- -D warnings` (`exit 0`). |
| OpenSpec Strict Contracts | **PASS** | `12 passed, 0 failed` (`npx @fission-ai/openspec validate --all --strict`). |
| Kotlin JVM Unit Test Suites | **PASS** | `44` Debug/Core XML suites (`138` test cases, incl. `108` bilingual router utterances, `LIST/SCHEDULE` & relative `temp_delta` checks), `0` failed, `0` skipped. |
| Android Lint & R8 Release APK (`16 KB`) | **PASS** | All-module `:app:lintDebug` + `lintVitalRelease` exit `0`; R8 Release APK (`87,185,961` B); `zipalign -c -P 16 4` exit `0`; `arm64-v8a` `libremoteplus_ir.so` `PT_LOAD` `align 2**14`. |
| Room `v1..v7` & Keystore AES-256-GCM (`POCO X7 Pro`) | **PASS** | `v0.8.0` (`versionCode=8`) installed on `2412DPC0AG` (Android 16); `:core:database` (`10/10`) & `:core:iot` (`1/1`) connected instrumentation tests passed. |
| App Compose UI Suite (`:app:connectedDebugAndroidTest`) | **BLOCKED** | Earlier unlocked POCO X7 Pro run completed `28` cases (`22` passed, `1` skip, `5` Sprint 08 UI test assertion mismatches); all `4` updated UI tests + `"Buka Smart"` compiled into `compileDebugAndroidTestKotlin`, re-run & post-fix screenshots blocked by device keyguard lock (`isKeyguardShowing=true`). |
| Live `.litertlm` Inference & Physical Appliances | **BLOCKED** | Deterministic router (`108/108`) & `< 650`-token scoped tool budget verified; live on-device `gemma-4-E2B-it.litertlm` run and physical external AC/lamp targets unavailable on bench (`BLOCKED`). |

---

## Documentation, Audits & License

- **Sprint 08 (Clean Crayon AC Remote, LG Energy Control `80%/60%/40%`, Hybrid Bilingual Assistant & Schedules):**
  - [summary.md](output/sprint-08/summary.md) | [checklist.md](output/sprint-08/checklist.md) | [test-results.md](output/sprint-08/test-results.md) | [AI_BENCHMARK.md](output/sprint-08/AI_BENCHMARK.md) | [screen-coverage.md](output/sprint-08/screen-coverage.md) | [device-compatibility.md](output/sprint-08/device-compatibility.md) | [openspec/sprint-08](openspec/changes/sprint-08-crayon-ac-eco-ai/proposal.md)
- **Sprint 07 (Unified IoT `9,097`, Multi-Protocol LAN, Dynamic Crayon Controllers & High-Risk Safety):**
  - [summary.md](output/sprint-07/summary.md) | [checklist.md](output/sprint-07/checklist.md) | [test-results.md](output/sprint-07/test-results.md) | [TEST_REPORT.md](output/sprint-07/TEST_REPORT.md) | [SECURITY_REVIEW.md](output/sprint-07/SECURITY_REVIEW.md) | [PERFORMANCE_REPORT.md](output/sprint-07/PERFORMANCE_REPORT.md) | [LICENSE_REPORT.md](output/sprint-07/LICENSE_REPORT.md) | [PROTOCOL_SUPPORT_MATRIX.md](output/sprint-07/PROTOCOL_SUPPORT_MATRIX.md) | [openspec/sprint-07](openspec/changes/sprint-07-universal-iot-profiles/proposal.md)
- **Sprint 06 (Unified IR `12,124`, `15` Rust AC Engines, Multi-Model Edge Gallery SAF & Clean Crayon UI):**
  - [summary.md](output/sprint-06/summary.md) | [checklist.md](output/sprint-06/checklist.md) | [test-results.md](output/sprint-06/test-results.md) | [TEST_REPORT.md](output/sprint-06/TEST_REPORT.md) | [SECURITY_REVIEW.md](output/sprint-06/SECURITY_REVIEW.md) | [PERFORMANCE_REPORT.md](output/sprint-06/PERFORMANCE_REPORT.md) | [DATASET_COVERAGE_REPORT.md](output/sprint-06/DATASET_COVERAGE_REPORT.md) | [DATASET_LICENSE_REPORT.md](output/sprint-06/DATASET_LICENSE_REPORT.md) | [openspec/sprint-06](openspec/changes/sprint-06-unified-ir-edge-ai-redesign/proposal.md)
- **Prior Sprints (`v0.1.0` – `v0.5.0`):** [Sprint 05](output/sprint-05/summary.md) | [Sprint 04 Rev 01](output/sprint-04/revision-01/summary.md) | [Sprint 04](output/sprint-04/summary.md) | [Sprint 03 Rev 03](output/sprint-03/revision-03/summary.md) | [Sprint 03 Rev 02](output/sprint-03/revision-02/summary.md) | [Sprint 03 Rev 01](output/sprint-03/revision-01/summary.md)
- **Architecture, Design, Security & Provenance:** [AGENTS.md](AGENTS.md) | [architecture.md](architecture.md) | [design.md](design.md) | [SECURITY.md](SECURITY.md) | [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)

**Copyright © 2026 Adrian Syah Abidin** — Licensed under **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** ([LICENSE](LICENSE)).
