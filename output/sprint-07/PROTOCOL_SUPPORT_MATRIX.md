# Sprint 07 Smart Home Protocol Support Matrix

| Protocol Family | Port | Auth Requirement | Local Support Mode | Catalog Profiles |
|---|---:|---|---|---:|
| `TUYA_LAN` | 6668 | localKey (16B secret in Keystore) | `LOCAL_DIRECT` | 1,809 |
| `SHELLY_LOCAL` | 80 | Optional HTTP digest / RPC password | `LOCAL_DIRECT` | 157 |
| `TASMOTA_OPENBEKEN_HTTP` | 80 | Optional WebAdmin password | `LOCAL_DIRECT` | 928 |
| `ESPHOME_LOCAL` | 80 | Optional Noise PSK / Web auth | `LOCAL_DIRECT` | 2 |
| `KASA_LOCAL_XOR` | 9999 | None (legacy unencrypted local) | `LOCAL_DIRECT` | 51 |
| `TAPO_KLAP_BOUNDARY` | 80 | TP-Link KLAP auth (boundary) | `HONEST_BOUNDARY` | 94 |
| `SONOFF_LAN_DIY` | 8081 | DIY Mode / eWeLink devicekey | `LOCAL_DIRECT` | 122 |
| `XIAOMI_MIIO_LOCAL` | 54321 | 32-hex MiIO device token in Keystore | `LOCAL_DIRECT` | 1,137 |
| `MQTT_LOCAL` | 1883 | Broker username/password in Keystore | `LOCAL_DIRECT` | 1 |
| `ZIGBEE2MQTT_BRIDGE` | 1883 | Requires Zigbee coordinator + Z2M | `GATEWAY_OR_BRIDGE` | 4,777 |
| `HOME_ASSISTANT_LOCAL` | 8123 | HA Long-Lived Access Token in Keystore | `LOCAL_DIRECT` | 1 |
| `MATTER_COMMISSIONING` | 5540 | Android Matter / GPS / Thread BR | `HYBRID_BOUNDARY` | 18 |
| `GOOGLE_HOME_ECOSYSTEM` | 443 | Authorized Google Play Home SDK | `HONEST_BOUNDARY` | 0 |
| `TUYA_CLOUD_API` | 443 | No embedded client secret in APK | `HONEST_BOUNDARY` | 0 |
