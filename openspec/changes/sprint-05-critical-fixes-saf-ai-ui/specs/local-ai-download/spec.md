## ADDED Requirements

### Requirement: FR-504 Verified One-Click AI Model Download & Auto-Discovery
RemotePlus SHALL provide one-click resumable download of pinned `gemma-4-E2B-it.litertlm` (`2,588,147,712` bytes, SHA-256 `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`), verify storage and SHA-256 integrity, discover valid SAF `models/` artifacts automatically, and expose Pause, Resume, Cancel, Retry, and Delete controls.

#### Scenario: TC-10 One-click download reports real progress and supports Pause/Resume/Cancel
- **GIVEN** `Model belum tersedia` is displayed on the AI tab
- **WHEN** the user taps `Download AI Model`
- **THEN** `ModelDownloadWorker` starts HTTP `Range` streaming, reports real downloaded bytes, percentage, speed, and ETA, pauses/resumes cleanly without corrupting partial files, and transitions to `Ready` only after byte-size and SHA-256 verification

#### Scenario: TC-11 Preflight storage check and corrupt/network failures recover cleanly
- **GIVEN** insufficient free device storage, offline network, HTTP error, or mismatched checksum
- **WHEN** download or verification fails
- **THEN** RemotePlus shows an actionable human error message with `Retry` (cleaning invalid files) and never marks the model `Ready`

#### Scenario: TC-12 Valid existing SAF model auto-discovers without re-downloading
- **GIVEN** a valid `gemma-4-E2B-it.litertlm` exists inside configured SAF `RemotePlus/models/`
- **WHEN** RemotePlus initializes the AI repository
- **THEN** it validates and mirrors/bridges the model to runtime path and becomes `● Ready` automatically

### Requirement: FR-505 Offline Streaming Chat, Session Persistence & Clean AI UI
RemotePlus SHALL render minimal empty-state onboarding (`Download AI Model` only) when no model is ready and clean streaming offline chat (`● Ready`, `Stop`, `Regenerate`, `New chat`, `Clear session`, compact quick prompts hidden after first message, persisted Room/SAF history) when ready, moving manual `.litertlm` SAF import and technical metrics into `Settings -> Local AI`.

#### Scenario: TC-13 Offline AI chat streams tokens and can be stopped or regenerated
- **GIVEN** a validated local `Gemma 4 E2B IT` runtime (or deterministic offline fallback runtime in instrumentation)
- **WHEN** the user submits a prompt offline and taps `Stop` or `Regenerate`
- **THEN** tokens stream cleanly, `Stop` aborts active generation via `cancelProcess()`, and conversation turns persist across process restarts

### Requirement: FR-506 Complete Deterministic Offline AI Tool Calling & Safety Guards
RemotePlus SHALL connect all deterministic smart home, IR, profile lookup, automation, schedule, energy, disambiguation, and risk confirmation tools offline without claiming physical state feedback for stateless IR frames.

#### Scenario: TC-14 Natural language device, AC, TV, automation, and energy commands invoke real tools
- **GIVEN** saved IR (`LG Bedroom` AC, `Living Room TV`) and Smart Plug devices
- **WHEN** the user asks to set AC to `24°C` Cool fan medium, mute/change TV channel, create an automation/schedule, or check energy usage
- **THEN** `RemoteToolExecutor` disambiguates ambiguous device names cleanly, requests compact confirmation for high-risk batch/power actions, emits truthful `Signal sent` feedback for IR without claiming hardware confirmation, and persists changes locally

#### Scenario: TC-15 Malformed/unsupported AI requests fail safely offline
- **WHEN** the model or user specifies an invalid device, out-of-range temperature, or non-existent action without cloud access
- **THEN** the assistant returns a grounded explanation and suggested valid action without crashing or sending corrupted IR payloads
