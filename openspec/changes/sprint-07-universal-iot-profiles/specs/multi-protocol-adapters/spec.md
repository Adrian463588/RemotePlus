## ADDED Requirements

### Requirement: FR-705 Schema-Driven Tuya LAN Protocol (`3.1..3.5`)
`TuyaLanTransport` and `TuyaDynamicDpsCodec` SHALL encode and decode arbitrary DP maps driven by the device schema JSON (`bool`, `int` w/ scale/step, `enum`, `string`, `raw`/`hsv`), restricting connections to validated RFC1918/loopback targets via `LanAddressValidator` and reading `localKey` exclusively from `CredentialStore`.

#### Scenario: TC-705 Tuya DP payload scales integer telemetry and validates enum bounds
- **WHEN** decoding raw Tuya `cur_power` (`dp 19`, scale `10`) or commanding `mode` enum via schema-driven codec
- **THEN** telemetry renders scaled units (`42.8 W`) and out-of-range or unsupported DP writes return explicit validation failures

### Requirement: FR-706 Multi-Vendor Local LAN Transports
RemotePlus SHALL provide non-mocked local LAN transports for Shelly Gen1/Gen2/3 HTTP+RPC, Tasmota & OpenBeken HTTP `/cm`, ESPHome Web REST/SSE, TP-Link Kasa TCP 9999 XOR (plus explicit KLAP/Tapo boundary reporting), Sonoff DIY HTTP 8081, Xiaomi MiIO local token-verified UDP 54321, MQTT publish+subscribe & Zigbee2MQTT bridge topics, and Home Assistant REST+WebSocket entity sync.

#### Scenario: TC-706 Missing credentials or unverified LAN endpoints return honest BLOCKED/UNREACHABLE state
- **WHEN** dispatching to a Xiaomi MiIO, Tuya LAN, or Tapo device without required local token/key or offline LAN IP
- **THEN** the transport returns explicit `MissingCredentials`, `UnsupportedProtocol`, or `Unreachable` error reasons without fabricating online telemetry

### Requirement: FR-707 LAN Discovery Engine (mDNS / NSD, UDP Broadcast, SSDP, BLE/QR)
`LanDiscoveryManager` SHALL scan real local announcements across mDNS/NSD (`_esphomelib._tcp.`, `_shelly._tcp.`, `_hap._tcp.`, `_matter._tcp.`, `_home-assistant._tcp.`, `_http._tcp.`), Tuya UDP `6666/6667`, Kasa UDP `9999`, Yeelight SSDP `1982`, and QR commissioning payloads (`MT:` Matter, Tuya Wi-Fi QR) without mocking discovered nodes.

#### Scenario: TC-707 Discovery tags protocol support and gateway dependencies accurately
- **WHEN** `LanDiscoveryManager` parses a Matter `MT:` QR payload or discovers a Zigbee sub-device via Zigbee2MQTT bridge
- **THEN** results expose vendor/category hints and flag Zigbee/Thread/hub requirements accurately

### Requirement: FR-708 Matter, Google Home & Tuya Cloud Honest Ecosystem Bridges
`MatterCommissioningBridge`, `GoogleHomeEcosystemBridge`, and `TuyaCloudAccountBridge` SHALL validate Android runtime prerequisites (Matter commissioning intent/GPS Module availability, Google Home API enrollment, or user-supplied Keystore-backed Tuya OpenAPI credentials; zero embedded client secrets in APK) and report `BLOCKED` or `UNSUPPORTED` with clear remediation whenever absent.

#### Scenario: TC-708 APK contains zero vendor client secrets and never simulates Matter/Cloud control
- **WHEN** no Google Play Home SDK / Matter module or user API credential is configured
- **THEN** ecosystem bridge status displays `BLOCKED` with exact setup requirements and performs zero simulated device actuation
