## ADDED Requirements

### Requirement: FR03 FR05 Multi-Protocol & Full-State AC Encoding

RemotePlus SHALL encode full-state AC packets with protocol checksums (`LG AC 28-bit` nibble checksum and `Coolix AC 24-bit` complementary byte encoding) and multi-protocol device controls (`NEC`, `NECext`, `Samsung32`, `Sony SIRC`, `RC5`, `RC6`, `JVC`, `Raw`) inside Rust `ir-core`.

#### Scenario: LG AC state computes valid 28-bit nibble sum
- **GIVEN** power ON, Cool mode, 24°C, Fan Medium
- **WHEN** `encode_ac_state` encodes an LG AC frame
- **THEN** the 4-bit checksum equals `(sum of 4 command nibbles) mod 16`, carrier is 38,000 Hz, and total duration is under 2,000,000 µs

#### Scenario: Out-of-range AC temperature is rejected
- **GIVEN** an AC desired temperature below 16°C or above 30°C
- **WHEN** AC encoding validates input
- **THEN** Rust rejects the command cleanly and emits no IR signal

### Requirement: FR04 FR06 FR11 All PRD Categories, Favorites, Rooms & Durable History

RemotePlus SHALL expose all 15 PRD device categories (with curated verified starter profiles where available and clear fallback to Manual IR Lab where catalog coverage is absent), persist favorites, aliases/renames, room groups, desired AC states, and durable `command_receipts` across Room v1 -> v2 migration.

#### Scenario: Room v1 upgrades cleanly to v2 preserving saved TVs
- **GIVEN** an existing Room v1 `paired_devices` row
- **WHEN** the database opens at version 2
- **THEN** `Migration(1, 2)` preserves all existing paired devices and creates columns/tables for favorites, rooms, custom profiles, desired states, command receipts, and model metadata without data loss

#### Scenario: Device command records durable receipt
- **GIVEN** a saved device action or AC state update is dispatched
- **WHEN** `IrDispatcher` completes or fails
- **THEN** Room stores a receipt (`SENT_UNVERIFIED` or `FAILED` with timestamp and command summary) and UI notes that appliance physical state is unverified
