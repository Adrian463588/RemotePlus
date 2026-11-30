## Why

User requirements, real device testing on **POCO X7 Pro (`2412DPC0AG`, Android 16)**, and Tuya Smart Life / Google Home / Home Assistant / Mi Remote parity analysis show that RemotePlus needs a schema-driven **Universal Smart Home IoT Engine** (`Sprint 07`) alongside Sprint 06's Unified IR Engine:

1. **Hardcoded 10-Profile Tuya Enum Limit (`P0`):** `TuyaDpsProfile` (`core/model/SmartHomeModels.kt`) is currently a static 10-value enum (`SWITCH_1`, `LIGHT_RGB`, etc.), preventing RemotePlus from ingesting thousands of community Tuya DP schemas (`tuya-local`, `localtuya`, `tinytuya`), arbitrary DP IDs/scales/enums/ranges, or multi-gang/curtain/thermostat/vacuum/sensor variants without recompiling the app.
2. **Incomplete Multi-Vendor LAN & Bridge Protocol Coverage (`P0`):** Real local ecosystems (Shelly Gen1/Gen2/3 HTTP+RPC, Tasmota & OpenBeken HTTP, ESPHome HTTP REST/SSE, TP-Link Kasa TCP 9999 XOR / Tapo protocol boundary, Sonoff DIY HTTP 8081, Xiaomi MiIO UDP token-based local control, MQTT publish+subscribe & Zigbee2MQTT bridge, Home Assistant REST+WebSocket entity sync) and standards bridges (Matter commissioning, Google Home SDK, Tuya OpenAPI/Cloud) require real adapters and explicit, honest hardware/credential boundaries (`BLOCKED`/`UNSUPPORTED` when tokens, SDKs, or Thread border routers are unavailable — zero simulated success).
3. **Unsafe & Non-Dynamic IoT Control Surfaces (`P0`):** Saved IoT devices need capability-driven Clean Crayon controllers matching device telemetry & controls (Smart Plug power/voltage/current/kWh chart, Smart Bulb color wheel + brightness + Kelvin slider, Smart AC, Smart Curtain slider + Open/Stop/Close, Sensor gauges, Robot Vacuum controls, generic DP renderer) and explicit confirmation interlocks before actuating high-risk appliances (locks, garage doors, heaters, breakers, gas valves, EV chargers).

## What Changes

- **Sprint 07 (`sprint-07-universal-iot-profiles`)** implements:
  - **`unified-iot-database` (`FR-701..FR-704`):** Reproducible build pipeline (`tools/build_unified_iot_db.py`) recursively harvesting and license-gating eligible Smart Home repositories (`make-all/tuya-local`, `jasonacox/tinytuya`, `rospogrigio/localtuya`, `xZetsubou/hass-localtuya`, `gtbuchanan/tuya-local-devices`, `AlexxIT/SonoffLAN`, `al-one/hass-xiaomi-miot`, `home-assistant-libs/aioshelly`, `esphome/devices`, `blakadder/templates`, `Koenkk/zigbee-herdsman-converters`, `python-kasa/python-kasa`, `tuya/tuya-home-assistant`, `project-chip/connectedhomeip` Matter XML, `home-assistant/core`), generating indexed prebuilt SQLite `core/iot/src/main/assets/unified_iot_catalog.db.gz`, strict isolation from Room `v7` user devices & AndroidKeyStore secrets, and multi-format YAML/JSON/ZIP/SAF custom IoT template import/export.
  - **`multi-protocol-adapters` (`FR-705..FR-708`):** Schema-driven `TuyaDynamicDpsCodec` + Tuya LAN `3.1-3.5`, Shelly HTTP/RPC, Tasmota/OpenBeken HTTP, ESPHome REST/SSE, Kasa TCP 9999 / Tapo honest boundary, Sonoff DIY HTTP, Xiaomi MiIO local token-verified UDP 54321, MQTT publish+subscribe & Zigbee2MQTT bridge, Home Assistant REST+WS sync, and honest Matter/GoogleHome/TuyaCloud ecosystem bridges with zero embedded vendor secrets.
  - **`iot-control-safety` (`FR-709..FR-712`):** Room non-destructive `MIGRATION_6_7` for schema metadata + SAF non-secret persistence, capability-driven Clean Crayon IoT UI controllers (including wireframe-aligned Smart Plug/Bulb/AC/Curtain cards + Sensor/Vacuum/Generic), high-risk category confirmation interlocks (`SMART_DOOR_LOCK`, `SMART_GARAGE_DOOR`, `SMART_OVEN`, `WATER_HEATER`, `SMART_CIRCUIT_BREAKER`, `SMART_GAS_VALVE`, `EV_CHARGER`), real Energy + Automation execution with local notifications (`POST_NOTIFICATIONS`), and `output/sprint-07/` verification/compliance artifacts.

## Capabilities

### New Capabilities
- `unified-iot-database`: License-audited prebuilt indexed SQLite IoT catalog (`unified_iot_catalog.db.gz`) with DP/entity/Matter/Zigbee schemas and custom template import/export (`FR-701..FR-704`).
- `multi-protocol-adapters`: Schema-driven Tuya LAN + Shelly + Tasmota + ESPHome + Kasa + Sonoff DIY + Xiaomi MiIO + MQTT/Z2M + Home Assistant adapters and Matter/GoogleHome/Cloud boundaries (`FR-705..FR-708`).
- `iot-control-safety`: Dynamic capability-driven IoT UI cards, high-risk actuation confirmation interlocks, Room `v6 -> v7` migration + Keystore-only secret isolation, and energy/automation reliability (`FR-709..FR-712`).

## Impact

- Prebuilt gzipped SQLite asset `core/iot/src/main/assets/unified_iot_catalog.db.gz` unpacked atomically into `noBackupFilesDir/catalog/`, completely separate from Room `remoteplus.db` and `iot_vault`.
- Room database upgraded safely from `version = 6` to `version = 7` via `MIGRATION_6_7` without `fallbackToDestructiveMigration()`.
- All high-risk device commands enforce explicit user confirmation unless disabled cleanly in settings with audit warning, and AI tool calls route through the same confirmation guard.
