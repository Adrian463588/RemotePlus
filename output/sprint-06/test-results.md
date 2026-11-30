# Sprint 06 Verification & Test Results

- **Verification Date:** 2026-12-01
- **Test Device (ADB):** Physical POCO X7 Pro (`2412DPC0AG`, serial `QSWSEMRKNFZ9LJRC`, Android `16`, `arm64-v8a`, `ConsumerIrManager` ready `30000..56000 Hz`, `com.google.ai.edge.gallery` v`1.0.23` installed, `305G` free)
- **Branch:** `feat/sprint-06-unified-ir-edge-ai-redesign` (`versionCode = 7`, `versionName = "0.7.0"`)

## 1. Automated Verification Summary (Post-Final-Edit)

| Check / Command | Scope | Result | Exit Code |
| :--- | :--- | :--- | :---: |
| `npx @fission-ai/openspec validate --all --strict` | 11 OpenSpec changes (`sprint-01`..`sprint-07`) | **PASS** (`11 passed, 0 failed`) | `0` |
| `cargo fmt --manifest-path native/Cargo.toml --check` | Rust `ir-core` + `ir-jni` formatting | **PASS** | `0` |
| `cargo clippy --manifest-path native/Cargo.toml --all-targets -- -D warnings` | Rust workspace strict lints | **PASS** | `0` |
| `cargo test --manifest-path native/Cargo.toml --workspace --locked` | `ir-core` (`21`) + `ir-jni` (`3`) including `lg2_dual_inverter` & extended protocols | **PASS** (`24 passed, 0 failed`) | `0` |
| `.\gradlew.bat :core:model:test testDebugUnitTest --no-daemon` | Debug JVM unit suites (`UnifiedIrCatalogAndImporterTest`, `EdgeGalleryAndLocalServerTest`, `AddDeviceViewModelTest`, etc.) | **PASS** (`41` XML suites / `126` tests, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat testReleaseUnitTest --no-daemon` | Release JVM unit suites | **PASS** (`40` XML suites / `123` tests, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat :app:lintDebug --no-daemon` | Full Android Lint across app + library modules | **PASS** | `0` |
| `.\gradlew.bat :app:assembleDebug :app:assembleRelease --no-daemon` | Debug APK (`113,381,376` B) + R8 Release APK (`87,131,805` B) | **PASS** | `0` |
| `zipalign -c -P 16 -v 4 app-release-unsigned.apk` + `llvm-readobj --program-headers` | `build-tools/36.0.0` 16 KB alignment & all 6 `arm64-v8a` `.so` (`Alignment: 16384`) | **PASS** | `0` |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest --no-daemon` | `DatabaseMigrationTest` (`v1 -> v7`, `MIGRATION_6_7`) on POCO X7 Pro | **PASS** (`10` passed, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon` | `Sprint06And07EndToEndAndroidTest`, `MiRemoteParityAndroidTest`, `TvPairingAndRemoteAndroidTest`, `Sprint04ContinuationAndroidTest`, `Sprint05FixesAndPermissionsAndroidTest`, `DeviceStatusAndroidTest`, etc. | **PASS** (`25` XML cases: `24` passed, `0` failed, `1` expected skip on IR device `actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`) | `0` |

## 2. Live Physical Device Walkthrough & Logcat Evidence (`QSWSEMRKNFZ9LJRC`)

1. **Cold Launch & SAF Onboarding (`01-storage-onboarding.png`, `02-home-clean-crayon.png`):**
   - Cold start launched cleanly (`LaunchState: COLD`, `TotalTime: 791–857 ms`, `WaitTime: 797–859 ms`).
   - Home screen prioritizes Saved devices first, moves hardware/bridge blocks into a compact footer (`IR Blaster Ready · Native Engine v1  Diagnostics`).
2. **3-Step Mi Remote Funnel & SQLite Catalog (`03-add-ir-categories.png`, `04-add-ir-ac-brands.png`):**
   - `Add Device -> Infrared` displays clean 2-col category tiles across 26 IR categories; selecting `Air Conditioner` opens single searchable brand selector (`Filter brands (209 shown)`) with both `LG · Split AC Standard (28-bit Checksum)` and `LG · Dual Inverter Split AC (3200/9900 us)`.
   - `Sprint06And07EndToEndAndroidTest` verified live SQLite unpacking (`irTotal >= 12_000`) and Rust JNI `LG2_DUAL_28BIT` encoding directly on `2412DPC0AG`.
3. **AI Multi-Model / Edge Gallery, Settings Diagnostics & Dataset Attributions (`06-ai-multi-model-edge-gallery.png`, `07-settings-diagnostics.png`, `08-dataset-attributions.png`):**
   - Verified `AI` model card (`Download AI Model`, `Select .litertlm`, `SAF Models Folder`, `Open Edge Gallery`, `View on Hugging Face`).
   - Verified **Settings → Hardware & Native Engine Diagnostics** (disclosing live `30000–56000 Hz` IR Blaster + `Rust Native IR Engine Ready · JNI ABI v1`) and dynamic **Open-Source Dataset Attributions** modal listing live SQLite repo counts, SHAs, and SPDX licenses.
4. **Logcat Stability:** `adb -s QSWSEMRKNFZ9LJRC logcat -d -v brief *:E` scanned after UI flows confirmed `CRASH_OR_ANR_COUNT=0` (`0` `FATAL EXCEPTION`, `0` `AndroidRuntime`, `0` `ANR in`).
