## ADDED Requirements

### Requirement: FR-608 Multi-Model SAF Library & Full Workspace Persistence
RemotePlus SHALL persist all devices, rooms, groups, custom IR profiles, automations, energy summaries, chat sessions, non-secret preferences, and downloaded/imported `.litertlm` AI models inside the user's selected `SAF RemotePlus/` folder, SHALL auto-discover any valid `.litertlm` bundles (Gemma 4 E2B IT, Gemma 3n, Qwen, custom models) in `RemotePlus/models/` or an optional user-granted external SAF models folder, and SHALL support switching active models cleanly.

#### Scenario: TC-08 Pre-existing Gemma or Qwen .litertlm model in user SAF folder is discovered and switchable
- **GIVEN** a user places or links a valid `.litertlm` model (e.g., `gemma-4-E2B-it-q4.litertlm` or `Qwen2.5-1.5B-Instruct.litertlm`) inside their SAF workspace or linked SAF folder
- **WHEN** refreshing AI storage in Settings or AI tab
- **THEN** RemotePlus indexes and allows selecting that model without requiring the hardcoded single filename or blocking re-use

### Requirement: FR-609 Google AI Edge Gallery Handoff & Local API Server Integration
RemotePlus SHALL declare Android 11+ `<queries>` visibility for `com.google.ai.edge.gallery` to detect when Google AI Edge Gallery is installed, provide a direct Edge Gallery open/import workflow adhering strictly to Android Scoped Storage (no raw `/Android/data/` bypass), and support an optional user-configured local OpenAI-compatible HTTP API endpoint (`127.0.0.1` / RFC1918 LAN validated by `LanAddressValidator`) routed through RemotePlus's 31 deterministic smart-home & IR tools.

#### Scenario: TC-09 Local Edge Gallery / LiteRT-LM OpenAI endpoint executes deterministic tool calls safely while public endpoints remain blocked
- **GIVEN** a local OpenAI-compatible server endpoint on `http://127.0.0.1:8080/v1` (or RFC1918 LAN) vs a public internet URL
- **WHEN** configuring and invoking Local API Server mode in AI Settings
- **THEN** public non-LAN hosts are rejected cleanly, while loopback/LAN `/v1/chat/completions` dispatches validated RemotePlus tool calls without raw JSON leaks
