# Sprint 09 Test Results

Environment: Windows (`win32`), NDK `28.0.13004108`, Android SDK `compileSdk 36`, build-tools `36.0.0`, Gradle `8.13` (`--no-daemon --max-workers=2`).

## 1. OpenSpec Validation
```text
npx @fission-ai/openspec validate --all --strict
Exit code: 0
Totals: 13 passed, 0 failed (13 items)
```

## 2. Rust TDD RED → GREEN + Clippy
- **RED:**
  ```text
  cargo test --manifest-path native/Cargo.toml samsung_ac
  Exit code: 1
  samsung_ac_extended_power_on_matches_irremote_esp8266_and_flipper_golden_vectors: left: 231, right: 349
  samsung_ac_extended_power_off_matches_irremote_esp8266_golden_vectors: left: 231, right: 349
  samsung_ac_state_frames_special_modes_and_android_limits: left: 231, right: 233
  ```
- **GREEN + Lint:**
  ```text
  cargo fmt --manifest-path native/Cargo.toml --all
  cargo test --manifest-path native/Cargo.toml --workspace --locked
  cargo clippy --manifest-path native/Cargo.toml --workspace --all-targets --locked -- -D warnings
  Exit code: 0 (TEST_EXIT=0 CLIPPY_EXIT=0)
  ir-core: 25 passed; 0 failed
  ir-jni: 3 passed; 0 failed
  clippy: 0 warnings
  ```

## 3. Kotlin Unit Tests, Lint, Debug & R8 Release Build
- **First run (caught stale-trigger bug in `UniversalDeviceDispatcher`):**
  `UniversalDispatcherAutomationLockTest > universal dispatcher propagates POWER_ON and POWER_OFF triggers for samsung ac FAILED`
  `expected: <[(true, POWER_ON), (false, POWER_OFF)]> but was: <[(true, POWER_ON), (false, POWER_ON)]>`
- **Final green run after fix + `v0.9.1` (`versionCode = 12`) bump:**
  ```text
  .\gradlew.bat --no-daemon --max-workers=2 testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin
  Exit code: 0
  BUILD SUCCESSFUL in 9m 5s (1159 actionable tasks: 250 executed, 909 up-to-date)
  JUnit XML tally across all modules: TOTAL_TESTS=148 FAILURES=0 ERRORS=0
  ```

## 4. APK Artifact & 16 KB Alignment Check
```text
app/build/outputs/apk/debug/app-debug.apk            113,651,308 bytes
  lib/arm64-v8a/libremoteplus_ir.so                      390,600 bytes (stored uncompressed, compress=0)
  lib/x86_64/libremoteplus_ir.so                         423,808 bytes (stored uncompressed, compress=0)
app/build/outputs/apk/release/app-release-unsigned.apk 87,253,177 bytes
  lib/arm64-v8a/libremoteplus_ir.so                      390,600 bytes (stored uncompressed, compress=0)
  lib/x86_64/libremoteplus_ir.so                         423,808 bytes (stored uncompressed, compress=0)
zipalign.exe -c -P 16 4 <temp-aligned-copy>
Exit code: 0 (ZIPALIGN_EXIT=0)
```

## 5. Physical Hardware Verification (`S09-06`)
```text
adb devices -l
Exit code: 0
List of devices attached
(empty)
```
Status: **BLOCKED** — POCO X7 Pro (`2412DPC0AG`) was not connected via ADB and the bedroom Samsung split AC was not available for live observation during this session.
