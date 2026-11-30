# Sprint 03 Revision 03 — Tuya Smart Life Feature Parity & IoT Regression

**Status:** Verified on JVM, Rust, OpenSpec, Lint/R8, and physical **POCO X7 Pro (`2412DPC0AG`, Android 16, `arm64-v8a`)** (live physical Tuya LAN endpoint actuation remains `BLOCKED` pending local hardware; codecs & loopback dispatcher verified `PASS`).

## 1. Canonical Change Spec
- OpenSpec proposal, design, spec (`TUYA-PARITY-01`..`04`), and tasks: [openspec/changes/sprint-03-tuya-parity/proposal.md](../../../openspec/changes/sprint-03-tuya-parity/proposal.md) | [specs/tuya-iot-parity/spec.md](../../../openspec/changes/sprint-03-tuya-parity/specs/tuya-iot-parity/spec.md).

## 2. Key Architectural & Functional Additions
1. **Domain & Room `v5` Migration (`:core:model`, `:core:database`):**
   - Added `DeviceCategory.SMART_PUMP` (explicit high-risk `POWER_ON` confirmation) and `DeviceCategory.IOT_GATEWAY`.
   - Expanded `DeviceCapability` (`INCHING`, `RANDOM_TIMER`, `ASTRONOMICAL_TIMER`, `FAULT_DIAGNOSTICS`, `ENERGY_CLEAR_HARDWARE`, `CURTAIN_POSITION`, `MULTI_GANG`), `TuyaDpsProfile` (`TUYA_PLUG_METERING_V2`, `TUYA_PUMP_PLUG`, `TUYA_POWER_STRIP`, `TUYA_CURTAIN`, `TUYA_SENSOR_ENV`, `TUYA_SENSOR_BINARY`), `OperationStats`, `SolarEvent`, `ConditionLogic`, and `AutomationCondition`.
   - Upgraded Room to `version = 5` (`MIGRATION_4_5`, [5.json](../../../core/database/schemas/com.remoteplus.core.database.RemotePlusDatabase/5.json)) and `UserPreferences` with dashboard card toggles and offline solar coordinates.
2. **Offline Solar, QR & Automation Engine (`:core:iot`, `:core:ai`):**
   - Added pure offline NOAA `SolarCalculator` (polar-safe `null` return), `QrProvisioningParser` (`remoteplus://pair?...` and JSON, `LanAddressValidator` public-IP block, honest Matter `MT:` disclosure), `EnergyEngine` period offsets (`< Prev / Next >`), `computeOperationStats`, and `clearLocalEnergyAndVerify`.
   - Extended `TuyaDpsMapper` (PF fallback, DP 26 `faultCode`, DP 44 inching, gated DP 25 hardware energy reset), `AutomationEngine` (AND/OR conditions, `DELAY_SECONDS`, `TRIGGER_SCENE` depth `<= 2`, `SEND_LOCAL_NOTIFICATION`, deterministic `RANDOM` timing, `detectRuleConflicts`), `AutomationScheduler` (6-mode alarms + solar coordinates), and `RemoteToolExecutor` (`get_schedules`, `set_relay_status`, `set_light_mode`, confirmed `clear_energy_data`).
3. **Tuya-Parity Compose UI & On-Demand QR (`:core:designsystem`, `:feature:*`, `:app`):**
   - Dashboard (`DevicesHomeScreen`): `Favorites | All | Unassigned` tabs, 5-item `+ Add` dropdown (`Add Device`, `Create Automation`, `Create Tap-to-Run`, `Add Card`, `Scan QR Code`), customizable cards modal, honest `Indoor Environment` empty state, `Ask Local AI` bar, status/fault/child-lock/high-risk indicators, favorite star, and pump confirmation modal.
   - `OfflineQrCameraView`: Camera2 + `com.google.zxing:core:3.5.3` gated behind explicit `Enable Camera Scanner` click (`CAMERA` remains `PERMISSION_DENIED` on cold startup).
   - `SmartPlugDetailScreen`: 4 tabs (`Power`, 6-mode `Timer`, 2-subtab `Electricity` w/ `TelemetryTrendChart`, 5-section `Settings` w/ confirmed `Clear Power Data` + DP 41 firmware reset disclosure).
   - `SmartHubScreen` & `AutomationEditorScreen`: 4 Recommended Local Templates and `1. IF Trigger -> 2. Conditions -> 3. THEN Actions` builder with live conflict warnings.
