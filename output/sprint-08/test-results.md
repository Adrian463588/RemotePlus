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

---

## 3. Patch `v0.8.1` (`versionCode = 9`) Verification (`2026-12-07`)

- **Target Device (ADB):** Physical POCO X7 Pro (`QSWSEMRKNFZ9LJRC`, `2412DPC0AG`, Android `16` SDK `36`, USB)

| Command / Check | Scope | Result | Exit Code |
| :--- | :--- | :--- | :---: |
| `cargo fmt --all -- --check && cargo test --workspace --locked && cargo clippy --workspace --all-targets --locked -- -D warnings` (in `native/`) | Rust formatting, `22 ir-core + 3 ir-jni` unit tests, zero-warning clippy | **PASS** (`25 passed, 0 failed`) | `0` |
| `.\gradlew.bat --no-daemon --max-workers=2 :core:model:test ... :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin` | All 14 Gradle modules, new TDD cases in `AssistantRouterAndBudgetTest` & `AssistantSprint08Test`, `:app:lintDebug`, Debug APK (`113,501,940` B), Release APK (`87,203,237` B) | **PASS** (`1156` tasks) | `0` |
| `zipalign -P 16 -f 4` & `zipalign -c -P 16 4` | `16 KB` page alignment on Release APK (`87,203,237` B) | **PASS** (`ZIPALIGN_EXIT=0`) | `0` |
| `adb -s QSWSEMRKNFZ9LJRC install -r app\build\outputs\apk\debug\app-debug.apk` | Install `v0.8.1` (`versionCode=9`) onto unlocked POCO X7 Pro | **PASS** (`Success`) | `0` |
| `$env:ANDROID_SERIAL='QSWSEMRKNFZ9LJRC'; .\gradlew.bat --no-daemon --max-workers=2 :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.remoteplus.Sprint04UiRedesignAndroidTest"` | Live Compose viewport bounds & touch-target verification incl. refined `AcRemoteScreen` (`Ask Assistant` footer) on `2412DPC0AG - 16` | **PASS** (`3` tests on `2412DPC0AG - 16`, app re-installed afterward) | `0` |
| Live POCO X7 Pro E2E capture (`evidence/after/01-ac-remote-refined.png`, `02-ai-direct-command.png`) | Verified `"matikan ac lg"` -> `"Turning off LG AC in Bedroom — infrared signal sent."`, `"Direct mode · Offline"`, zero Regenerate/missing-model spam, and Clean Crayon AC footer | **PASS** (visually inspected) | `0` |
| `gh auth status` (repo description edit) | Updating GitHub repo description via `gh` CLI | **BLOCKED** (Go `gh.exe` Windows `x509` ignores sandbox `SSL_CERT_FILE`; see below) | `1` |
| `git credential approve` (`manager` helper) + `git ls-remote origin HEAD` | Persistent DPAPI Windows Credential Manager storage + non-interactive remote check | **PASS** (`APPROVE_EXIT=0`, `HEAD` resolved `b691329`) | `0` |
| `PATCH /repos/Adrian463588/RemotePlus` & `actions/runs` / `releases/tags/v0.8.1` (TLS via `SSL_CERT_FILE`) | Repository description update + CI/Release verification | **PASS** (`PATCH=200`; `RemotePlus GitHub Release` `v0.8.1` `completed/success` with `RemotePlus-v0.8.1-release-unsigned.apk` & `SHA256SUMS.txt`; `RemotePlus CI & DevSecOps` on `b691329` `in_progress` at check time) | `0` |

---

## 4. Patch `v0.8.2` (`versionCode = 10`) Verification (`2026-12-08`)

- **Target Device (ADB):** Physical POCO X7 Pro (`QSWSEMRKNFZ9LJRC`, `2412DPC0AG`, Android `16` SDK `36`, USB)

| Command / Check | Scope | Result | Exit Code |
| :--- | :--- | :--- | :---: |
| `cargo fmt --all -- --check && cargo test --workspace --locked && cargo clippy --workspace --all-targets --locked -- -D warnings` (in `native/`) | Rust workspace formatting, unit tests (`22 ir-core + 3 ir-jni`), zero-warning clippy | **PASS** (`25 passed, 0 failed`) | `0` |
| `.\gradlew.bat --no-daemon --max-workers=2 :core:model:test ... :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin` | All 14 Gradle modules incl. new TDD cases in `SpeechRecognizerAdapterTest` & `AssistantSprint08Test`, `:app:lintDebug`, Debug APK (`113,523,348` B), Release APK (`87,208,273` B) | **PASS** (`1156` tasks) | `0` |
| `zipalign -P 16 -f 4` & `zipalign -c -P 16 4` | `16 KB` page alignment on Release APK (`87,208,273` B) | **PASS** (`ZIPALIGN_EXIT=0`) | `0` |
| `adb -s QSWSEMRKNFZ9LJRC install -r app\build\outputs\apk\debug\app-debug.apk` & `dumpsys package com.remoteplus` | Physical POCO X7 Pro install (`versionCode=10`, `versionName=0.8.2`) | **PASS** (`Success`, verified installed) | `0` |
| `Sprint04UiRedesignAndroidTest` & live mic logcat/UI capture (`v0.8.2`) on `QSWSEMRKNFZ9LJRC` | Post-install foreground UI & mic capture test | **BLOCKED** (`isKeyguardShowing=true` / `mDreamingLockscreen=true`) | N/A |

---

## 5. Minor Release `v0.9.0` (`versionCode = 11`) Home Screen Widgets Verification (`2026-12-08`)

- **Target Device (ADB):** Physical POCO X7 Pro (`QSWSEMRKNFZ9LJRC`, `2412DPC0AG`, Android `16` SDK `36`, USB)

| Command / Check | Scope | Result | Exit Code |
| :--- | :--- | :--- | :---: |
| `cargo fmt --all -- --check && cargo test --workspace --locked && cargo clippy --workspace --all-targets --locked -- -D warnings` (in `native/`) | Rust workspace formatting, unit tests (`22 ir-core + 3 ir-jni`), zero-warning clippy | **PASS** (`25 passed, 0 failed`) | `0` |
| `.\gradlew.bat --no-daemon --max-workers=2 :feature:settings:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` | Incl. `WidgetActionExecutorTest` (AC/TV IR, Plug/Bulb LAN, Child Lock, AI IR+LAN prompts, multi-instance isolation), `:app:lintDebug`, Debug APK (`113,650,684` B), Release APK (`87,252,553` B) | **PASS** (`1089` tasks) | `0` |
| `zipalign -P 16 -f 4` & `zipalign -c -P 16 4` | `16 KB` page alignment on Release APK (`87,252,553` B) | **PASS** (`ZIPALIGN_EXIT=0`) | `0` |
| `adb -s QSWSEMRKNFZ9LJRC install -r app\build\outputs\apk\debug\app-debug.apk` & `pm query-receivers / query-activities` | Install `v0.9.0` (`versionCode=11`) and verify `DeviceRemoteWidgetProvider`, `AiAssistantWidgetProvider`, `DeviceWidgetConfigureActivity` | **PASS** (`Success`, all 3 components resolved) | `0` |
