## Why

RemotePlus already provides bounded offline Infrared control (`Sprint 01–03`), Manual IR Lab, AC full-state encoding (`LG AC 28-bit`, `Coolix AC 24-bit`), and local `Gemma 4 E2B IT` + bilingual ID/EN STT. To fulfill `PRD_SPRINT_03.md` (`S03-01`..`S03-14`), RemotePlus needs to unify infrared appliances with offline-first local Smart Home & IoT capabilities:

1. **Universal IoT & Local Discovery**: User-initiated LAN discovery (Tuya UDP `6666/6667`, mDNS/NSD, SSDP) and authenticated Tuya Local LAN (`0x000055AA` v3.1/3.3/3.4 and `0x00006699` v3.5) + Keystore-encrypted credentials, SAF credential import, Smart Plug, Smart Bulb, Smart Switch, and room/group multi-device batching (e.g., grouped Living Room bulbs), plus P1 modular ecosystem adapters (`MQTT`, local `Home Assistant`, `Tapo/Kasa`, `Xiaomi miIO/MIoT`, `SonoffLAN`, `Matter`, `BLE`, external `RF`).
2. **Energy Monitoring**: Measured `W`, `V`, `mA`, cumulative `kWh` deltas (handling resets/gaps without fake zeros), trapezoidal estimation when cumulative counters are absent, Day/Week/Month/Year charts, editable IDR tariff, and SAF CSV export.
3. **Automation, Scenes & 3-Layer Child Lock**: Schedules (Once/Repeat M–S), Countdown, Auto-Off, Circulate, Overcharge/Power thresholds, Tap-to-Run & Multi-Device Scenes, separate **Physical Child Lock**, **App Child Lock (Biometric/PIN)**, and **Anti Rapid-Tap** cooldown enforced across manual UI, scenes, schedules, and AI.
4. **Expanded Agentic AI (`Gemma 4 E2B IT`) & Physical POCO X7 Pro ADB Verification**: Expanded allowlisted `OpenApiTool`s for IoT status/control/energy/rooms/scenes/proposals without bypassing child lock, plus end-to-end verification on physical POCO X7 Pro (`2412DPC0AG`, `consumerir` present).

Note on license reconciliation: Repository retains `GPL-3.0-or-later` (`LICENSE` & `THIRD_PARTY_NOTICES.md`) per explicit user directive overriding the PolyForm template line in `PRD_SPRINT_03.md`.
Hardware/provisioning caveats: Initial Tuya local keys require authorized external provisioning; physical IoT plug/bulb end-to-end verification remains blocked without real local IoT target hardware, while transport codecs, loopback LAN server integration, Room migrations, Keystore, and POCO X7 Pro physical IR & UI flows are verified directly.

## What Changes

- Add pure-Rust Tuya `0x000055AA` frame & IEEE CRC-32 validation + trapezoidal energy check (`native/ir-core/src/iot_codec.rs`) exported via `native/ir-jni` and `NativeBridge`.
- Extend `:core:model` and upgrade `:core:database` to Room v3 (`MIGRATION_2_3`, schema `3.json`) with `homes`, `home_rooms`, `device_groups`, `iot_devices`, `iot_device_states`, `energy_samples`, `energy_aggregates`, `automation_rules`, `scenes`, `execution_logs`.
- Add `:core:iot` with Keystore AES-GCM credential storage, SAF credential import, LAN discovery, Tuya LAN (`3.1`–`3.5`) transport + verified DPS profiles, RFC1918 local network guard, `MQTT`/`Home Assistant`/P1 ecosystem adapters, `UniversalDeviceDispatcher` (3-layer Child Lock + anti rapid-tap + per-device bounded queue + room-group batch dispatch), `EnergyEngine`, and `AutomationEngine`/`WorkManager`/`AlarmManager` scheduler.
- Expand `:core:ai` (`RemoteToolExecutor` with 11 allowlisted tools, AI lock guard & approval-gated schedule/automation proposals) and `:feature:assistant`.
- Build `:feature:energy` (Home Energy Dashboard + Smart Plug telemetry/protection UI) and `:feature:automation` (Smart Scenes & Automation Builder), and upgrade `:feature:devices`, `:feature:remote`, `:feature:settings`, and `:app` (`FragmentActivity` + 5-tab `NavigationBar`).

## Capabilities

### New Capabilities
- `iot-discovery-tuya`
- `energy-monitoring`
- `automation-scenes-childlock`
- `agentic-ai-smarthome`

## Impact

Implements `S03-01`..`S03-14` (`PRD_SPRINT_03.md`) while preserving all Sprint 01–03 IR, Manual IR Lab, AC full-state, Local AI, Bilingual STT, contextual permission, and R8 release functionality. Output deliverables stored in `output/sprint-03/revision-01/`.
