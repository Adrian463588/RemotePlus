# Sprint 07 Security & Privacy Audit

## 1. Credential Vault Isolation (`AndroidKeystoreCredentialStore`)
- Tuya `localKey` secrets, Xiaomi 32-char tokens, MQTT broker passwords, and Home Assistant Long-Lived Access Tokens are stored strictly inside Android Keystore AES-256-GCM (`noBackupFilesDir/iot_vault`).
- Room `v7` (`smart_devices`) persists only opaque `credential_ref` aliases (`iot_<uuid>`), and `SafWorkspaceCodec` excludes secret material from JSON workspace sync/exports (`android:allowBackup="false"` in `AndroidManifest.xml`).

## 2. LAN Boundary Enforcement (`LanAddressValidator` & `LanSocketHttpClient`)
- Every smart home socket connection enforces RFC1918 (`10/8`, `172.16/12`, `192.168/16`), link-local (`169.254/16`), or loopback (`127.0.0.1`) IP allowlisting before TCP/UDP socket binding.
- `network_security_config.xml` locks global `<base-config cleartextTrafficPermitted="false" />`, while custom LAN HTTP calls (`Shelly`, `Tasmota`, `ESPHome`, `Sonoff`, `HA`) run cleanly over allowlisted local LAN sockets after IP validation.

## 3. High-Risk Physical Actuation Safety Interlocks
- High-risk categories (`SMART_DOOR_LOCK`, `SMART_GARAGE_DOOR`, `SMART_OVEN`, `WATER_HEATER`, `SMART_CIRCUIT_BREAKER`, `SMART_GAS_VALVE`, `EV_CHARGER`, `SMART_PUMP`) set `requiresHighRiskConfirm = true` (`DeviceCategory.isHighRisk`).
- Both UI actions (`UniversalIotControlScreen` confirmation modal + Child Lock PIN/Biometric gating) and AI tool invocations (`RemoteToolExecutor`) enforce explicit user confirmation before actuating sensitive relays, locks, valves, or heaters.

## 4. License & Dataset Purity
- Excluded all restrictive or incompatible smart home schemas (`XiaoMi/ha_xiaomi_home` HA-only restriction, `blakadder/templates` EPL-2.0, `project-chip/connectedhomeip` CSA XML header, unlicensed repos) before building `unified_iot_catalog.db.gz`.
- Custom YAML/JSON/ZIP template imports validate archive size caps and reject `..` path traversal segments.
