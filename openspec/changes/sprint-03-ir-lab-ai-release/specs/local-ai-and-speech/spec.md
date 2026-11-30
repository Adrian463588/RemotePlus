## ADDED Requirements

### Requirement: FR08 FR09 Offline Gemma 4 E2B IT Lifecycle & Verified Tool Execution

RemotePlus SHALL manage local `.litertlm` model import via SAF with explicit external download notice, disk checks, progress/cancel, SHA-256 verification, and allowlisted AI tool execution routed through shared `IrDispatcher`.

#### Scenario: Assistant works honestly without bundled weights
- **GIVEN** no `.litertlm` model file has been imported
- **WHEN** the user opens Assistant or Settings -> Model Manager
- **THEN** the UI shows model-absent state, discloses approximate file size and Gemma Terms of Use before opening the external Hugging Face link, and offers `Select .litertlm file` via SAF `OpenDocument`

#### Scenario: Ambiguous device or blind power toggle triggers clarification
- **GIVEN** two ACs exist in different rooms or user says "toggle living room AC power" with unknown power state
- **WHEN** AI tool executor validates a `control_device` call
- **THEN** it rejects blind IR dispatch and returns structured clarification options instead of guessing a device or toggling power

#### Scenario: Malformed or out-of-range AI tool parameters are rejected
- **GIVEN** an AI tool call specifies temperature 10°C or an unallowlisted command/device ID
- **WHEN** `RemoteToolExecutor` validates the call
- **THEN** it blocks execution, logs a structured validation error, and invokes zero hardware IR calls

### Requirement: FR10 Bilingual Speech-to-Text Lifecycle

RemotePlus SHALL provide push-to-talk speech recognition supporting Indonesian (`id-ID`) and English (`en-US`) with explicit 15s initial speech / 30s session timeouts, ignoring partial/duplicate callbacks after release/cancel.

#### Scenario: Stale STT partial callbacks are suppressed after cancel
- **GIVEN** an active STT session is cancelled or reaches deadline
- **WHEN** late `onPartialResults` or `onResults` arrive from `RecognitionListener`
- **THEN** the adapter ignores stale transcripts and returns safely to idle state
