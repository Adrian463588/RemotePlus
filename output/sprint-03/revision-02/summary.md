# RemotePlus Sprint 03 (Revision 02) — Mi Remote Feature Parity & Infrared Regression

> **Parent baseline:** [Sprint 03 Revision 01 Summary](../revision-01/summary.md)
> **Canonical OpenSpec Change:** [Proposal](../../../openspec/changes/sprint-03-mi-remote-parity/proposal.md) | [Design](../../../openspec/changes/sprint-03-mi-remote-parity/design.md) | [Spec](../../../openspec/changes/sprint-03-mi-remote-parity/specs/mi-remote-ir-parity/spec.md) | [Tasks](../../../openspec/changes/sprint-03-mi-remote-parity/tasks.md)

## 1. Executive Summary

Revision 02 brings RemotePlus infrared control to functional parity with Xiaomi Mi Remote across **18 IR device categories**, **48 SHA-256 verified `CC0-1.0` Flipper-IRDB profiles**, and **9 clean-room Rust stateful AC encoders**, while preserving all Sprint 03 Smart Home IoT, Energy Monitoring, Automation, Gemma 4 E2B IT local AI, bilingual STT, and `GPL-3.0-or-later` offline security boundaries.

## 2. Requirements Coverage (`IR-PARITY-01` .. `IR-PARITY-03`)

| Requirement ID | Scope | Status | Primary Modules / Artifacts |
|---|---|---|---|
| **IR-PARITY-01** | 18-category offline IR catalog, brand filtering & Manual IR Lab fallback | `PASS` | `DeviceCategory` (`TvModels.kt`), `UniversalDeviceCatalog` (48 `.ir` + 14 AC entries), `CategorySketch` (`RemoteSketch.kt`), `AddDeviceScreen`/`ViewModel` |
| **IR-PARITY-02** | 9 clean-room Rust AC encoders, `Kaseikyo` + `SIRC`/`JVC` repeats, Room `v4`, capability-gated AC UI | `PASS` | `native/ir-core/src/{ac_protocols.rs,lib.rs}`, `native/ir-jni/src/lib.rs`, `NativeBridge.nativeEncodeAcStateV2`, `RemotePlusDatabase` v4 (`MIGRATION_3_4`, `4.json`), `AcRemoteScreen`/`ViewModel` |
| **IR-PARITY-03** | Multi-profile guided pairing wizard, additional command verification, 2-column Saved Remotes grid, category layouts, Water Heater safety confirmation, `IrDispatcher` debounce/cooldown & AI parity | `PASS` | `PairDeviceScreen`/`ViewModel`, `DevicesHomeScreen` (`duplicateDevice`), `TvRemoteScreen`/`ViewModel`, `IrDispatcher`, `UniversalDeviceDispatcher`, `RemoteToolExecutor` |

## 3. Architecture & Key Engineering Decisions

1. **Pure Safe Rust AC Engine (`# ![forbid(unsafe_code)]`):** `native/ir-core/src/ac_protocols.rs` implements `LG_28BIT`, `COOLIX_24BIT`, `GREE_64BIT`, `DAIKIN_ARC`, `PANASONIC_AC`, `MITSUBISHI_144`, `SHARP_AC`, `SAMSUNG_AC`, and `TCL_112` via a single `nativeEncodeAcStateV2` JNI ABI (`38,000 Hz`, strictly bounded `<= 1,024` pulses and `< 2,000,000 µs`).
2. **Protocol Capability Gating (`AcProtocolCapabilities`):** Controls not supported by a protocol (e.g., LG 28-bit Timer/Eco/Quiet, Coolix Airflow Direction, Sharp Fan mode) render disabled with `(N/A)` and explicit explanatory text in the `More AC Controls` bottom sheet instead of firing silent dead packets.
3. **Room Migration `v3 -> v4`:** Added `horizontal_swing`, `airflow_direction`, `timer_minutes`, `sleep_mode`, `turbo_mode`, `eco_mode`, `quiet_mode`, `display_led_on`, and `last_commanded_summary` columns to `desired_states` via `MIGRATION_3_4` plus `duplicateDevice` in `DeviceRepository`.
4. **Water Heater Safety Gate:** Both UI (`TvRemoteScreen`) and AI (`RemoteToolExecutor`) require explicit user confirmation before transmitting Water Heater `POWER` or `TEMP_UP` frames.
5. **Async Worker Cooldown & Edge-to-Edge Modal Sheets:** `IrDispatcher` applies production `debounceWindowMs` and async inter-frame `delay`, while `AcRemoteScreen` / `TvRemoteScreen` bottom sheets expand cleanly with `navigationBarsPadding()` before `verticalScroll(...)`.

## 4. Modified & Created Files Summary

- **Rust Native:** `native/ir-core/src/{ac_protocols.rs,lib.rs}`, `native/ir-jni/src/lib.rs`, `core/nativebridge/src/main/kotlin/.../NativeBridge.kt`
- **Model & Database:** `core/model/.../{TvModels.kt,AcAndManualModels.kt,RemoteTimeouts.kt}`, `core/database/.../{RemotePlusDatabase.kt,DeviceRepository.kt,Sprint03DatabaseEntitiesAndDaos.kt}`, `core/database/schemas/.../4.json`, `core/database/src/androidTest/.../DatabaseMigrationTest.kt`
- **IR Catalog & Dispatch:** `core/remote/src/main/assets/ir/**` (46 added + updated `.ir` assets), `core/remote/.../{UniversalDeviceCatalog.kt,IrDispatcher.kt,IrSendReceiptUi.kt}`, `core/iot/.../UniversalDeviceDispatcher.kt`, `core/ai/.../RemoteToolExecutor.kt`
- **Design System & Feature UI:** `core/designsystem/.../RemoteSketch.kt`, `feature/devices/...`, `feature/remote/...`, `app/.../{MainActivity.kt,RemotePlusContainer.kt,MiRemoteParityAndroidTest.kt}`
- **Specs, Docs & Legal:** `openspec/changes/sprint-03-mi-remote-parity/*`, `THIRD_PARTY_NOTICES.md`, `README.md`, `output/sprint-03/revision-02/*`
