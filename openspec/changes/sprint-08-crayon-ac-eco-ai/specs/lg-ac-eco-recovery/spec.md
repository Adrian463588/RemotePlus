## ADDED Requirements

### Requirement: FR-804 Verified LG AC Energy Control, Quiet & Variant Recovery
`native/ir-core` and `:core:model` SHALL encode documented 28-bit LG Energy Control (`0x88C7D00`/`0x88C7E01`/`0x88C8004`/`0x88C7F02`) and Quiet (`0x88CA60C`/`0x88CA70D`) frames for `LG_28BIT` and `LG2_DUAL_28BIT`, plus legacy e-Saver (`LG_ESAVER_28BIT`, `0x8810045`), preserving JNI `ABI v1` without silent fallback on `Eco` or `Quiet` triggers.

#### Scenario: TC-804A LG 28-bit and LG2 encoders produce valid verified Energy Control frames and reject Eco while OFF
- **WHEN** encoding `AcTrigger::Eco` on `LG_28BIT` or `LG2_DUAL_28BIT` with power ON (levels 80%/60%/40%/OFF) vs power OFF
- **THEN** power ON yields `0x88C7D00` / `0x88C7E01` / `0x88C8004` / `0x88C7F02` with exact 28-bit nibble checksum and valid header timings, while power OFF fails with `CommandOutOfRange` and unrelated AC brands never emit LG words

#### Scenario: TC-804B User can switch compatible LG variant in-place without losing saved alias or room
- **GIVEN** a saved LG AC device named `AC LG` in `Bed room` using `ac-lg-standard-28`
- **WHEN** the user triggers `"Try another remote profile"` and selects `ac-lg-inverter-dual` or `ac-lg-esaver-28`
- **THEN** the saved device updates its `profileId` and protocol in Room while preserving `id`, `name`, `room`, and `isFavorite`

#### Scenario: TC-804C Enabling Eco on non-cooling mode transitions safely and clears mutually exclusive Turbo
- **GIVEN** an LG AC currently in `DRY` or `HEAT` mode with `turboMode = true`
- **WHEN** the user activates `Eco` (or adjusts mode/power afterward)
- **THEN** `Eco` sets mode to `COOL` and `turboMode = false`, while switching to another mode or powering OFF clears `ecoMode` consistently
