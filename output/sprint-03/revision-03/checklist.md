# Sprint 03 Revision 03 — Verification Checklist

| Check | Status | Evidence & Rationale |
| :--- | :---: | :--- |
| Requirements & OpenSpec scenarios reviewed | PASS | `openspec/changes/sprint-03-tuya-parity/` (`6 passed, 0 failed`, `--strict`) |
| No out-of-scope features (ads, Plus tiers, cloud weather, AI Notes) | PASS | Reviewed `DevicesHomeScreen`, `SmartHubScreen`, `EnergyDashboardScreen`, `SmartPlugDetailScreen` |
| Rust formatting, tests, and Clippy lints | PASS | `cargo fmt --check`, `cargo test --locked` (`18` `ir_core` + `2` `ir_jni`), `cargo clippy -- -D warnings` (exit `0`) |
| JVM unit tests (`test` & `testDebugUnitTest`) | PASS | `91` debug + `91` release (`0` failed, `0` skipped, `29` suites, `.\gradlew.bat test testDebugUnitTest`) |
| Android Lint & Release R8 Build + 16 KB ELF Alignment | PASS | `:app:lintDebug :app:assembleDebug :app:assembleRelease` (`55,642,364` B), `zipalign -c -P 16 4` exit `0`, 6 `.so` libs `PT_LOAD 16384`, `711 ms` cold launch (`R8_FATAL_COUNT=0`) |
| Room `v1 -> v5` migration & Keystore AES-GCM on device | PASS | `QSWSEMRKNFZ9LJRC`: `:core:database` (`7/7`), `:core:iot` (`1/1`) |
| `:app` UI, Permissions & Tuya-parity connected tests | PASS | `QSWSEMRKNFZ9LJRC`: `14` cases (`13` passed, `1` no-emitter check skipped on IR hardware, `0` failed); `CAMERA` & `RECORD_AUDIO` verified `PERMISSION_DENIED` on launch |
| Visual screenshot inspection (`01`–`08`) | PASS | All 8 PNGs under `output/sprint-03/revision-03/evidence/screenshots/` inspected directly via `read_file` |
| Physical Tuya LAN Plug / Bulb Hardware Actuation | BLOCKED | Subnet ARP scan found `21` hosts and `0` Tuya port `6668` endpoints; loopback codec & dispatcher verified `PASS` |
| Dependency licenses & third-party notices updated | PASS | Added `com.google.zxing:core:3.5.3` (`Apache-2.0`) to `THIRD_PARTY_NOTICES.md` |
| No secrets, keystores, APKs, or out-of-scope files committed | PASS | Temporary signing APKs deleted; untracked Sprint 04 prompt/PRD excluded from staging |
