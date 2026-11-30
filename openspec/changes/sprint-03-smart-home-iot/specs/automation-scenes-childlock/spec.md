## ADDED Requirements

### Requirement: S03-08 S03-09 S03-13 Scenes, Schedules, Overcharge Protection & 3-Layer Child Lock
RemotePlus SHALL enforce distinct Physical Child Lock, App Child Lock (PIN/Biometric), and Anti Rapid-Tap cooldown through `UniversalDeviceDispatcher` across UI, Scenes, Automation, and AI, while providing scenes, repeat schedules, countdowns, auto-off, overcharge thresholds, and honest execution boundary disclosures.

#### Scenario: App Child Lock blocks UI, Scene, Schedule, and AI writes
- **GIVEN** Smart Plug `"Pompa"` has `appChildLock = true`
- **WHEN** manual UI tap, an automated schedule, a multi-device scene, or Local AI calls `POWER_OFF` / `POWER_ON`
- **THEN** `UniversalDeviceDispatcher` returns `LOCKED` and emits zero relay commands, while read-only energy telemetry stays accessible

#### Scenario: Rapid button tapping is debounced without blocking UI
- **GIVEN** a relay device has `cooldownMs = 1500` and received an immediate `POWER_ON`
- **WHEN** another state-changing toggle arrives within `1500ms`
- **THEN** `UniversalDeviceDispatcher` returns `RATE_LIMITED` immediately without queuing redundant switching bursts

#### Scenario: Overcharge auto-off rule triggers cleanly with missed-run safety
- **GIVEN** a plug reports `< 3.0 W` for `>= 40 minutes` on an enabled overcharge cutoff rule, or an Android schedule wakes `> 15 minutes` late under `SKIP_STALE_ON`
- **WHEN** `AutomationEngine` evaluates triggers
- **THEN** overcharge cutoff dispatches `POWER_OFF` once with idempotent `executionId`, and stale `POWER_ON` schedules are skipped and logged safely
