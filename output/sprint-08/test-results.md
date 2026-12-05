# Sprint 08 Verification & Test Results

- **Verification Date:** 2026-12-01 – 2026-12-05
- **Version:** `0.8.0` (`versionCode = 8`)
- **Target Device (ADB):** Physical POCO X7 Pro (`2412DPC0AG`, `rodin_global`, Android `16` SDK `36`, `arm64-v8a`, `192.168.0.2:45403`)

## 1. Automated Verification Summary

| Command / Check | Scope | Result | Exit Code |
| :--- | :--- | :--- | :---: |
| `cargo fmt --manifest-path native/Cargo.toml -- --check` | Rust workspace formatting | **PASS** | `0` |
| `cargo clippy --manifest-path native/Cargo.toml --workspace --all-targets --locked -- -D warnings` | Zero-warning strict Clippy | **PASS** | `0` |
| `cargo test --manifest-path native/Cargo.toml --workspace --locked` | `ir-core` (`22`) + `ir-jni` (`3`) incl. LG Eco/Quiet/`LG_ESAVER_28BIT` vectors | **PASS** (`25 passed, 0 failed`) | `0` |
| `.\gradlew.bat --no-daemon --max-workers=2 :core:model:test ... :app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin` | Post-polish verification across all 15 modules: `44` Debug/Core XML suites (`138` tests, `0` failed, `0` skipped), `:app:lintDebug`, `lintVitalRelease`, R8 Release APK (`87,185,961` B), and AndroidTest compile | **PASS** (`1111` tasks) | `0` |
| `zipalign -c -P 16 4` & `llvm-objdump -p libremoteplus_ir.so` | `16 KB` APK zip alignment on Release APK (`87,185,961` B) + `arm64-v8a` `PT_LOAD` `align 2**14` | **PASS** | `0` |
| `adb -s 192.168.0.2:45403 install -r app\build\outputs\apk\debug\app-debug.apk` | Install `v0.8.0` (`versionCode=8`) onto POCO X7 Pro | **PASS** (`Success`) | `0` |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest` | Room `v1..v7` migration (`10/10`) + Android Keystore AES-256-GCM (`1/1`) on `2412DPC0AG - 16` | **PASS** (`11 passed, 0 failed`) | `0` |
| `.\gradlew.bat :app:connectedDebugAndroidTest` (`task-8835`, prior to UI test updates) | `27` cases (`28` finished incl. expected skip) | **FAIL** (`22` passed, `1` skip, `5` UI test assertions failed — updated below) | `1` |
| `.\gradlew.bat :app:compileDebugAndroidTestKotlin :app:packageDebugAndroidTest` (`task-8891` after fixing `5` UI test assertions) | Updated `MiRemoteParityAndroidTest`, `Sprint04UiRedesignAndroidTest`, `Sprint04ContinuationAndroidTest`, `Sprint08UiAndAssistantAndroidTest` | **PASS** (`app-debug-androidTest.apk` built cleanly; live execution blocked by `isKeyguardShowing=true`) | `1` (device locked) |
| Live `gemma-4-E2B-it.litertlm` & Physical LG AC / Smart Lamp Hardware | On-device inference metrics & physical appliance actuation | **BLOCKED** | N/A |

## 2. Notes on `:app:connectedDebugAndroidTest` (`task-8835` & `task-8891`)
- In `task-8835` (`28` instrumented methods, `1` expected skip on non-IR guard `actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`), `22` tests passed and `5` UI assertions failed due to Sprint 08 UX changes and test-harness locale setup:
  1. `MiRemoteParityAndroidTest` & `Sprint04UiRedesignAndroidTest`: `"Swing"` appeared in both Hero state badge and Quick Action tile (`onAllNodesWithText("Swing").onLast()` added).
  2. `Sprint04ContinuationAndroidTest`: Updated assertions for Sprint 08 calm bubble (`State confirmed`, `Open IR Lab`) and overflow menu `More options -> Clear session`.
  3. `Sprint08UiAndAssistantAndroidTest`: Added `ContextWrapper(activity)` + `createConfigurationContext(idConfig)` so Compose `stringResource()` resolves `values-in` cleanly in both `id-ID` dark/200% tests.
- The 4 updated test files compiled and packaged cleanly into `app-debug-androidTest.apk` in `task-8891`, but execution hit `isKeyguardShowing=true` (`No compose hierarchies found`).
- Baseline screenshots from pre-Sprint 08 state are preserved under [evidence/baseline/](evidence/baseline/).
