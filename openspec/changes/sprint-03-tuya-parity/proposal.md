## Why

RemotePlus Sprint 03 Revision 01 established offline local Tuya LAN (`3.1`–`3.5`), MQTT, and Home Assistant LAN adapters, energy aggregation, Keystore AES-GCM credentials, Child Lock, Room Groups, Automation Rules, Tap-to-Run Scenes, and local Gemma 4 AI tools. To achieve realistic offline functional parity with **Tuya Smart Life** (while keeping zero cloud telemetry, zero ads, zero Plus tiers, zero AI Notes, and honest boundaries for Matter/non-LAN hardware), RemotePlus needs:

1. **P0 — Smart Home Dashboard Parity & Customizable Cards (`TUYA-PARITY-01`):**
   - Tuya-style `+` menu (`Add Device`, `Create Automation`, `Create Tap-to-Run`, `Add Card`, `Scan QR Code`).
   - Top segmentation (`Favorites` | `All` | `Unassigned` + Room filter), customizable dashboard cards (`Energy Summary`, `Indoor Environment` driven strictly by local sensors with honest empty state, `Quick Scenes`), clear `Online` / `Offline` / `Connecting` / `Unavailable` status badges, and persistent bottom `Ask Local AI` bar.
2. **P1 — Offline QR Provisioning & Extended IoT Categories (`TUYA-PARITY-02`):**
   - `SMART_PUMP` (high-risk load requiring confirmation) and `IOT_GATEWAY`, plus expanded DPS profiles (`TUYA_PLUG_METERING_V2`, `TUYA_POWER_STRIP`, `TUYA_PUMP_PLUG`, `TUYA_CURTAIN`, `TUYA_SENSOR_ENV`, `TUYA_SENSOR_BINARY`).
   - On-demand offline QR scanner (`CAMERA` permission requested ONLY when user taps Scan, paired with ZXing `com.google.zxing:core:3.5.3` `Apache-2.0` + inline manual QR payload fallback), LAN validation (`LanAddressValidator` blocking public IPs), and honest Matter (`MT:`) disclosure.
3. **P2 — Smart Plug 4-Tab Detail, All 6 Timers & Electricity Operation Monitoring (`TUYA-PARITY-03`):**
   - Smart Plug 4-tab layout (`Power`, `Timer`, `Electricity`, `Settings`).
   - All 6 timers: `Schedule`, `Countdown`, `Circulate`, `Random`, `Inching` (`AUTO_OFF`), and `Astronomical` (pure offline NOAA `SolarCalculator` without network/GPS).
   - Two-subtab `Electricity` view: `Electricity Statistics` (`Day | Week | Month | Year`, `< Prev / Next >` navigation, interactive bar selection, SAF CSV) and `Operation Monitoring` (live W/A/V/kWh/PF, min/max/avg W, active duration, DP 26 fault indicator, canvas trend line).
   - 5-section `Settings`: `Relay Status`, `Light Mode`, configurable `Overcharge Protection` + separate `Overload Protection`, `Child Lock` (Physical DP 41 + App lock + firmware reset note), and verified `Clear Power Data` dialog (distinguishing local Room deletion verification from gated hardware counter reset).
4. **P3 — Smart Automation Builder Parity & Extended AI Controls (`TUYA-PARITY-04`):**
   - Recommended Templates (`Living Room 18:00–06:00`, `Pump Auto-Off`, `Overcharge Cutoff`, `Astronomical Sunset`), structured `IF Trigger -> Conditions (ALL AND / ANY OR) -> THEN Actions` (Device/Group, Delay, Trigger Scene with loop guard, Local Notification), conflict detection, and matching AI tools (`get_schedules`, `set_relay_status`, `set_light_mode`, confirmed `clear_energy_data`, `SMART_PUMP` confirmation).

## What Changes

- Expand `:core:model` (`DeviceCategory`, `DeviceCapability`, `TuyaDpsProfile`, `AutomationRuleType`, `UniversalActionType`, `AutomationCondition`, `SolarEvent`, `ConditionLogic`, `OperationStats`, `AutomationRule`, `SmartDeviceState`).
- Upgrade `:core:database` to Room v5 (`MIGRATION_4_5`, `5.json`, `fault_code`, `AutomationRuleEntity` timer/condition columns, `EnergySampleDao.countForDevice`) + `AppPreferencesRepository` (dashboard card flags + offline lat/lon).
- Add `SolarCalculator`, `QrProvisioningParser`, `OperationStats` + period offset navigation + `detectRuleConflicts`, extended `TuyaDpsMapper` & `RemoteToolExecutor`.
- Upgrade `:core:designsystem`, `:feature:devices` (on-demand QR + dashboard parity), `:feature:energy` (4-tab Smart Plug + Operation Monitoring + period `< Prev / Next >`), `:feature:automation` (Recommended Templates + `IF/Conditions/THEN` builder), `:app` routes, tests, and documentation.

## Capabilities

### New Capabilities
- `tuya-iot-parity`

## Impact

Completes Sprint 03 Revision 03 offline Tuya Smart Life parity cleanly on top of Revision 01/02 without cloud dependencies or regression to existing IR/AI/Security workflows.
