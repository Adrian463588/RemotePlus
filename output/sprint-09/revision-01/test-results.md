# Sprint 09 Revision-01 Test Results (`v0.9.2`)

## 1. Rust TDD RED → GREEN + Clippy
- RED: `cargo test --manifest-path native/Cargo.toml coolix_24bit_emits` → exit `1` (`left: 99, right: 199`)
- GREEN + Clippy: `cargo fmt --all && cargo test --workspace --locked && cargo clippy --workspace --all-targets --locked -- -D warnings` → exit `0` (`ir-core: 26 passed`, `ir-jni: 3 passed`, `0` warnings)

## 2. OpenSpec Strict Validation
- `npx @fission-ai/openspec validate --all --strict` → exit `0` (`13 passed, 0 failed`)

## 3. Gradle Full Verification & Build (`v0.9.2`, `versionCode = 13`)
- Command: `.\gradlew.bat --no-daemon --max-workers=2 testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease :app:compileDebugAndroidTestKotlin`
- Result: exit `0`, `BUILD SUCCESSFUL in 7m 23s` (`1159 actionable tasks: 292 executed, 867 up-to-date`)
- JUnit XML tally: `TOTAL_TESTS=150 FAILURES=0 ERRORS=0`
- APKs:
  - `app/build/outputs/apk/debug/app-debug.apk` (`113,651,532` bytes)
  - `app/build/outputs/apk/release/app-release-unsigned.apk` (`87,253,401` bytes)
- `zipalign -c -P 16 4` on temp aligned copy: `ZIPALIGN_EXIT=0`

## 4. POCO X7 Pro On-Device Verification (`2412DPC0AG`, Android 16, `arm64-v8a`)
- `adb -s QSWSEMRKNFZ9LJRC install -r -d app/build/outputs/apk/debug/app-debug.apk` → `Success` (`versionCode=13`, `versionName=0.9.2`, `primaryCpuAbi=arm64-v8a`)
- `:core:database:connectedDebugAndroidTest` → `10 passed, 0 failed, 0 errors`
- `:core:iot:connectedDebugAndroidTest` → `1 passed, 0 failed, 0 errors`
- `:app:connectedDebugAndroidTest` (`Sprint09SamsungAcHardwareAndroidTest`) → `2 passed, 0 failed, 0 errors` (`BUILD SUCCESSFUL in 1m 12s`, `APP_S09_CONNECTED_EXIT=0`)
- Logcat (`Sprint09IrVerify`):
  - `Hardware IR transmit completed: 38000 Hz, 349 pulses (physical AC response requires human observation)`
  - `ARM64 JNI Samsung AC OK: on=349p/277434us, off=349p, state=233p, word=0x-6d017fef; OEM: coolix=199p/0xb2bf40, kelv=279p, midea=199p`
- Clean reinstall after tests (`adb install -r -d`) → `Success`, cold start `859 ms`.
- Redacted log: `output/sprint-09/revision-01/evidence/adb-device-verification.log`.

## 5. Physical Rented-Room Samsung AC Status (`S09-06`)
**BLOCKED** — awaiting user testing of all 4 Samsung profiles directly against the unit.
