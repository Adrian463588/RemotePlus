## ADDED Requirements

### Requirement: FR-709 Capability-Driven Dynamic Crayon IoT Controllers
Device control UI SHALL adapt dynamically to each device's category and DP/entity schema using Clean Crayon components rather than static mock layouts. Telemetry cards, charts, color pickers, and sliders SHALL render solely for supported capabilities and report `No live reading` when telemetry is absent.

#### Scenario: TC-709 Controller renders only supported schema entities and never displays fake telemetry
- **WHEN** opening a Smart Plug without real energy DPs or a Smart Bulb supporting brightness+CT without RGB
- **THEN** unsupported color wheels or fabricated Wattage numbers are never rendered; absent telemetry shows `No live reading` honestly

### Requirement: FR-710 Non-Destructive Room `v6 -> v7` Migration & Secret Isolation
`RemotePlusDatabase` SHALL upgrade from `version = 6` to `version = 7` via explicit `MIGRATION_6_7` tested on exported schema fixtures, preserving all existing IR remotes, IoT devices, rooms, homes, schedules, energy logs, and AI chat history without destructive migration, while keeping secrets out of Room and SAF.

#### Scenario: TC-710 Upgrading v6 database preserves saved devices and defaults schema columns
- **WHEN** migrating an existing `v6` SQLite fixture containing saved IR and IoT devices to `v7`
- **THEN** all rows survive migration intact and new Sprint 07 schema columns default safely to empty strings / zero flags

### Requirement: FR-711 High-Risk Appliance Confirmation Interlock & Local Tool Validation
Actuating sensitive device categories (`SMART_DOOR_LOCK`, `SMART_GARAGE_DOOR`, `SMART_OVEN`, `WATER_HEATER`, `SMART_CIRCUIT_BREAKER`, `SMART_GAS_VALVE`, `EV_CHARGER`) via touch UI, Automation, or AI tool execution SHALL require explicit confirmation interlock (or authenticated BiometricPrompt when enabled) before network dispatch.

#### Scenario: TC-711 High-risk device command pauses for explicit confirmation
- **WHEN** triggering unlock on a `SMART_DOOR_LOCK` or power-on on a `SMART_CIRCUIT_BREAKER`
- **THEN** RemotePlus blocks immediate actuation until explicit confirmation is granted by the user

### Requirement: FR-712 Local Automation, Energy Integration & Safe Runtime Notifications
Automation engine schedules/triggers and real trapezoidal Watt-to-kWh integration SHALL operate locally offline without cloud dependency, guarding Android 13+ `POST_NOTIFICATIONS` permissions safely without crashes when notification access is denied.

#### Scenario: TC-712 Denied POST_NOTIFICATIONS degrades automation alerts cleanly without force-close
- **WHEN** an automation rule completes while `POST_NOTIFICATIONS` is denied on Android 16
- **THEN** actuation succeeds cleanly and logs an in-app execution receipt without throwing `SecurityException` or crashing
