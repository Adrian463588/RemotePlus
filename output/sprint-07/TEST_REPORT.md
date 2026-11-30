# Sprint 07 Comprehensive Test Report

## 1. Catalog Ingestion & Validation Tests
- **Pipeline output (`tools/build_unified_iot_db.py`):** `9,097` accepted profiles, `38,454` entity/DP definitions across `1,840` manufacturers (`dedup_skipped: 14`).
- **`UnifiedIotCatalogAndImporterTest` (`:core:iot`):**
  - Verifies YAML (`tuya-local`) entity parsing including indented `- scale:` multipliers, JSON / ZIP template parsing, ZIP-bomb byte limits & `..` path traversal rejection, and schema export roundtrips.

## 2. Multi-Protocol LAN, Security & Dispatcher Tests
- **`MultiVendorLanAndSafetyTest` (`:core:iot`):**
  - Verifies local HTTP socket framing (`%20` URL query encoding for Tasmota `Backlog`/`Power`), loopback Shelly Gen1/Gen2 RPC, ESPHome REST, Kasa TCP XOR, Sonoff DIY HTTP, Xiaomi MiIO token gating, MQTT/Z2M publish formatting, and Home Assistant REST entity parsing.
  - Verifies `LanAddressValidator` rejection of non-RFC1918 public IPs and honest `UNSUPPORTED` / `BLOCKED` return states for unauthenticated Tapo KLAP, uncommissioned Matter fabrics, and cloud bridges.
  - Verifies high-risk actuation confirmation interlocks across `SMART_DOOR_LOCK`, `SMART_GARAGE_DOOR`, `SMART_OVEN`, `WATER_HEATER`, `SMART_CIRCUIT_BREAKER`, `SMART_GAS_VALVE`, `EV_CHARGER`, and `SMART_PUMP`.

## 3. Room v7 Migration, Keystore & Compose UI Tests (`QSWSEMRKNFZ9LJRC`)
- **`DatabaseMigrationTest` (`:core:database` — `10/10` passed):** Tests `migrate1To7` and `migrate6To7` verifying non-destructive preservation of `smart_devices` / `iot_device_states` rows and new `NOT NULL` schema/risk columns.
- **`AndroidKeystoreCredentialStoreAndroidTest` (`:core:iot` — `1/1` passed):** Verifies hardware Keystore AES-256-GCM encryption/decryption roundtrip on Android 16.
- **`Sprint06And07EndToEndAndroidTest` & `TuyaParityAndroidTest` (`:app` — `24` passed, `1` expected non-IR skip, `0` failed):** Verifies `>= 9,000` SQLite profiles loaded on-device, dynamic `CurtainPreviewSketch` (`60% Open`, `Open`, `Stop`, `Close`), `SmartDoorLock` safety confirmation UI, `CrayonColorWheelPicker` (`#FFFFFF`, `Temperature`, `Warm Amber`), 4-tab `SmartPlugDetailScreen`, and Energy/Automation workflows.
