# Sprint 09 Summary — Samsung AC IR Recovery (`v0.9.1`)

## Scope & Root Cause

Sprint 09 (`sprint-09-samsung-ac-ir-recovery`) resolved the `P0` defect preventing RemotePlus's native Samsung AC profile (`ac-samsung-ar09`) from transmitting valid Samsung split AC Power ON/OFF infrared frames.

Auditing `native/ir-core/src/ac_protocols.rs`, bundled CC0 Flipper captures (`samsung-ac-ar12k.ir`, `samsung-wind-free.ir`), and upstream `IRremoteESP8266` (`src/ir_Samsung.h`, `src/ir_Samsung.cpp`, `test/ir_Samsung_test.cpp`) proved six defects:

1. **Missing `3,086 / 8,864 µs` section headers & repeated preamble:** `encode_samsung_ac` emitted `690 / 17,844 µs` before every section (`231` pulses instead of `233` or `349`).
2. **Missing 21-byte (3-section, `349`-pulse) extended Power ON/OFF/Sleep frame:** `encode_samsung_ac` ignored `AcTrigger::PowerOn`, `PowerOff`, and `Sleep`, always sending 14 bytes without the mandatory `01 D2 0F 00 00 00 00` middle section.
3. **Corrupted state-section fixed bits:** Bytes `9` (`0x80`), `10` (`0x61`), `12` (`0x01`), and `13` (`0xC0`) lost mandatory fixed bits; `Auto2 (6)` and `Turbo (7)` fan rules were omitted.
4. **Missing `POWER_ON` / `POWER_OFF` trigger propagation in Kotlin:** `PairDeviceViewModel`, `AcRemoteViewModel`, `UniversalDeviceDispatcher`, `RemoteToolExecutor`, and `WidgetActionExecutor` defaulted OFF→ON or power actions to `FULL_STATE`.
5. **Stale trigger leak caught by TDD:** `UniversalDeviceDispatcher` initially read `requestedAc.trigger` from saved `prevAc`, causing a `POWER_OFF` command after `POWER_ON` to retain `POWER_ON`. Fixed so explicit `POWER_OFF` always wins and `prevAc.trigger` is never leaked.
6. **Manual IR Lab Easy AC discovery & stale metadata:** Updated `SAMSUNG_AC` / `ac-samsung-ar09` labels to `21B Extended Power / 14B State` and surfaced the native Samsung 21-byte extended Power ON candidate first in **Manual IR Lab → Easy → AC**.

## Architectural Changes

- **Single Source of Truth (`native/ir-core/src/ac_protocols.rs`):** Refactored `encode_samsung_ac` using `build_samsung_section0`, `build_samsung_extended_middle`, `build_samsung_state_section`, and `encode_samsung_sections` reusing `update_samsung_checksum` and `push_lsb_bytes`. Preserves JNI `ABI v1` (`abiVersion = 1`) and zero protocol duplication in Kotlin.
- **Kotlin Dispatchers & UI:** Minimal surgical edits in `PairDeviceViewModel.kt`, `AcRemoteViewModel.kt`, `UniversalDeviceDispatcher.kt`, `RemoteToolExecutor.kt`, `WidgetActionExecutor.kt`, `ManualIrLabViewModel.kt`, `AcAndManualModels.kt`, and `UniversalDeviceCatalog.kt`.
- **Canonical Spec & Evidence:** Added `openspec/changes/sprint-09-samsung-ac-ir-recovery/` and `output/sprint-09/` (waveform dump, golden-vector diff, device compatibility matrix, checklist, test results).
- **Release Metadata:** Bumped `app/build.gradle.kts` to `versionCode = 12`, `versionName = "0.9.1"`, updated `CHANGELOG.md` and `README.md` (preserving the 8-section structure).

## Verification Status

- **Automated Gates (OpenSpec, Rust, Gradle, R8, 16 KB `zipalign`):** **PASS**
- **POCO X7 Pro On-Device Verification (`2412DPC0AG`, Android 16, `arm64-v8a`):** **PASS** (`adb install -r -d` `v0.9.1`, `:core:database` `10/10`, `:core:iot` `1/1`, `Sprint09SamsungAcHardwareAndroidTest` `2/2`, ARM64 JNI `word=0x92FE8011`, `38,000 Hz / 349 pulses / 277.43 ms` transmitted cleanly; see `output/sprint-09/evidence/adb-device-verification.log`)
- **Physical Bedroom Samsung Split AC Response (`S09-06`):** **BLOCKED** (awaiting human confirmation of AC beep, louver opening, and LED panel response)
