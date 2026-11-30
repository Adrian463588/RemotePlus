# RemotePlus Sprint 03 (Revision 01) — Verification & Test Results

## 1. Physical Test Device Telemetry (ADB)

| Property | Observed Value |
|---|---|
| ADB Serial | `QSWSEMRKNFZ9LJRC` |
| Model / Market Name | `2412DPC0AG` (`POCO X7 Pro`, `rodin_global`) |
| Android Version / SDK | Android `16` (API `36`) |
| Primary ABI | `arm64-v8a` |
| Consumer IR Hardware | Present (`android.hardware.consumerir`: `30000`, `33000`, `36000`, `38000`, `40000`, `56000` Hz discrete intervals) |
| Biometric Hardware | Present (`biometrics.face`, `fingerprint`) |

---

## 2. Rust Native Workspace Verification (`native/`)

Command executed inside `native/`:

```powershell
cargo fmt --all -- --check
cargo test --workspace --locked
cargo clippy --workspace --all-targets --locked -- -D warnings
```

| Check | Exit Code | Result |
|---|---|---|
| `cargo fmt --all -- --check` | `0` | Clean formatting across `ir-core` and `ir-jni` |
| `cargo test --workspace --locked` | `0` | `14` passed in `ir-core` (including `iot_codec`: CRC-32 IEEE vector, Tuya `0x55AA` frame bounds & fuzz, trapezoidal energy integration) + `2` passed in `ir-jni`, `0` failed |
| `cargo clippy --workspace --all-targets --locked -- -D warnings` | `0` | Zero warnings |

---

## 3. Gradle Unit Tests, Lint & Build Matrix

Command executed (`task-1693`):

```powershell
$env:ANDROID_SERIAL="QSWSEMRKNFZ9LJRC"; .\gradlew.bat test testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --console=plain
```

- **Exit Code:** `0` (`BUILD SUCCESSFUL in 8m 48s`)

### Verified Debug JVM Test Suites (`74` Tests, `0` Failed, `0` Skipped)

| Module | Test Suite | Tests | Failed | Errors | Skipped |
|---|---|---:|---:|---:|---:|
| `:core:ai` | `RemoteAiAndToolExecutorTest` | 5 | 0 | 0 | 0 |
| `:core:database` | `RoomDeviceRepositoryTest` | 3 | 0 | 0 | 0 |
| `:core:iot` | `EnergyEngineTest` | 3 | 0 | 0 | 0 |
| `:core:iot` | `TuyaPacketAndLoopbackTest` | 4 | 0 | 0 | 0 |
| `:core:iot` | `UniversalDispatcherAutomationLockTest` | 3 | 0 | 0 | 0 |
| `:core:nativebridge` | `IrProfileDecodeTest` | 3 | 0 | 0 | 0 |
| `:core:nativebridge` | `ManualAndAcBridgeTest` | 3 | 0 | 0 | 0 |
| `:core:nativebridge` | `NativeBridgeTest` | 6 | 0 | 0 | 0 |
| `:core:remote` | `BundledTvCatalogTest` | 4 | 0 | 0 | 0 |
| `:core:remote` | `CoreRemoteExtendedTest` | 3 | 0 | 0 | 0 |
| `:core:remote` | `IrCapabilityProbeTest` | 7 | 0 | 0 | 0 |
| `:core:remote` | `IrDispatcherTest` | 4 | 0 | 0 | 0 |
| `:core:speech` | `SpeechRecognizerAdapterTest` | 2 | 0 | 0 | 0 |
| `:feature:assistant` | `AssistantViewModelContractTest` | 1 | 0 | 0 | 0 |
| `:feature:automation` | `AutomationViewModelsTest` | 1 | 0 | 0 | 0 |
| `:feature:devices` | `AddDeviceViewModelTest` | 3 | 0 | 0 | 0 |
| `:feature:devices` | `DevicesHomeViewModelTest` | 1 | 0 | 0 | 0 |
| `:feature:devices` | `ManualIrLabViewModelTest` | 2 | 0 | 0 | 0 |
| `:feature:devices` | `PairDeviceViewModelTest` | 4 | 0 | 0 | 0 |
| `:feature:energy` | `EnergyViewModelsTest` | 2 | 0 | 0 | 0 |
| `:feature:remote` | `AcRemoteViewModelTest` | 1 | 0 | 0 | 0 |
| `:feature:remote` | `SmartBulbAndGroupViewModelTest` | 1 | 0 | 0 | 0 |
| `:feature:remote` | `TvRemoteViewModelTest` | 2 | 0 | 0 | 0 |
| `:feature:settings` | `ToolsSettingsContractTest` | 1 | 0 | 0 | 0 |
| `:app` | `DeviceStatusViewModelTest` | 5 | 0 | 0 | 0 |

---

## 4. Physical POCO X7 Pro Connected Instrumentation Tests (`QSWSEMRKNFZ9LJRC`)

Command executed (`task-1724`):

```powershell
$env:ANDROID_SERIAL="QSWSEMRKNFZ9LJRC"; .\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest :app:connectedDebugAndroidTest --console=plain
```

- **Exit Code:** `0` (`BUILD SUCCESSFUL in 2m 33s`)

| Module | Suite | Passed | Failed | Skipped | Notes |
|---|---|---:|---:|---:|---|
| `:core:database` | `DatabaseMigrationTest` / `PairedDeviceDaoAndroidTest` | 4 | 0 | 0 | `v1->v2`, `v2->v3`, `v1->v3` migrations + DAO CRUD on Android 16 |
| `:core:iot` | `AndroidKeystoreCredentialStoreAndroidTest` | 1 | 0 | 0 | Real Android Keystore AES-256-GCM encrypt/decrypt + path-traversal rejection |
| `:app` | `DeviceStatusAndroidTest`, `TvPairingAndRemoteAndroidTest`, `Sprint03EndToEndAndroidTest` | 8 | 0 | 1 | `actualIrDeviceShowsPlatformCarrierRanges` **PASSED** on real IR blaster; `actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain` skipped via `assumeFalse(FEATURE_CONSUMER_IR)`; zero startup `RECORD_AUDIO`; 5-tab E2E nav + Manual IR Lab + Automation editor passed |

---

## 5. R8 Release Build, 16 KB ELF Page Alignment & Smoke Launch

- **R8 Mapping:** `app/build/outputs/mapping/release/mapping.txt` = `62,692,146` bytes
- **Unsigned R8 APK:** `app/build/outputs/apk/release/app-release-unsigned.apk` = `55,249,696` bytes (`app-debug.apk` = `75,613,765` bytes)
- **Alignment & Signing (`Build-Tools 36.0.0`, temporary `%TEMP%` copy):**
  - `zipalign -p -f 4` -> Exit `0`
  - `zipalign -c -P 16 4` -> Exit `0` (16 KB ZIP alignment verified)
  - `apksigner sign` / `apksigner verify` (debug test keystore on temp APK only) -> Exit `0`
  - `llvm-readobj --program-headers libremoteplus_ir.so` (`arm64-v8a`) -> All 4 `PT_LOAD` segments aligned at `16384` (`0x4000`)
- **Physical Device Launch Verification (`task-1742`):**
  - Installed R8 signed temp APK on `QSWSEMRKNFZ9LJRC`: `install_r8_exit=0`
  - Cold start `com.remoteplus/.MainActivity`: `Status: ok`, `LaunchState: COLD`, `TotalTime: 485 ms`
  - 5-second `logcat` fatal/link/reflection scan: `R8_CRASH_MATCHES=0`
  - Restored Debug APK (`reinstall_debug_exit=0`) and deleted temp R8 APK files.

---

## 6. Secret Scan & Dependency Audit

- **Secret & Prohibited Binary Scan:** `ProhibitedArtifactFiles=0`, `HardcodedSecretMatches=0` across working tree (zero `.litertlm`, `.jks`, `.keystore`, or `keystore.properties` present).
- **OSV Scanner / Cargo Audit:** `osv-scanner` and `cargo-audit` binaries were not installed in local shell environment (`NOT RUN` locally; dependency versions inspected via `:app:dependencies --configuration releaseRuntimeClasspath` and pinned `native/Cargo.lock`).

## 7. Explicit Hardware / External Blockers (`BLOCKED`)

1. **Physical Tuya Smart Plug & Smart Bulb Hardware:** Real-world Tuya UDP `6666/6667` beacon capture and over-the-air physical plug/bulb switching on LAN hardware are `BLOCKED` due to absence of physical Tuya Wi-Fi endpoints in the local testbench. Protocol encryption (`3.1`–`3.5`), DPS scaling, Keystore encryption, and local TCP loopback V3.4 session authentication passed.
2. **Physical `.litertlm` Model Inference:** On-device `Gemma 4 E2B IT` token generation throughput/latency on POCO X7 Pro is `BLOCKED` until a `.litertlm` weight file is manually imported via SAF by the user.
