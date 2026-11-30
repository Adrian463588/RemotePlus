## ADDED Requirements

### Requirement: FR-401 Structured Agentic AI Tool Expansion
`RemoteToolExecutor` SHALL expose `find_device`, `get_device_state`, `set_device_power`, `set_ac_temperature`, `set_ac_mode`, `set_ac_fan_speed`, `set_ac_swing`, `send_ir_command`, `search_ir_profiles`, `set_smart_off`, and `start_pairing` delegating to existing shared controllers with range and capability validation.

#### Scenario: Expanded structured AC and IoT tool calls validate ranges cleanly
- **GIVEN** a saved LG AC (`16..30°C`) and a saved Smart Plug with metering (`Pompa Air`)
- **WHEN** `set_ac_temperature` is invoked with `24`, and then invoked with `10`
- **THEN** `24°C` encodes the AC state and returns `DISPATCHED` with `receiptStatus = "SENT_UNVERIFIED"` and `statePill = "24°C"`, while `10°C` is rejected with `INVALID_PARAMETERS`

### Requirement: FR-402 AI Duplicate-Execution Guard and Ambiguity Disambiguation
`RemoteToolExecutor` SHALL suppress identical mutating tool calls repeated within `1500 ms` with `DUPLICATE_SUPPRESSED`, and populate `disambiguationOptions` when multiple saved devices match a request.

#### Scenario: Rapid duplicate dispatch is suppressed and ambiguous targets return selectable options
- **GIVEN** two saved smart plugs (`Pompa Air` in Garage and `Pompa Taman` in Garden)
- **WHEN** `set_device_power` runs twice identically within `1500 ms` on `"Pompa Air"`, and once on ambiguous `"Pompa"`
- **THEN** the immediate repeat returns `DUPLICATE_SUPPRESSED` without re-transmitting, and `"Pompa"` returns `CLARIFICATION_REQUIRED` with `disambiguationOptions`

### Requirement: FR-403 Verified Action Feedback Cards and Dynamic Device Suggestions
`AssistantScreen` SHALL render Crayon Action Feedback Cards displaying honest hardware state without raw JSON, clickable disambiguation and navigation actions, and quick suggestions built from saved Room devices.

#### Scenario: Verified feedback renders human state and navigation action without raw JSON
- **WHEN** `search_ir_profiles` or `set_device_power` completes in `AssistantScreen`
- **THEN** the UI shows the device name, honest status (`State confirmed` vs `Sent (unverified)`), a concise status pill, and a button to open `IR Lab` or `Add Device` when returned

### Requirement: FR-404 Assistant Session Clear and Generation Cancellation
`AssistantViewModel` SHALL allow cancelling active LLM generation and clearing chat messages and pending proposals cleanly without modifying persisted Room devices, scenes, or automations.

#### Scenario: Clear session resets chat while preserving devices
- **WHEN** the user taps Clear session in `AssistantScreen`
- **THEN** chat messages and active generation jobs are cleared while saved IR devices, IoT devices, and automations remain persisted in Room

### Requirement: FR-405 Guided 4-Step IR Discovery with Live Waveform
`ManualIrLabScreen` Easy Mode SHALL guide unknown device discovery across 4 explicit steps (`Step 1..4 of 4`), render live candidate `WaveformEnvelope` previews in `kHz`, and support `Prev`, `Retry`, `Skip`, `Pause`, `Stop`, and secondary-command verification.

#### Scenario: Guided discovery progresses across 4 steps and renders waveform
- **GIVEN** a phone with a `Ready` IR emitter in `ManualIrLabScreen`
- **WHEN** the user sends a candidate test in Step 2, confirms `Yes, it works`, verifies a secondary command in Step 3, and saves in Step 4
- **THEN** Easy Mode renders `Step X of 4`, a live waveform in `kHz`, and persists verified primary and secondary signals into `CustomProfile`

### Requirement: FR-406 Cross-Category Global IR Code Discovery Search
`ManualIrLabViewModel` SHALL support offline keyword search across all bundled Flipper-IRDB and native AC catalog profiles by category, brand, model, or protocol, loading any match directly into the waveform tester or sequence builder.

#### Scenario: Offline search finds Samsung and NEC profiles cleanly
- **WHEN** the user queries `"Samsung"` or `"NEC"` in Global IR Code Discovery
- **THEN** matching offline entries appear and can be loaded into waveform preview or appended to a signal sequence

### Requirement: FR-407 Programmable Signal Sequence Builder and Runner
`ManualIrLabScreen` SHALL provide a `Sequence` tab to build ordered macros of IR signal steps and bounded delay steps (`50..10000 ms`), reorder or remove steps, step through or run full sequences, and cancel immediately on `Stop`.

#### Scenario: Sequence builder executes delays and stops cleanly on cancellation
- **WHEN** the user adds an IR signal step and a delay step and taps `Run Sequence` or `Stop`
- **THEN** steps execute in order using `IrDispatcher` and stop immediately when `Stop` is tapped while recording execution history

### Requirement: FR-408 Custom IR Remote Layout Editor and SAF Export
`TvRemoteScreen` SHALL allow editing custom IR remote button layouts (`Add`, `Rename`, `Reorder`, `Remove`, `Reset`) and exporting custom profiles via SAF JSON while keeping built-in bundled profiles immutable.

#### Scenario: Custom IR remote buttons persist renames and ordering in Room
- **GIVEN** a saved custom IR remote profile
- **WHEN** the user renames, reorders, adds, or resets buttons in the Custom Remote Editor
- **THEN** the updated `CustomProfile` is saved in Room without affecting bundled catalog assets

### Requirement: FR-409 Honest One-Way IR and External Receiver Disclosure
`ManualIrLabScreen` and `AssistantScreen` SHALL keep Android `ConsumerIrManager` transmit-only honesty visible and keep external IR capture gated unless a verified USB/BLE/LAN receiver is attached.

#### Scenario: External receiver remains unsupported when absent
- **WHEN** no external USB/BLE/LAN IR receiver is attached
- **THEN** IR Lab displays `UnsupportedNotAttached` honesty notice and never simulates IR capture

### Requirement: FR-410 Smart Plug Compact Dashboard and 2x2 Quick Controls
`SmartPlugDetailScreen` Power tab SHALL display side-by-side compact `Live power` (`W`) and `Today` (`kWh`) summary cards plus a 2×2 `Quick controls` grid (`Schedule`, `Countdown`, `Child lock`, `Smart Off`) navigating cleanly to Timer and Settings tabs.

#### Scenario: Tapping Quick controls jumps directly to Timer or Settings
- **WHEN** the user taps `Schedule` or `Smart Off` in `Quick controls`
- **THEN** `SmartPlugDetailScreen` switches directly to `Timer` or `Settings` while keeping energy chart snapshots intact

### Requirement: FR-411 Smart Off Startup Grace Period and Stale Telemetry Guard
`AutomationEngine` SHALL reject stale telemetry (`isStale`) and enforce a configurable startup grace period (`durationMinutes`, `0..60` min) before evaluating low-power `OVERCHARGE_CUTOFF` duration and `+1.0 W` hysteresis.

#### Scenario: Smart Off respects grace period and ignores stale telemetry
- **GIVEN** an enabled `OVERCHARGE_CUTOFF` rule with `durationMinutes = 5` and `belowWattsDurationMinutes = 10`
- **WHEN** low-power telemetry arrives during the first 5 minutes of ON state or arrives stale
- **THEN** `AutomationEngine` does not cut power until grace period plus observation window elapse on fresh online telemetry

### Requirement: FR-412 Smart Off Settings and High-Risk Load Warning
`PlugSettingsTab` SHALL expose configurable Smart Off Threshold (`W`), Observation (`min`), and Grace period (`min`) controls and display an explicit warning on high-risk loads/pumps where Smart Off defaults to disabled.

#### Scenario: High-risk smart pump displays Smart Off safety warning
- **WHEN** a `SMART_PUMP` or `isHighRiskLoad` plug opens `PlugSettingsTab`
- **THEN** the Smart Off card displays a high-risk warning notice that automated cutoff never replaces physical electrical protection

### Requirement: FR-413 Protocol-Specific Smart Home Pairing Guides and Honest Disclosure
`AddDeviceScreen` SHALL show protocol-specific setup instructions (`Tuya Wi-Fi EZ/AP LAN`, `Local MQTT`, `Home Assistant LAN`) tailored to the selected transport, plus honest offline BLE and Matter capability disclosure.

#### Scenario: Switching transport updates local pairing steps
- **WHEN** the user switches between `Tuya LAN`, `Local MQTT`, and `Home Assistant LAN` in `AddDeviceScreen`
- **THEN** the Pairing Guide card updates its step-by-step instructions to match the chosen local protocol
