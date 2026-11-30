## ADDED Requirements

### Requirement: IR-PARITY-01 18-Category Offline IR Catalog and Priority Brand Coverage

RemotePlus SHALL provide verified offline IR device coverage across all 18 Mi Remote categories using SHA-256 checked CC0-1.0 Flipper-IRDB profiles and clean-room Rust AC encoders for priority brands without bundled proprietary databases.

#### Scenario: Searching by category and brand locates valid offline profiles
- **GIVEN** the device is completely offline
- **WHEN** the user opens Add Device, chooses an IR category (e.g., `TV` or `AC`) or searches by brand (`LG`, `Xiaomi`, `Samsung`, `Sony`)
- **THEN** RemotePlus displays matching offline profiles and selecting a profile decodes real verified IR signals via Rust JNI

#### Scenario: Unknown or unlisted device falls back honestly to Manual IR Lab
- **GIVEN** a search query matches no bundled profile
- **WHEN** the empty state renders
- **THEN** RemotePlus never fabricates fake profiles and offers `Open Manual IR Lab` for manual calibration or custom remote creation

### Requirement: IR-PARITY-02 Full-State 9-Protocol Rust AC Engine and Capability-Gated AC UI

RemotePlus SHALL encode full-state AC frames with protocol-specific checksums for `LG28`, `Coolix24`, `Gree64`, `Daikin ARC433`, `Panasonic AC`, `Mitsubishi144`, `Sharp AC`, `Samsung AC`, and `TCL 112` at hardware-supported 38 kHz carrier within `< 2,000,000 µs` and `<= 1,024` pulses, persisting desired state across Room v3 -> v4 migration and gating unsupported UI controls per protocol capability.

#### Scenario: Every AC control mutation emits a valid protocol-specific frame and updates desired state
- **GIVEN** a saved AC device (e.g., Daikin, Gree, LG, Coolix, Mitsubishi, Panasonic, Sharp, Samsung, or TCL)
- **WHEN** the user adjusts temperature, mode, fan speed, vertical/horizontal swing, airflow direction, timer, sleep, turbo, eco, quiet, or LED display
- **THEN** Rust `ir-core` produces a checksum-verified frame differing from the previous state, `IrDispatcher` sends it, UI keeps `desired state` distinct from `verified physical state`, and Room v4 persists the state across restarts

#### Scenario: Unsupported protocol capability is disabled informatively
- **GIVEN** an AC protocol whose capability table marks a feature unsupported (e.g., Coolix24 horizontal/vane step or LG28 timer)
- **WHEN** the user views the AC remote or More menu
- **THEN** the unsupported control is disabled with an explanatory protocol capability note instead of silently failing

### Requirement: IR-PARITY-03 Guided Multi-Profile Pairing, Category Remotes, Safety & Reliability

RemotePlus SHALL provide guided multi-profile IR pairing, a 2-column Saved Remotes grid with favorites/rename/duplicate/delete, category-specific remote layouts, safety confirmation on Water Heater power/temperature increase, and rapid-tap debounce plus async inter-frame cooldown.

#### Scenario: Failed power test lets user cycle compatible brand profiles before fallback
- **GIVEN** a brand has multiple compatible profiles (e.g., LG TV Profile 1 vs Profile 2)
- **WHEN** `Test Power` receives `No` response or times out
- **THEN** the pairing wizard lets the user switch to `Next Profile` (`Profile 2 of N`) or jump to Manual IR Lab without forcing a save

#### Scenario: Confirming power prompts additional command verification prior to save
- **GIVEN** the user confirms `Yes` after `Test Power`
- **WHEN** the pairing wizard advances to confirmation
- **THEN** it shows non-power test buttons from the same profile and explicitly states that Power success alone does not guarantee every key matches

#### Scenario: Water Heater high-risk IR controls require explicit confirmation
- **GIVEN** a saved `Water Heater / Heater` remote (manual UI or AI tool call)
- **WHEN** `Power` or `Temp +` is requested
- **THEN** UI presents a native confirmation dialog and AI tool validation enforces `confirm_risk = true` before emitting IR

#### Scenario: Rapid identical taps are debounced without dropping valid queued frames
- **GIVEN** `IrDispatcher` configured with non-zero debounce/cooldown windows
- **WHEN** two identical `signatureKey` requests arrive inside `debounceWindowMs`
- **THEN** the second returns `COOLDOWN_DEBOUNCED` immediately while distinct queued requests wait asynchronously with `minInterFrameCooldownMs`
