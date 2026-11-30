# RemotePlus Device Compatibility & Adapter Matrix (Sprint 03 Revision 01)

## 1. Infrared Coverage (All 15 PRD Categories Preserved)

RemotePlus preserves all 15 offline infrared device categories in `DeviceCategory` (`supportsIrCatalog = true`):
- **AC / Air Conditioner** (clean-room Rust stateful encoders: `LG AC 28-bit` nibble checksum + `Coolix AC 24-bit` complementary bytes)
- **Television / Smart TV**, **Electric Fan**, **Set-top Box / Satellite Receiver**, **Projector**, **DVD / Blu-ray Player**, **AV Receiver**, **Soundbar / Home Theater**, **HDMI Switch**, **Camera**, **Smart Box**, **Lighting**, **Air Purifier**, **Heater / Water Heater**, **Custom IR Remote**
- Bundled offline `.ir` catalog: `16` SHA-256 verified profiles sourced from `Lucaslhm/Flipper-IRDB` (`CC0-1.0`).
- **Physical Consumer IR Status on POCO X7 Pro (`2412DPC0AG`, Android 16):** Detected built-in IR blaster with discrete platform carrier frequencies `30000`, `33000`, `36000`, `38000`, `40000`, and `56000` Hz.

## 2. Smart Home IoT Categories & Local Protocol Support

| Transport / Ecosystem | Local Implementation | Capabilities | Honest Boundary / Verification Status |
|---|---|---|---|
| **Tuya Local LAN (`3.1`, `3.3`, `3.4`, `3.5`)** | `TuyaPacketCodec`, `TuyaLanTransport`, `TuyaDpsProfiles` | Power ON/OFF, Watts/Voltage/mA/cumulative kWh (`TUYA_PLUG_METERING_V1`), RGBCW Brightness/Kelvin/RGB (`TUYA_BULB_RGBCW`), Physical Lock (DP 41), Relay Restore, LED Mode | **Verified via unit codecs + V3.4 local TCP loopback socket + Keystore AES-GCM.** Requires authorized `deviceId` + `localKey` (user manual entry or SAF JSON import); public cloud API login is intentionally absent. Physical plug hardware switching `BLOCKED`. |
| **Local MQTT Broker (`MQTT 3.1.1`)** | `MqttLocalTransport` | Power ON/OFF (`cmnd/<id>/POWER` for ESPHome / Tasmota / OpenMQTTGateway) | **Private RFC1918/loopback hosts only** via `LanAddressValidator`. Live telemetry readback returns honest `UnsupportedOperationException` without retained subscription daemon. |
| **Home Assistant Local LAN HTTP** | `HomeAssistantLocalTransport` | REST `/api/states/<entity>` & `/api/services/...` with Keystore bearer token | Restricted strictly to private LAN IPs (`LanAddressValidator`). Requires active Home Assistant LAN instance and user-created long-lived access token. |
| **Matter Local / BLE Mesh / RF Bridge / Cloud-Only Vendor SDKs** | `HonestUnsupportedAdapterTransport` + NSD discovery (`_matter._tcp`, `_esphomelib._tcp`) | NSD discovery probe + honest UI disclosure | **Explicitly reported as `UNSUPPORTED` locally without dedicated Matter CHIP SDK / vendor bridge or native BLE pairing.** No fake success or cloud proxy fallback. |

## 3. Energy Metering Honesty Rules

1. **Metering Smart Plug (`TUYA_PLUG_METERING_V1`):** Reads live DP `19` (0.1W -> W), DP `20` (0.1V -> V), DP `18` (mA), DP `17` (cumulative kWh when reported).
2. **Non-Metering Smart Plug (`TUYA_PLUG_BASIC`):** Leaves Watt/Volt/mA/kWh fields `null` (rendered as `—` in UI); never fabricates zeros or fake power readings.
3. **Whole-Home Aggregation (`EnergyEngine`):** Sums measured cumulative deltas first, falls back to gap-aware trapezoidal Watt integration when cumulative registers are absent, and skips `isSubmeter = true` entries whenever at least one primary meter is present to avoid double-counting.
