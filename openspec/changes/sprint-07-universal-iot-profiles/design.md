# Sprint 07 Technical Design (`sprint-07-universal-iot-profiles`)

## 1. Architecture & Isolation Principles
- **Separation of Catalog, User State & Secrets:**
  - Read-only IoT model/DP/Matter/Zigbee schemas ship in `core/iot/src/main/assets/unified_iot_catalog.db.gz`, unpacked atomically by SHA-256 to `noBackupFilesDir/catalog/unified_iot_catalog.db`.
  - User paired Smart Home devices, dynamic schema JSON overrides, rooms, homes, energy logs, and automations live in Room (`remoteplus.db` `v7`) and SAF `RemotePlus/` (excluding secrets).
  - Sensitive credentials (`localKey`, MiIO `token`, MQTT `password`, HA `longLivedToken`, optional user OAuth/Tuya tokens) NEVER touch SQLite/SAF/logs; stored solely via `AndroidKeystoreCredentialStore` in `noBackupFilesDir/iot_vault`.
- **License Gate (`GPL-3.0-or-later`):** Only MIT, Apache-2.0, BSD, CC0, ISC, EPL, and GPL-3.0-compatible datasets enter `unified_iot_catalog.db.gz`. Repositories without license files (`dulfer/localtuya-device-datapoints`, `prolife86/LocalTuya-Templates`) or proprietary/cloud-restricted schemas (`XiaoMi/ha_xiaomi_home` proprietary license clause if non-GPL3-compatible) are audited strictly and logged in `output/sprint-07/LICENSE_REPORT.md` and `EXCLUDED_PROFILES.csv`.

## 2. Schema-Driven Unified IoT SQLite Layout (`unified_iot_catalog.db`)
- `sources(id INTEGER PRIMARY KEY, repo_key, repo_name, repo_url, commit_sha, license_spdx, attribution_note)`
- `categories(category_key TEXT PRIMARY KEY, label_en, label_id, sort_order INTEGER, profile_count INTEGER)`
- `manufacturers(id INTEGER PRIMARY KEY, canonical_name, norm_name, aliases_text)`
- `iot_profiles(id INTEGER PRIMARY KEY, profile_key TEXT UNIQUE, category_key, manufacturer_id, manufacturer_name, model_name, search_text, protocol_family, local_control_support, gateway_required, capability_flags INTEGER, dp_count INTEGER, requires_high_risk_confirm INTEGER, schema_json TEXT, source_id, source_path, license_spdx, fingerprint)`
- `iot_entities(profile_id, seq_index, entity_key, entity_type, dp_id, data_type, access_mode, scale_factor, min_value, max_value, step_value, unit, enum_values_json, mapping_json)`
- `protocol_endpoints(protocol_family TEXT PRIMARY KEY, default_port, discovery_method, auth_requirement, transport_support)`

## 3. Room `v6 -> v7` Migration (`MIGRATION_6_7`)
- Adds non-null default columns to `smart_devices`: `catalog_profile_key TEXT NOT NULL DEFAULT ''`, `schema_json TEXT NOT NULL DEFAULT ''`, `protocol_family TEXT NOT NULL DEFAULT 'LOCAL_LAN'`, `gateway_required INTEGER NOT NULL DEFAULT 0`, `requires_high_risk_confirm INTEGER NOT NULL DEFAULT 0`, `last_telemetry_json TEXT NOT NULL DEFAULT ''`.

## 4. Clean Crayon Capability-Driven Control UI & Safety Interlocks
- Every saved `SmartDevice` inspects `schemaJson` + `capabilities` + `energySample`:
  - `SMART_PLUG`: Circular power toggle button + 4-tile telemetry (`Power W`, `Voltage V`, `Current mA`, `Energy today kWh`) + Canvas green trend sparkline + Schedule/Timer sheet.
  - `SMART_BULB`: Interactive Canvas/Compose HSV Color Wheel with warm center disc + Brightness `%` slider + Temperature Kelvin (`2700K..6500K`) gradient slider + Scenes link.
  - `AIR_CONDITIONER`: Hero temperature display (`- [thermometer] +`) + operating mode / fan tiles + Timer/Swing/Sleep strip (real local telemetry if IoT; honest unverified receipt if IR).
  - `CURTAIN`: Crayon dual-drape preview reflecting `position%` + `Open / Stop / Close` buttons + `0..100%` position slider.
  - High-risk categories (`SMART_DOOR_LOCK`, `SMART_GARAGE_DOOR`, `SMART_OVEN`, `WATER_HEATER`, `SMART_CIRCUIT_BREAKER`, `SMART_GAS_VALVE`, `EV_CHARGER`) require explicit biometric/PIN or 2-step confirmation dialog before dispatch (from both UI and AI tool calls).
