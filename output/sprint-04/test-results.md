# RemotePlus Sprint 04 — Automated & Physical Device Test Results

**Device Under Test:** POCO X7 Pro (`QSWSEMRKNFZ9LJRC`, model `2412DPC0AG`, Android `16`, `arm64-v8a`, `ConsumerIrManager` `30–56 kHz` ready)

---

## 1. Command Execution Log (Post-Final-Edit)

| Command | Exit Code | Result Summary |
| :--- | :---: | :--- |
| `Push-Location native; cargo fmt --all -- --check; cargo test --workspace --locked; cargo clippy --workspace --all-targets --locked -- -D warnings; Pop-Location` | `0` | `18` `ir-core` + `2` `ir-jni` = `20` tests passed, `0` warnings, `fmt` clean |
| `.\gradlew.bat test testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --console=plain` | `0` | `1216 actionable tasks`; Unit XMLs: `58` files, `182` tests (`91` debug + `91` release), `0` failed, `0` skipped; `lintDebug` & `lintVitalRelease` clean |
| `zipalign -c -P 16 4 app\build\outputs\apk\release\app-release-unsigned.apk` | `0` | `app-debug.apk`: `77,325,970` B; `app-release-unsigned.apk`: `55,659,700` B; `ZIPALIGN_EXIT=0` |
| `llvm-readobj --program-headers` on `lib\arm64-v8a\*.so` (inside `app-release-unsigned.apk`) | `0` | Verified all `6` `.so` libs (`libandroidx.graphics.path.so`, `libdatastore_shared_counter.so`, `libLiteRt.so`, `libLiteRtClGlAccelerator.so`, `liblitertlm_jni.so`, `libremoteplus_ir.so`) include `PT_LOAD` `Alignment: 16384` |
| `$env:ANDROID_SERIAL="QSWSEMRKNFZ9LJRC"; .\gradlew.bat :core:database:connectedDebugAndroidTest :core:iot:connectedDebugAndroidTest :app:connectedDebugAndroidTest --console=plain` | `0` | `:core:database` `7/7` passed (`migrate1To5`, `migrate4To5`, DAO); `:core:iot` `1/1` passed (Keystore AES-GCM); `:app` `17` executed (`16` passed, `1` expected skip on IR phone, `0` failed) |
| `npx --yes @fission-ai/openspec validate --all --strict` | `0` | `7 passed, 0 failed` |

---

## 2. Connected Instrumentation Breakdown (`:app:connectedDebugAndroidTest`)

- `DeviceStatusAndroidTest`: `4` passed (`actualIrDeviceShowsPlatformCarrierRanges`, `timeoutRemainsVisibleWhileRetryWaitsForThePreviousCheck`, `statusScreenShowsCheckingPositiveRangesAndErrorWithRecovery`, `packagedRustLibraryProvidesExpectedAbi`), `1` expected skip on physical IR hardware (`actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`).
- `MiRemoteParityAndroidTest`: `4/4` passed (`packagedRustJniEncodesAll9AcProtocolsAndDecodesAll48UniversalIrProfiles`, `addDeviceScreenRendersAll18IrCategories`, `acRemoteScreenDisplaysMiRemoteControlsAndOpensMoreSheet`, `waterHeaterRemoteDisplaysSafetyDialogOnPendingConfirmSignal`).
- `TvPairingAndRemoteAndroidTest`: `3/3` passed (`addAndPairFlowSearchesOfflineAndBlocksSavingWithoutIrConfirmation`, `savedRemoteShowsOnlyProfileSupportedKeysAndSentUnverifiedReceipt`, `packagedRustJniDecodesBothBundledTvProfilesAndRejectsMalformedBytes`).
- `Sprint03EndToEndAndroidTest`: `1/1` passed (`noStartupMicrophonePermissionAndFiveTabSmartHomeNavigationEndToEnd`).
- `TuyaParityAndroidTest`: `1/1` passed (`tuyaDashboardMenuQrProvisioningFourTabPlugAndAutomationTemplatesEndToEnd`).
- `Sprint04UiRedesignAndroidTest`: `3/3` passed:
  - `homeEliminatesDoubleInsetVoidAndUsesAddDeviceCta`
  - `acRemotePrimaryControlsFitWithinPortraitViewportWithoutScrolling`
  - `smartPlugTabsFitWidthAndAssistantComposerStaysPinnedUnclipped`

*(Total `:app` XML count: `17` cases executed -> `16` passed, `1` skipped, `0` failed.)*

---

## 3. Physical Hardware Cold-Launch Measurements (`am start -W -n com.remoteplus/.MainActivity`, Debug APK)

| Phase | Run 1 | Run 2 | Run 3 | Median |
| :--- | :---: | :---: | :---: | :---: |
| Before Sprint 04 | `1216 ms` | `1101 ms` | `1054 ms` | `1101 ms` |
| After Final Edit | `1167 ms` | `1116 ms` | `1112 ms` | `1116 ms` |

---

## 4. Environment & Unverified Hardware Boundaries

- **External Physical IR Receivers:** Not attached in automated CI (`SENT_UNVERIFIED` confirmed by `ConsumerIrManager` transmission call without fabricated confirmation).
- **Physical Tuya LAN Devices (`6668` / `6699`) & `.litertlm` Model Bundle:** Absent from local test subnet/device storage; protocol codecs, loopback dispatchers, Room persistence, and SAF disclosure verified instead.
