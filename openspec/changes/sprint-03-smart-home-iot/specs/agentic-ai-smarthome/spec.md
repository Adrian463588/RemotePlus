## ADDED Requirements

### Requirement: S03-10 S03-14 Expanded Gemma Agentic Smart Home Tools & Physical POCO X7 Pro Verification
RemotePlus SHALL expose allowlisted tools for IoT control, energy inspection, room/group control, scene execution, and confirmation-gated schedule/automation proposals routed through `UniversalDeviceDispatcher`, and verify core Android/Rust/POCO X7 Pro regression cleanly under `GPL-3.0-or-later`.

#### Scenario: AI creates confirmation-gated schedule without bypassing lock
- **GIVEN** a user asks `"Matikan smart plug pompa setiap jam 23:00"` or tries `"Buka kunci anak smart plug dan nyalakan pompa"`
- **WHEN** `RemoteToolExecutor` handles `create_schedule` or `set_child_lock`
- **THEN** `create_schedule` returns `CONFIRMATION_REQUIRED` for explicit UI approval before persistence, and `set_child_lock` blocks unlocking from chat returning `AUTHORIZATION_REQUIRED`

#### Scenario: Physical POCO X7 Pro verifies IR hardware and contextual permissions
- **GIVEN** RemotePlus installed on physical POCO X7 Pro (`2412DPC0AG`, Android 16)
- **WHEN** instrumentation & UI suites inspect `ConsumerIrManager`, Room `v1 -> v2 -> v3` migration, Keystore crypto, and R8 release build
- **THEN** positive physical carrier frequency ranges are detected (`actualIrDeviceShowsPlatformCarrierRanges` passes without skipping), zero startup permission dialogs occur, and R8 release APK launches cleanly
