# RemotePlus Sprint 03 (Revision 02) — Verification & Test Results

## 1. Physical Test Device (ADB)

| Property | Observed Value |
|---|---|
| ADB Serial | `QSWSEMRKNFZ9LJRC` |
| Model / Market Name | `2412DPC0AG` (`POCO X7 Pro`, `rodin_global`) |
| Android Version / ABI | Android `16` (API `36`) / `arm64-v8a` |
| Consumer IR Blaster | Present (`30000`, `33000`, `36000`, `38000`, `40000`, `56000` Hz discrete intervals) |

---

## 2. Rust & OpenSpec Verification

```powershell
Push-Location native
cargo fmt --all -- --check
cargo test --workspace --locked
cargo clippy --workspace --all-targets --locked -- -D warnings
Pop-Location
npx --yes @fission-ai/openspec validate --all --strict
```

- **Exit Codes:** `fmt=0`, `test=0`, `clippy=0`, `openspec=0`
- **Rust Tests:** `18` passed in `ir-core` (including `ac_protocols::tests::*` for all 9 AC encoders, `Kaseikyo`, `SIRC`, `JVC`, and `parses_all_sprint03_multi_category_flipper_ir_assets` over all 48 `.ir` files) + `2` passed in `ir-jni` = `20` passed, `0` failed.
- **OpenSpec Strict Validation:** `5 passed, 0 failed`.

---

## 3. Gradle JVM Unit Tests, Lint & Builds

Command executed after final Revision 02 UI edits (`AcRemoteScreen.kt`, `TvRemoteScreen.kt`, pairing copy):

```powershell
.\gradlew.bat test testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --console=plain
```

- **Exit Code:** `0` (`BUILD SUCCESSFUL in 4m 1s`, `1216 actionable tasks: 77 executed, 1139 up-to-date`)
- **JVM Tests Total:** `82` debug unit tests + `82` release unit tests = `164` passed, `0` failed, `0` skipped:
  - `:app`: `DeviceStatusViewModelTest` (`5`)
  - `:core:ai`: `RemoteAiAndToolExecutorTest` (`6`)
  - `:core:database`: `RoomDeviceRepositoryTest` (`3`)
  - `:core:iot`: `EnergyEngineTest` (`3`), `TuyaPacketAndLoopbackTest` (`4`), `UniversalDispatcherAutomationLockTest` (`4`)
  - `:core:nativebridge`: `IrProfileDecodeTest` (`3`), `ManualAndAcBridgeTest` (`3`), `NativeBridgeTest` (`6`)
  - `:core:remote`: `BundledTvCatalogTest` (`4`), `CoreRemoteExtendedTest` (`3`), `IrCapabilityProbeTest` (`7`), `IrDispatcherTest` (`5`)
  - `:core:speech`: `SpeechRecognizerAdapterTest` (`2`)
  - `:feature:assistant`: `AssistantViewModelContractTest` (`1`)
  - `:feature:automation`: `AutomationViewModelsTest` (`1`)
  - `:feature:devices`: `AddDeviceViewModelTest` (`4`), `DevicesHomeViewModelTest` (`2`), `ManualIrLabViewModelTest` (`2`), `PairDeviceViewModelTest` (`5`)
  - `:feature:energy`: `EnergyViewModelsTest` (`2`)
  - `:feature:remote`: `AcRemoteViewModelTest` (`2`), `SmartBulbAndGroupViewModelTest` (`1`), `TvRemoteViewModelTest` (`3`)
  - `:feature:settings`: `ToolsSettingsContractTest` (`1`)

---

## 4. Connected Instrumentation Tests on POCO X7 Pro (`QSWSEMRKNFZ9LJRC`)

```powershell
$env:ANDROID_SERIAL="QSWSEMRKNFZ9LJRC"
.\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest :app:connectedDebugAndroidTest --console=plain
```

- **Exit Code:** `0` (`BUILD SUCCESSFUL in 1m 39s`)
- **`:core:database:connectedDebugAndroidTest`:** `5/5` passed (`DatabaseMigrationTest` including `v1->v4` & `v3->v4` + `PairedDeviceDaoAndroidTest`)
- **`:core:iot:connectedDebugAndroidTest`:** `1/1` passed (`AndroidKeystoreCredentialStoreAndroidTest`)
- **`:app:connectedDebugAndroidTest`:** `13` passed, `0` failed, `1` skipped (`DeviceStatusAndroidTest.actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain` legitimately skipped via `assumeFalse(FEATURE_CONSUMER_IR)` on IR-equipped POCO X7 Pro; `MiRemoteParityAndroidTest` & `Sprint03EndToEndAndroidTest` & `TvPairingAndRemoteAndroidTest` all passed).

---

## 5. R8 Release Build, 16 KB ELF Page Alignment & Smoke Launch

- `app/build/outputs/apk/release/app-release-unsigned.apk`: `55,462,036` bytes (`app-debug.apk`: `76,530,970` bytes; `mapping.txt`: `66,298,539` bytes)
- `zipalign -c -P 16 4 app-release-unsigned.apk` -> exit `0`
- `llvm-readobj --program-headers libremoteplus_ir.so` (`arm64-v8a`) -> all 4 `PT_LOAD` segments `Alignment: 16384`
- Temporary debug-signed copy verified with `apksigner verify` (`v2 = true`, `v3 = true`), installed onto `QSWSEMRKNFZ9LJRC`, cold launched `com.remoteplus/.MainActivity`: `Status: ok`, `LaunchState: COLD`, `TotalTime: 889`, `WaitTime: 897`, `R8_FATAL_COUNT=0`. Debug APK restored and temporary APKs deleted afterward.
