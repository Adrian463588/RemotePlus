## ADDED Requirements

### Requirement: FR-805 Clean Crayon Assistant UI with Header Language Toggle & IME-Safe Composer
`AssistantScreen` SHALL render a localized header (`Asisten` / `Assistant`), brief readiness indicator, compact header `ID / EN` toggle, device-grounded suggestion chips, and an IME-safe bottom composer without raw `.litertlm` filenames, stack traces, or disclaimer walls. Technical model, token, and error details SHALL reside in Diagnostics.

#### Scenario: TC-805 Assistant renders clean header, ID/EN pill, and human error banner on inference failure
- **WHEN** viewing the AI tab in Indonesian (`ID`) or English (`EN`) and an underlying engine error occurs
- **THEN** header displays `ID` (not `IN`), raw exception text like `2951 >= 2048` never appears in a chat bubble, and user sees localized recovery copy (`Asisten belum bisa menjawab. Coba lagi.`) while full details are logged in Diagnostics

### Requirement: FR-806 LiteRT-LM Token Budget & Dynamic Intent-Scoped Tool Injection
`LiteRtAiEngine` and `RemoteToolExecutor` SHALL budget system instructions, dynamic intent-scoped tool schemas (2-5 relevant tools per turn instead of all 31), bounded saved-device summaries, and sliding conversation history strictly within effective context limits, reserving headroom for output generation and retrying pre-dispatch with compressed context if a runtime token-limit error occurs.

#### Scenario: TC-806 Paired LG AC + long conversation history stays under context limit without Status Code 3 overflow
- **WHEN** invoking `"nyalakan ac lg"` or natural multi-turn follow-up queries with `gemma-4-E2B-it.litertlm` and 15+ prior turns
- **THEN** scoped tool providers + trimmed history stay within active `maxNumTokens` budget and never crash or fail with `Input token ids are too long`

### Requirement: FR-807 Hybrid Deterministic Bilingual Router & Local LLM Execution
`AssistantViewModel` SHALL route unambiguous Indonesian/English commands (`nyalakan ac lg`, `atur ac 24 derajat`, `aktifkan hemat energi ac lg`, `turn on bedroom lamp`, `daftar perangkat`) through a deterministic policy-validated fast path (`AssistantIntentRouter`) into `RemoteToolExecutor`, while flexible/conversational requests execute through budgeted local `LiteRtAiEngine` tool calling.

#### Scenario: TC-807 Clear bilingual command executes once via shared dispatcher and renders concise receipt
- **WHEN** user submits `"nyalakan ac lg"` with a unique `LG AC` saved in Room
- **THEN** the command validates against capabilities, dispatches once via `IrDispatcher`, persists desired state, and renders `Sinyal untuk menyalakan AC LG sudah dikirim.` with an `Open remote` action

### Requirement: FR-809 Safety Interlocks & Turn Idempotency on Regenerate
Assistant SHALL emit zero hardware IR/IoT commands for ambiguous targets, unknown state toggles without power confirmation, out-of-range parameters, child-locked devices, malformed tool JSON, cancelled schedules, or `Regenerate` actions. `Regenerate` SHALL strictly rephrase/refresh assistant text without re-dispatching physical hardware writes from prior turns.

#### Scenario: TC-809 Regenerate never re-transmits physical IR or IoT commands and ambiguity pauses cleanly
- **WHEN** `"nyalakan ac lg"` dispatches once and the user taps `Regenerate` (or two LG ACs exist without clarification)
- **THEN** `Regenerate` produces refreshed text without calling `IrDispatcher` again, and ambiguous matching shows selectable device chips with zero transmission
