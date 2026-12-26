# Sprint 09 Revision-01 Checklist (`v0.9.2`)

| Check | Status | Evidence |
| :--- | :--- | :--- |
| Coolix 24-bit 2-burst (`199`p, `5244 µs` gap) TDD RED → GREEN | **PASS** | `cargo test --workspace --locked` (`26/26 ir-core + 3/3 ir-jni`), `clippy -- -D warnings` exit `0` |
| 3 Samsung OEM native AC engines added (`ac-samsung-coolix-oem`, `ac-samsung-kelvinator-oem`, `ac-samsung-midea-oem`) | **PASS** | `CoreRemoteExtendedTest` (`23` native AC entries verified) |
| `AcProtocol.resolve(...)` wired across Remote, Dispatcher, AI, Widget | **PASS** | `AcRemoteViewModelTest` (`COOLIX_24BIT`, `KELVINATOR_64`, `MIDEA_48`, `SAMSUNG_AC`) |
| SmartIR AC pairing test never sends `"off"` on Test Power | **PASS** | `PairDeviceViewModelTest.smartIrAcProfileNeverSendsOffForTestPowerAndExposesOffAsSecondary` |
| OpenSpec strict validation | **PASS** | `npx @fission-ai/openspec validate --all --strict` (`13/13 passed`) |
| Full Gradle unit tests, lint, debug, R8 release, androidTest compile, 16 KB `zipalign` | **PASS** | `TOTAL_TESTS=150 FAILURES=0 ERRORS=0`, `BUILD SUCCESSFUL in 7m 23s`, `ZIPALIGN_EXIT=0` |
| POCO X7 Pro `adb install -r -d` (`v0.9.2`, `versionCode = 13`) + connected tests | **PASS** | `:core:database` `10/10`, `:core:iot` `1/1`, `Sprint09SamsungAcHardwareAndroidTest` `2/2`, cold launch `859 ms` |
| Physical rented-room Samsung split AC response (`S09-06`) | **BLOCKED** | User must test all 4 Samsung profiles in front of the AC unit |
