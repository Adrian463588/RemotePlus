## ADDED Requirements

### Requirement: Samsung AC Extended 21-Byte Power and 14-Byte State Encoding
The native Rust `ir-core` encoder SHALL serve as the single source of truth for Samsung AC infrared encoding, checksums, and microsecond timing sequences at `38,000 Hz`.

#### Scenario: Extended 21-byte Power ON matches IRremoteESP8266 golden vector
- **WHEN** `encode_samsung_ac` is invoked with `trigger = PowerOn`, `power = true`, `mode = Cool`, `temp_c = 24`, `fan = Auto`, `swing_v = false`, `swing_h = false`, and `display_led = true`
- **THEN** the emitted frame SHALL start once with `[690, 17844]`, contain 3 sections prefixed by `[3086, 8864]` separated by `2886 µs`, total exactly `349` positive microsecond pulses under `2,000,000 µs`, and decode to `02 92 0F 00 00 00 F0 | 01 D2 0F 00 00 00 00 | 01 E2 FE 71 80 11 F0` with valid per-section checksums.

#### Scenario: Extended 21-byte Power OFF matches IRremoteESP8266 golden vector
- **WHEN** `encode_samsung_ac` is invoked with `trigger = PowerOff` and `power = false` (Cool `24°C`, Auto, Swing Off, Display On)
- **THEN** the emitted frame SHALL total exactly `349` pulses and decode to `02 B2 0F 00 00 00 C0 | 01 D2 0F 00 00 00 00 | 01 02 FF 71 80 11 C0` with valid per-section checksums.

#### Scenario: 14-byte state frame matches IRremoteESP8266 Heat and Quiet vectors
- **WHEN** `encode_samsung_ac` is invoked with `trigger = FullState` for active state changes (e.g., Heat `17°C` Swing V On, or Cool `16°C` Quiet On)
- **THEN** the emitted frame SHALL total exactly `233` pulses, preserve fixed upper bits in bytes `9`, `10`, `12`, and `13`, and decode byte-for-byte to the matching `IRremoteESP8266` reference state.

#### Scenario: Extended 21-byte frame emitted on Sleep trigger
- **WHEN** `encode_samsung_ac` is invoked with `trigger = Sleep` and `sleep = true`
- **THEN** the emitted frame SHALL contain 3 sections (`349` pulses) with `Sleep5` set in section 0 byte 5 bit 4 and `Sleep12` set in section 1 byte 5 bit 3.

#### Scenario: Out-of-range temperature is rejected
- **WHEN** `encode_samsung_ac` is invoked with `temp_c = 15` or `temp_c = 31`
- **THEN** it SHALL return `Err(ParseError::CommandOutOfRange)` without emitting a malformed pulse train.

### Requirement: Power Trigger Propagation Across Kotlin Dispatch Paths
Kotlin callers dispatching Samsung AC commands SHALL propagate explicit `AcCommandTrigger.POWER_ON` and `AcCommandTrigger.POWER_OFF` transitions so Rust `ir-core` emits 21-byte extended power frames rather than 14-byte state updates.

#### Scenario: Pairing wizard tests Samsung AC with explicit power triggers
- **WHEN** a user pairs `ac-samsung-ar09` via `PairDeviceViewModel`
- **THEN** the Power test signal SHALL be encoded with `AcCommandTrigger.POWER_ON`, the secondary Cool `22°C` signal with `AcCommandTrigger.FULL_STATE`, and Power OFF with `AcCommandTrigger.POWER_OFF`, transmitting exactly once per tap.

#### Scenario: Remote, dispatcher, widget, and bilingual AI propagate POWER_ON and POWER_OFF
- **WHEN** a Samsung AC transitions OFF→ON (via power button, temperature/mode/fan adjustment, widget tap, or `"nyalakan ac samsung"` / `"turn on Samsung AC"`) or ON→OFF (`"matikan ac samsung"`)
- **THEN** the resulting `DesiredAcState.trigger` SHALL be `AcCommandTrigger.POWER_ON` or `AcCommandTrigger.POWER_OFF` respectively, without duplicate transmissions.

### Requirement: Honest Hardware Verification Status
RemotePlus SHALL NOT mark physical Samsung AC response as `PASS` solely from a passing build or an exception-free `ConsumerIrManager.transmit()` call.

#### Scenario: Unavailable physical appliance marks hardware gate BLOCKED
- **WHEN** physical observation of the bedroom Samsung split AC (beep, louver opening, LED panel ON) cannot be completed in the current session
- **THEN** `S09-06` SHALL be recorded as `BLOCKED` with reproducible ADB install/test instructions and nameplate/remote diagnostics.
