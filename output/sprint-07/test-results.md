# Sprint 07 Verification & Test Results

- **Verification Date:** 2026-12-01
- **Version:** `0.7.0` (`versionCode = 7`)
- **Test Device (ADB):** Physical POCO X7 Pro (`2412DPC0AG`, serial `QSWSEMRKNFZ9LJRC`, Android `16`, `arm64-v8a`)

## 1. Automated Verification Summary (Post-Final-Edit)

| Check / Command | Scope | Result | Exit Code |
| :--- | :--- | :--- | :---: |
| `npx @fission-ai/openspec validate --all --strict` | Canonical specs `sprint-01`..`sprint-07` | **PASS** (`11 passed, 0 failed`) | `0` |
| `cargo test --manifest-path native/Cargo.toml --workspace --locked` | Rust `ir-core` (`21`) + `ir-jni` (`3`) incl. `iot_codec` CRC32 & `55aa` fuzz | **PASS** (`24 passed, 0 failed`) | `0` |
| `.\gradlew.bat :core:model:test testDebugUnitTest --no-daemon` | `UnifiedIotCatalogAndImporterTest`, `MultiVendorLanAndSafetyTest`, `AddDeviceViewModelTest`, `RemoteToolExecutorTest`, etc. | **PASS** (`41` XML suites / `126` tests, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat testReleaseUnitTest --no-daemon` | Release JVM unit test suites | **PASS** (`40` XML suites / `123` tests, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat :app:lintDebug :app:assembleDebug :app:assembleRelease --no-daemon` | Lint + Debug (`113,381,376` B) + R8 Release (`87,131,805` B) | **PASS** | `0` |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest --no-daemon` | Room `v1..v7` & `MIGRATION_6_7` | **PASS** (`10` passed, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat :core:iot:connectedDebugAndroidTest --no-daemon` | Hardware-backed `AndroidKeystoreCredentialStore` | **PASS** (`1` passed, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon` | `Sprint06And07EndToEndAndroidTest` (`>= 9,000` SQLite profiles, Lock interlock, Curtain, Color Wheel) + `TuyaParityAndroidTest` + full regression suite | **PASS** (`25` XML cases: `24` passed, `0` failed, `1` expected non-IR skip) | `0` |

## 2. Live Physical Device Verification (`QSWSEMRKNFZ9LJRC`)

1. **Unified IoT Catalog Browser (`evidence/01-iot-catalog-9097.png`):**
   - `Add Device -> Wi-Fi / LAN` opens `Unified Smart Home Catalog (9097 Profiles)` with category tabs (`Smart Plug (533)`, `Smart Bulb / LED (2042)`, etc.), searchable manufacturer selector (`Filter manufacturer (522)`), and paginated local profiles.
2. **Protocol Diversity & Saved Device Home (`evidence/00-home-saved-iot.png`):**
   - Saved `Curtain1` (`SMART_CURTAIN`) and `Bulb1` (`SMART_BULB`) via `Shelly HTTP / RPC` (`192.168.1.99` & `192.168.1.98`) in `Manual IP & Key`, persisting in Room `v7` across `am force-stop` and rendering clean 2-col cards with favorites and honest `Offline` availability pills.
3. **Dynamic Crayon IoT Controllers (`evidence/02-smart-curtain-crayon.png`, `evidence/03-smart-bulb-colorwheel.png`):**
   - **Smart Curtain (`Curtain1`):** Hand-drawn `CurtainPreviewSketch`, `50% Open` slider, and single-line `Open | Stop | Close` controls with honest `State: Unknown / Offline / No Live Readback`.
   - **Smart Bulb (`Bulb1`):** Brightness bar (`80%`), Color Temperature `2700–6500 K` gradient slider (`4000 K`), Canvas HSV `CrayonColorWheelPicker` (`#FFFFFF`), and quick presets (`Warm Amber`, `Soft Coral`, `Sage`).
4. **Logcat Stability:** `CRASH_OR_ANR_COUNT=0` across all onboarding, SQLite unpack, catalog search, save, and controller interactions.
