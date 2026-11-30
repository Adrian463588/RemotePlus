# RemotePlus Sprint 03 (Revision 01) — Verification Checklist

Status taxonomy: `PASS`, `FAIL`, `BLOCKED`, `NOT RUN`, `N/A` (with rationale per `AGENTS.md`).

| Check Item | Status | Evidence & Rationale |
|---|---|---|
| OpenSpec Sprint 03 requirements & scenarios reviewed and strictly validated | `PASS` | `openspec/changes/sprint-03-smart-home-iot/*` passed `npx --yes @fission-ai/openspec validate --all --strict` (`4 passed, 0 failed`). |
| Scope respected; zero duplicated specification trees or unrequested modules | `PASS` | Modular Clean MVVM extended with `:core:iot`, `:feature:energy`, `:feature:automation`; OpenSpec remains sole canonical spec tracker. |
| License & notices audited (`GPL-3.0-or-later`) | `PASS` | Preserved `GPL-3.0-or-later` (`LICENSE`); updated `THIRD_PARTY_NOTICES.md` and `ToolsSettingsScreen` notices with `WorkManager` & `Biometric` (`Apache-2.0`). |
| Rust workspace formatting, unit tests & Clippy (`-D warnings`) | `PASS` | Inside `native/`: `cargo fmt --all -- --check` (0), `cargo test --workspace --locked` (`14 + 2 = 16` passed, 0 failed), `cargo clippy --workspace --all-targets --locked -- -D warnings` (0). |
| JVM module unit tests across all 13 Gradle suites | `PASS` | `.\gradlew.bat test testDebugUnitTest` exited `0`; 74 debug JVM tests passed across `core:*`, `feature:*`, and `app` with 0 failures/skips. |
| Android Lint (`:app:lintDebug`, `:app:lintVitalRelease`) | `PASS` | Exited `0` during full verification build (`task-1693`). |
| Room v1 -> v2 -> v3 migration & DAO persistence on device | `PASS` | `:core:database:connectedDebugAndroidTest` on POCO X7 Pro (`2412DPC0AG - 16`): `4/4` passed (`0` failures, `0` skips). |
| Android Keystore AES-256-GCM IoT Vault on device | `PASS` | `:core:iot:connectedDebugAndroidTest` on POCO X7 Pro (`2412DPC0AG - 16`): `1/1` passed (`AndroidKeystoreCredentialStoreAndroidTest`). |
| Built-in Android IR emitter & carrier range verification on physical phone | `PASS` | `:app:connectedDebugAndroidTest` `DeviceStatusAndroidTest.actualIrDeviceShowsPlatformCarrierRanges` **PASSED** on POCO X7 Pro (`30k/33k/36k/38k/40k/56k Hz`). |
| 5-tab Compose UI, zero startup mic permission & IR pairing confirmation guard on device | `PASS` | `:app:connectedDebugAndroidTest` on POCO X7 Pro: `8/9` passed (`1` skipped `actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain` legitimately via `assumeFalse(FEATURE_CONSUMER_IR)`). |
| Non-IR phone branch test (`actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`) | `SKIPPED` (`N/A` on POCO X7 Pro) | POCO X7 Pro possesses built-in `FEATURE_CONSUMER_IR`; verified previously in Sprint 03 baseline on non-IR emulator. |
| AI tool validation, ambiguity, energy, proposals & Child Lock security guards | `PASS` | `RemoteAiAndToolExecutorTest` (`5/5` passed), `EnergyViewModelsTest` (`2/2` passed), `SmartBulbAndGroupViewModelTest` (`1/1` passed), `AutomationViewModelsTest` (`1/1` passed). |
| Physical smart plug / smart bulb live Tuya LAN hardware switching | `BLOCKED` | No physical Tuya Wi-Fi smart plug or smart bulb present in local hardware testbench; cryptographic codecs (`3.1`–`3.5`), DPS scaling, and V3.4 local TCP loopback authentication + relay readback passed (`TuyaPacketAndLoopbackTest`, `4/4`). |
| On-device Gemma 4 E2B IT `.litertlm` live inference benchmark | `BLOCKED` | No external `gemma-4-E2B-it.litertlm` model weights file imported onto test phone; SAF lifecycle, disk check, and engine session contract verified via `RemoteAiAndToolExecutorTest`. |
| Network security, secret scan & R8 Release smoke launch on POCO X7 Pro | `PASS` | `network_security_config.xml` (`cleartextTrafficPermitted="false"`), `ProhibitedArtifactFiles=0`, `HardcodedSecretMatches=0`, R8 release APK (`55,249,696` bytes) signed, `zipalign -c -P 16 4` exit `0`, 16 KB `PT_LOAD` (`16384`), cold launch on POCO X7 Pro `485 ms` with `0` crashes. |
| Live POCO X7 Pro screenshot capture & visual UI verification | `PASS` | Captured and visually inspected all 7 screenshots in `output/sprint-03/revision-01/evidence/*.png`. |
| Uncommitted secrets / build caches / temporary artifacts excluded | `PASS` | `$env:TEMP` test APKs deleted cleanly; zero `.jks`, `.keystore`, `.litertlm`, or plaintext device keys tracked in Git. |
