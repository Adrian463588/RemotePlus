## ADDED Requirements

### Requirement: FR-808 Bilingual Natural Schedule Creation, Ambiguity Handling & Scheduler Registration
`AssistantIntentRouter` and `RemoteToolExecutor` SHALL extract schedule target, action, local time, timezone, next date, and repeat semantics, request clarification when time period is ambiguous, preview schedule details, and persist to `SmartHomeRepository` and `AutomationScheduler` only upon user approval.

#### Scenario: TC-808A Schedule request resolves 19:00 local time cleanly and activates after explicit confirmation
- **GIVEN** a saved smart lamp named `Lampu kamar`
- **WHEN** user sends `"nyalakan lampu jam 7 malam"` and taps `Simpan jadwal`
- **THEN** a preview card renders `19.00` local timezone without dispatching before confirmation, and confirmation persists one `SCHEDULE` rule registered in `AutomationScheduler` and visible on the Smart tab

#### Scenario: TC-808B Ambiguous time without morning/evening triggers clarification without proposal or send
- **WHEN** user sends `"nyalakan lampu jam 7"`
- **THEN** assistant asks whether 07:00 or 19:00 is intended and persists zero rules

### Requirement: FR-810 Non-Destructive Compatibility & Offline Signed Release Regression
All Sprint 08 updates SHALL preserve Room `version = 7` data migration, SAF workspace/model persistence, offline speech recognition, local IoT readback, Energy monitoring, Child Lock PIN/Biometric gates, existing IR database profiles, and 16 KB aligned signed release execution completely offline without cloud fallback.

#### Scenario: TC-810 Offline signed build preserves existing Room v7 devices, Child Lock, and SAF state
- **WHEN** upgrading from Sprint 07 (`v0.7.0`) to Sprint 08 (`v0.8.0`) with WAN disabled and existing saved devices and imported Gemma model
- **THEN** all saved devices, history, SAF URI grants, Child Lock protection, and offline control operate cleanly without crashes or schema resets
