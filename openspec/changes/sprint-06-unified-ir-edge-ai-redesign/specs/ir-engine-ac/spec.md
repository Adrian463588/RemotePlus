## ADDED Requirements

### Requirement: FR-605 LG2 Dual Inverter & Expanded Clean-Room Stateful AC Encoders
`native/ir-core` SHALL encode `LG2` 28-bit Dual Inverter header timings (`3200/9900 us`) separately from legacy `LG` 28-bit timings (`8500/4250 us`), and SHALL implement verified clean-room stateful AC protocol encoders (including Midea 48-bit, Fujitsu, Haier, Toshiba, Daikin2, and Kelvinator alongside the existing 9 encoders) gating controls strictly per protocol capabilities.

#### Scenario: TC-05 LG and LG2 encoders produce distinct verified header waveforms
- **WHEN** encoding `24C Cool Auto` via `LG_28BIT` vs `LG2_28BIT`
- **THEN** both frames validate within Android `ConsumerIrManager` bounds and produce their distinct `8500/4250 us` vs `3200/9900 us` header mark/space durations

### Requirement: FR-606 Extended Consumer IR Protocol Parsing & Hardware Transmission
`native/ir-core` and Android `IrDispatcher` SHALL parse and encode extended Flipper IR protocols (`NEC`, `NECext`, `NEC42`, `NEC42ext`, `Samsung32`, `SIRC/15/20`, `RC5/RC5X`, `RC6`, `Kaseikyo`, `JVC`, `LG32`, `Pioneer`, `RCA`, `Denon`, `Sanyo`) plus Pronto Hex / Raw timings, handling toggle bits, bounded repeats, carrier frequency validation, and serialized main-thread-safe transmission while disclosing Android's lack of duty-cycle API control.

#### Scenario: TC-06 RC5/RC6 toggle bit flips cleanly between consecutive key dispatches
- **WHEN** an `RC5` or `RC6` parsed command is transmitted twice consecutively via Rust encoder
- **THEN** the toggle state alternates deterministically between transmissions and hardware capability / `<2s` duration limits are enforced

### Requirement: FR-607 Complete AC & Category Capability Gating
AC and category remote controllers SHALL only enable controls supported by the active device protocol or imported signal set, disabling unsupported features with honest status labels and preventing fabricated state claims over one-way IR.

#### Scenario: TC-07 Unsupported AC or category features are never active dead controls
- **GIVEN** an AC protocol or discrete IR profile without horizontal swing or heat support
- **WHEN** the user opens the remote controller
- **THEN** unsupported toggles are omitted or clearly disabled and dispatches show non-blocking `Sent (unverified)` receipts
