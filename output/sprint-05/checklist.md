# Sprint 05 Acceptance & DevSecOps Checklist

| Check Item | Status | Evidence / Rationale |
| :--- | :---: | :--- |
| Requirements & canonical OpenSpec reviewed (`FR-501..FR-513`, `TC-01..TC-23`) | PASS | `npx @fission-ai/openspec validate --all --strict` exited `0` (`9 passed, 0 failed`). |
| No out-of-scope modules, Play Store deploy, or unrequested refactors | PASS | All edits scoped to `app`, `core/*`, `feature/*`, `openspec`, `output/sprint-05`, and docs. |
| Rust fmt, clippy (`-D warnings`), and workspace unit tests | PASS | `18` `ir-core` + `2` `ir-jni` = `20 passed, 0 failed`, `cargo fmt --check` exit `0`, `cargo clippy` exit `0`. |
| JVM unit tests (`:core:model:test testDebugUnitTest`) | PASS | `36` XML suites / `109` tests passed, `0` failed, `0` skipped (`exit 0`). |
| Android Lint (`:app:lintDebug`), Debug & R8 Release APKs | PASS | `:app:lintDebug` exit `0`; `app-debug.apk` (`78,160,449` B) & `app-release-unsigned.apk` (`56,106,248` B) built cleanly. |
| 16 KB ELF page-size alignment (`zipalign -P 16` & `llvm-readobj`) | PASS | `zipalign -c -P 16 4` exit `0`; all 6 `arm64-v8a` `.so` libs have `PT_LOAD Alignment: 16384`. |
| Room `v1..v6` migrations & Keystore AES-256-GCM connected instrumentation | PASS | `:core:database:connectedDebugAndroidTest` (`8/8` passed) & `:core:iot:connectedDebugAndroidTest` (`1/1` passed) on POCO X7 Pro (`QSWSEMRKNFZ9LJRC`). |
| End-to-End Compose instrumentation on POCO X7 Pro (`:app:connectedDebugAndroidTest`) | PASS | `21` passed, `0` failed, `1` expected skip (`actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain` skipped via `assumeFalse` because POCO X7 Pro has hardware IR). |
| Native picker, permission, Camera2 QR & cold persistence live verification | PASS | SAF `OpenDocumentTree` & `OpenDocument`, `NEARBY_WIFI_DEVICES` + BLE scan, `CAMERA` runtime dialog + live QR preview + Back cleanup, LG AC pairing + `am force-stop` persistence verified on POCO X7 Pro with zero `com.remoteplus` Logcat errors. |
| External physical IR target reception & live LAN plug/bulb on subnet | BLOCKED | Hardware `ConsumerIrManager` transmit verified on POCO X7 Pro, but external physical IR receiver target & physical Tuya port-6668 LAN plug/bulb are unavailable on the test desk (covered via Rust encoders + loopback dispatcher). |
| Live on-device Gemma 4 E2B IT token generation (`~2.41 GB` download/import) | BLOCKED | On-device inference engine (`litertlm-android`), HTTP `Range` downloader, and 31-tool JSON pipeline verified in unit tests + UI; external `.litertlm` weights are intentionally not bundled or fetched into git. |
| Clean secrets / weights / keystore audit before commit | PASS | `git status` & `.gitignore` verified: zero `.litertlm`, `.jks`/`.keystore`, `.env`, API keys, or personal Drive screenshots in commit tree. |
| GitHub CI/CD commit, push, PR & merge to `main` (GitHub only) | IN PROGRESS | Ready to commit & push `feat/sprint-05-saf-ai-ir-redesign`, wait for `.github/workflows/ci.yml`, and merge to `main`. |
