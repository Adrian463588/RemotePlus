# Sprint 07 IoT Dataset License Compliance Report

RemotePlus distributes under `GPL-3.0-or-later`. Strict pre-build license gating excluded proprietary, non-commercial, unlicensed, EPL-2.0, and CSA-restricted repositories.

## Eligible & Ingested Sources

| Source | SPDX | Compliance Status |
|---|---|---|
| `make-all/tuya-local` | `MIT` | PASS (`GPL-3.0-or-later` compatible) |
| `gtbuchanan/tuya-local-devices` | `MIT` | PASS (`GPL-3.0-or-later` compatible) |
| `jasonacox/tinytuya` | `MIT` | PASS (`GPL-3.0-or-later` compatible) |
| `home-assistant/core` | `Apache-2.0` | PASS (`GPL-3.0-or-later` compatible) |
| `al-one/hass-xiaomi-miot` | `Apache-2.0` | PASS (`GPL-3.0-or-later` compatible) |
| `AlexxIT/SonoffLAN` | `MIT` | PASS (`GPL-3.0-or-later` compatible) |
| `home-assistant-libs/aioshelly` | `Apache-2.0` | PASS (`GPL-3.0-or-later` compatible) |
| `python-kasa/python-kasa` | `GPL-3.0-or-later` | PASS (`GPL-3.0-or-later` compatible) |
| `Koenkk/zigbee-herdsman-converters` | `MIT` | PASS (`GPL-3.0-or-later` compatible) |
| `OpenBekenIOT/webapp` | `CC-BY-4.0` | PASS (`GPL-3.0-or-later` compatible) |
| `RemotePlus Clean-Room Standard Registry` | `GPL-3.0-or-later` | PASS (`GPL-3.0-or-later` compatible) |

## Strictly Excluded Repositories & Files

| Source | Issue | Rationale |
|---|---|---|
| `XiaoMi/ha_xiaomi_home` | `Xiaomi Home License (HA-only / Non-Commercial)` | License explicitly forbids using Licensed Work to build separate mobile/web APPs. |
| `blakadder/templates` | `EPL-2.0 (No Exhibit A GPL Secondary License)` | EPL-2.0 without filled Secondary Licenses clause is incompatible with GPL-3.0-or-later distribution. |
| `dulfer/localtuya-device-datapoints` | `NO_LICENSE_FILE` | No open-source license file present in repository. |
| `prolife86/LocalTuya-Templates` | `NO_LICENSE_FILE` | No open-source license file present in repository. |
| `project-chip/connectedhomeip (data_model/*.xml)` | `CSA Restrictive XML Notice` | Connectivity Standards Alliance XML header restricts redistribution/publication and derivative creation outside member use. |
| `rospogrigio/localtuya` | `GPL-3.0 (Ambiguous GPLv3-only vs or-later)` | Skipped in favor of MIT-licensed make-all/tuya-local which supersedes all templates cleanly. |
| `xZetsubou/hass-localtuya` | `GPL-3.0 (Ambiguous GPLv3-only vs or-later)` | Skipped in favor of MIT-licensed make-all/tuya-local + Apache-2.0 home-assistant/core. |
| `esphome/devices.esphome.io` | `GPL-3.0 (Ambiguous GPLv3-only package.json)` | Skipped static templates; ESPHome live NSD/REST/SSE entity discovery runs dynamically without static dataset cloning. |
