# Sprint 03 Revision 03 — Test & Hardware Evidence Report

- **Physical Device Under Test:** POCO X7 Pro (`2412DPC0AG`, Android `16` / API `36`, `arm64-v8a`), ADB serial `QSWSEMRKNFZ9LJRC`
- **Local Network Probe:** `arp -a` (`21` RFC1918 entries) TCP `6668` probe returned `TUYA_6668_HITS=` (empty) — no physical Tuya LAN device present on test subnet.

| Suite / Command | Exit Code | Result Summary |
| :--- | :---: | :--- |
| `npx --yes @fission-ai/openspec validate --all --strict` | `0` | `6 passed, 0 failed` |
| `cargo fmt --check && cargo test --locked && cargo clippy --all-targets -- -D warnings` (in `native/`) | `0` | `18` `ir-core` + `2` `ir-jni` = `20` passed, `0` warnings |
| `.\gradlew.bat test testDebugUnitTest --console=plain` | `0` | `556` tasks; XML: `91` debug + `91` release passed, `0` failed, `0` skipped (`29` files) |
| `.\gradlew.bat :app:lintDebug :app:assembleDebug :app:assembleRelease --console=plain` | `0` | `1079` tasks; `app-release-unsigned.apk` (`55,642,364` bytes) |
| `zipalign -c -P 16 4` & NDK `llvm-readobj --program-headers` | `0` | All 6 `arm64-v8a` `.so` libs (`libremoteplus_ir.so`, `libLiteRt.so`, `libLiteRtClGlAccelerator.so`, `liblitertlm_jni.so`, `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so`) show `PT_LOAD` `Alignment: 16384` |
| Temporary R8 signed cold-launch check on `QSWSEMRKNFZ9LJRC` | `0` | `apksigner` exit `0`, `INSTALL_EXIT=0`, `Cold` launch `711 ms`, `R8_FATAL_COUNT=0`, temp APKs deleted & uninstalled |
| `.\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest --console=plain` | `0` | `:core:database` `7/7` passed (`migrate4To5` + `migrate1To5`); `:core:iot` `1/1` passed (Keystore AES-GCM) |
| `.\gradlew.bat :app:connectedDebugAndroidTest --console=plain` | `0` | `14` cases executed (`13` passed including `Sprint03EndToEndAndroidTest` & `TuyaParityAndroidTest`, `1` non-IR check skipped on physical IR device, `0` failed) |
| Physical Tuya LAN smart plug / bulb hardware toggle | `N/A` | `BLOCKED` — zero Tuya port-6668 LAN devices on subnet (`codec`, `EnergyEngine`, and loopback `UniversalDeviceDispatcher` verified `PASS`) |
