# RemotePlus Sprint 03 (Revision 02) — Verification Checklist

Status taxonomy: `PASS`, `FAIL`, `BLOCKED`, `NOT RUN`, `N/A` (per `AGENTS.md`).

| Check Item | Status | Evidence & Rationale |
|---|---|---|
| OpenSpec `sprint-03-mi-remote-parity` validated strictly | `PASS` | `npx --yes @fission-ai/openspec validate --all --strict` exited `0` (`5 passed, 0 failed`). |
| Scope & ownership respected (OpenSpec canonical; GPL-3.0-or-later; zero proprietary Mi assets) | `PASS` | Zero binary Mi assets imported; 48 `.ir` assets SHA-256 verified from `Lucaslhm/Flipper-IRDB` (`CC0-1.0`); 9 AC encoders clean-room implemented in Rust. |
| Rust formatting, 20 workspace unit tests & Clippy (`-D warnings`) | `PASS` | `cargo fmt --all -- --check` (0), `cargo test --workspace --locked` (`18 ir-core + 2 ir-jni = 20` passed, 0 failed), `cargo clippy --workspace --all-targets --locked -- -D warnings` (0). |
| Gradle JVM unit tests (`test`, `testDebugUnitTest`) across all 27 suites | `PASS` | Exited `0`; `82` debug + `82` release (`164` total suite test executions), `0` failures, `0` skips. |
| Android Lint (`:app:lintDebug`, `:app:lintVitalRelease`) | `PASS` | Exited `0` during post-fix verification (`task-2600`). |
| Room `v1 -> v2 -> v3 -> v4` migration & DAO persistence on POCO X7 Pro | `PASS` | `:core:database:connectedDebugAndroidTest` on `QSWSEMRKNFZ9LJRC`: `5/5` passed (`0` failures, `0` skips). |
| Android Keystore AES-256-GCM IoT Vault on POCO X7 Pro | `PASS` | `:core:iot:connectedDebugAndroidTest` on `QSWSEMRKNFZ9LJRC`: `1/1` passed (`0` failures, `0` skips). |
| Physical IR emission, Mi Remote 18-category parity, AC UI & E2E instrumentation tests | `PASS` | `:app:connectedDebugAndroidTest` on `QSWSEMRKNFZ9LJRC`: `13` passed, `0` failed (`1` skipped `DeviceStatusAndroidTest.actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain` legitimately via `assumeFalse(FEATURE_CONSUMER_IR)`). |
| Physical external TV / AC / appliance receiver reaction verification | `BLOCKED` | Android Consumer IR is transmit-only with no return channel and no external IR receiver fixtures exist in the testbench; phone emitter transmission verified `SENT_UNVERIFIED` on POCO X7 Pro hardware (`30–56 kHz`). |
| Physical smart plug / `.litertlm` model weights benchmarks | `BLOCKED` | Inherited external hardware/weights blocker unchanged from Revision 01. |
| R8 Release APK build, `zipalign -P 16`, 16 KB ELF alignment & POCO X7 Pro smoke launch | `PASS` | `app-release-unsigned.apk` (`55,462,036` bytes), `zipalign -c -P 16 4` exit `0`, 4 `PT_LOAD` segments `16384` aligned, temporary debug-signed `apksigner verify` v2/v3 true, cold launch `889 ms`, `R8_FATAL_COUNT=0`. |
| Clean POCO X7 Pro screenshot evidence (`01`..`07`) visually verified | `PASS` | All 7 PNGs in `evidence/` captured cleanly via `adb shell screencap -p` + `adb pull` and inspected (`04-ac-remote-more-sheet.png` nav-bar overlap fixed & re-verified). |
| Secret & prohibited artifact scan | `PASS` | Synthetic `testLocalKey` in `TuyaPacketAndLoopbackTest.kt` only; zero real secrets, keystores, APKs, or model weights staged/committed. |
