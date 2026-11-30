## ADDED Requirements

### Requirement: S03-01 S03-02 S03-03 S03-05 S03-06 S03-11 S03-12 Local IoT Discovery, Tuya LAN, Capability UI & Rooms/Groups
RemotePlus SHALL discover compatible local IoT devices on private LAN segments with bounded timeouts and cancellation, encrypt Tuya `localKey`/credentials in Android Keystore, dispatch typed commands across IR and IoT transports via a shared dispatcher, organize Homes/Rooms/Favorites/Multi-Device Groups, and display capability-based controls without fabricated states or cloud fallbacks.

#### Scenario: User discovers and authenticates Tuya LAN smart plug locally without internet
- **GIVEN** WAN/internet is unreachable while the LAN host (`127.0.0.1` loopback or RFC1918 smart plug) responds to Tuya protocol `v3.3`/`v3.4` with a valid `deviceId` and Keystore-stored `localKey`
- **WHEN** the user initiates LAN pairing or toggles relay ON via `UniversalDeviceDispatcher`
- **THEN** `TuyaLanTransport` connects strictly over private IPv4, completes session/frame authentication, receives matching readback state, and returns `CONFIRMED` without invoking cloud APIs

#### Scenario: Non-private destination IP is rejected by LAN guard
- **GIVEN** an untrusted public IP address such as `8.8.8.8`
- **WHEN** `TuyaLanTransport` or `MqttLocalTransport` validates the endpoint
- **THEN** `LanAddressValidator` rejects the host immediately and records zero outbound network connections

#### Scenario: Room group toggles multiple smart bulbs cleanly
- **GIVEN** a room group `"Living Room Lights"` containing three paired smart bulbs where one bulb is locked or offline
- **WHEN** the user or assistant sends `POWER_ON` to `"Living Room Lights"`
- **THEN** `UniversalDeviceDispatcher` dispatches to all unlocked online bulbs cleanly and reports individual per-device outcomes (`CONFIRMED` / `LOCKED` / `OFFLINE`) without masking failures
