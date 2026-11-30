# Sprint 05 Verification & Test Results

- **Verification Date:** 2026-11-30
- **Test Device (ADB):** Physical POCO X7 Pro (`2412DPC0AG`, serial `QSWSEMRKNFZ9LJRC`, Android `16`, `arm64-v8a`, hardware `ConsumerIrManager` present, `bluetooth_le` & `camera` present)
- **Commit / Branch:** `feat/sprint-05-saf-ai-ir-redesign` (`versionCode = 5`, `versionName = "0.5.0"`)

## 1. Automated Verification Summary (All Run Post-Final-Edit)

| Check / Command | Scope | Result | Exit Code |
| :--- | :--- | :--- | :---: |
| `npx @fission-ai/openspec validate --all --strict` | 9 OpenSpec changes (`sprint-01`..`sprint-05`) | **PASS** (`9 passed, 0 failed`) | `0` |
| `cargo fmt --manifest-path native/Cargo.toml --check` | Rust `ir-core` + `ir-jni` formatting | **PASS** | `0` |
| `cargo clippy --manifest-path native/Cargo.toml --all-targets -- -D warnings` | Rust strict lint warnings | **PASS** | `0` |
| `cargo test --manifest-path native/Cargo.toml --workspace --locked` | `ir-core` (`18`) + `ir-jni` (`2`) | **PASS** (`20 passed, 0 failed`) | `0` |
| `.\gradlew.bat :core:model:test testDebugUnitTest --offline` | Kotlin Debug JVM unit suites | **PASS** (`36` XML suites / `109` tests, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat testReleaseUnitTest --offline` | Kotlin Release JVM unit suites | **PASS** (`36` XML suites / `109` tests, `0` failed, `0` skipped) | `0` |
| `.\gradlew.bat :app:lintDebug --offline` | Android Lint across app + modules | **PASS** | `0` |
| `.\gradlew.bat :app:assembleDebug :app:assembleRelease --offline` | Debug APK (`78,160,449` B) + R8 Release APK (`56,106,248` B) | **PASS** | `0` |
| `zipalign -c -P 16 4 app-release-unsigned.apk` + `llvm-readobj --program-headers` | 16 KB APK zip alignment & all 6 `arm64-v8a` `.so` (`libandroidx.graphics.path.so`, `libdatastore_shared_counter.so`, `libLiteRt.so`, `libLiteRtClGlAccelerator.so`, `liblitertlm_jni.so`, `libremoteplus_ir.so`) | **PASS** (`ZIPALIGN_EXIT=0`, `PT_LOAD Alignment: 16384`) | `0` |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest --offline` | `DatabaseMigrationTest` (`v1 -> v6`) on POCO X7 Pro | **PASS** (`8 passed, 0 failed, 0 skipped`) | `0` |
| `.\gradlew.bat :core:iot:connectedDebugAndroidTest --offline` | `AndroidKeystoreCredentialStoreAndroidTest` on POCO X7 Pro | **PASS** (`1 passed, 0 failed, 0 skipped`) | `0` |
| `.\gradlew.bat :app:connectedDebugAndroidTest --offline` | `DeviceStatusAndroidTest`, `MiRemoteParityAndroidTest`, `Sprint03EndToEndAndroidTest`, `Sprint04ContinuationAndroidTest`, `Sprint04UiRedesignAndroidTest`, `Sprint05FixesAndPermissionsAndroidTest`, `TuyaParityAndroidTest`, `TvPairingAndRemoteAndroidTest` | **PASS** (`22` total: `21` passed, `0` failed, `1` expected skip on IR device `actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`) | `0` |

## 2. Live Interactive Verification & Logcat Audit on POCO X7 Pro (`QSWSEMRKNFZ9LJRC`)

1. **Cold Launch → SAF Folder Onboarding & `OpenDocumentTree` Picker (`01-storage-onboarding.png`, `02-saf-folder-picker-open.png`)**
   - `StorageOnboardingScreen` launched cleanly (`TotalTime: 826ms`).
   - Tapping `Select Storage Folder` launched native OS `com.google.android.documentsui/com.android.documentsui.picker.PickActivity` without `requestCode` crash or `ActivityNotFoundException`.
   - Selecting `Use App-Private Storage` transitioned cleanly on `Dispatchers.Main` into Crayon Home (`03-home-clean-crayon.png`).
2. **Strict Brand Pairing, Save-to-Home Reset & Persistence Across `am force-stop` (`04-pair-ac-lg.png`, `04b-pair-ac-confirmed.png`, `05-home-saved-lg-ac.png`, `06-home-persisted-after-relaunch.png`, `07-ac-remote-clean.png`)**
   - `Add Device -> Air Conditioner -> LG` showed `Profile 1 of 4` strictly scoped to LG (`LG Split AC Standard (28-bit Checksum)`).
   - Tapping `Test Power` -> `Yes, it worked` -> `Save device` returned to `Home` with `LG AC` at the top viewport.
   - Executed `adb shell am force-stop com.remoteplus` followed by cold relaunch (`TotalTime: 872ms`): `LG AC` remained persisted and opened directly into the single-viewport AC remote.
3. **Runtime Permissions, Wi-Fi / BLE Discovery, Camera2 QR Preview & `.litertlm` SAF Picker (`08-wifi-scan-permission-or-result.png`, `08b-bt-permission-or-result.png`, `09-camera-permission-dialog.png`, `10-qr-camera-preview-live.png`, `11-ai-assistant-clean.png`, `13-settings-slate-2x.png`)**
   - `Wi-Fi / LAN -> Scan Local Network` and `Bluetooth Discovery` triggered native `NEARBY_WIFI_DEVICES` / `BLUETOOTH_SCAN` dialogs cleanly and ran local scan without crashes.
   - `Scan QR Code -> Enable Camera Scanner` prompted native Camera permission only on tap (`PRIV-01`), started live Camera2 preview (`Pause Camera Scanner`), and closed camera resources cleanly on Back.
   - `Settings -> Select .litertlm via SAF` opened `com.google.android.documentsui/com.android.documentsui.picker.PickActivity` cleanly without error.
   - Checked `AI` tab (`Download AI Model` rendered untruncated via `FlowRow` beside `View on Hugging Face`, with clean 2-line unverified footer) and `Settings` in Slate dark theme.
4. **Logcat Audit:** `adb -s QSWSEMRKNFZ9LJRC logcat -d -v brief *:E` scanned after all instrumentation and interactive tests showed **0** `FATAL EXCEPTION`, **0** `AndroidRuntime` crashes, and **0** `com.remoteplus` exceptions.
