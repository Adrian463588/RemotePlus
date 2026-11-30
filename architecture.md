# RemotePlus — Architecture v1

## Decisions
Kotlin/Jetpack Compose owns UI, Android APIs, storage, orchestration and lifecycle. Rust owns pure protocol codecs, signal validation, parsers and state encoding; not Android hardware APIs or UI. Use a single narrow JNI bridge (cargo-ndk); no duplicate Kotlin codecs. MVVM with unidirectional state, repository interfaces where justified, constructor injection and one composition root. No unnecessary use-case class for trivial CRUD. Gradle version catalog, pinned NDK/Rust/LiteRT dependencies, minSdk 26 proposed; arm64 first, x86_64 for emulator tests if native dependencies support it. Target SDK according to release requirements, not a guessed value.

## Directory contract
```text
RemotePlus/
  AGENTS.md
  PRD.md
  architecture.md
  design.md
  app/
  core/
    model/
    database/
    designsystem/
    remote/          # catalog, dispatcher, Kotlin transport ports
    nativebridge/    # JNI wrapper only
    ai/              # LiteRT adapter, command policy
    speech/          # STT interface and selected implementation
  feature/
    devices/
    remote/
    assistant/
    settings/
  native/
    Cargo.toml
    ir-core/         # pure Rust
    ir-jni/          # adapter
  openspec/          # only canonical spec tool workspace
  output/
    sprint-01/
    sprint-02/
    ...
  gradle/
  tools/             # reproducible catalog conversion and QA scripts
  .github/workflows/
```
Only create a module when its sprint requires it. Normal Gradle wrapper/config, .gitignore, build outputs and tool-required root dotfiles allowed; no nested project clones, root dump, duplicate specs, external worktrees without explicit approval. Build/cache files ignored. Model runtime files use Android app-private storage, not repo. SAF user-selected storage is separate from source tree.

## Dependency graph
```mermaid
flowchart TD
 A[Compose features] --> V[ViewModels StateFlow]
 V --> R[Remote repository and dispatcher]
 V --> AI[Local AI orchestrator]
 V --> ST[Speech adapter]
 AI --> P[Tool schema and policy]
 P --> R
 R --> DB[Room catalog and saved devices]
 R --> J[JNI bridge]
 J --> RC[Rust codec and parser]
 R --> T[Android IR transport]
 T --> H[ConsumerIrManager or supported accessory]
 AI --> L[LiteRT-LM adapter]
 L --> M[Validated private model file]
```
Feature modules never depend on one another; app wires navigation and dependency injection. core:model pure Kotlin. Single shared dispatcher for manual, widget, macro and AI. Database is single source of truth for configuration, not real appliance state. Repository interface and fake transport enable JVM tests. Feature owners can build independently, integration owner alone modifies app navigation, shared contracts/version catalog. No new abstraction until there are distinct implementations or a test seam.

## IR boundary
Kotlin `IrTransport.capabilities()` and `suspend send(frame): SendReceipt`. Android adapter checks hasIrEmitter(), getCarrierFrequencies(), TRANSMIT_IR manifest permission; send on IO dispatcher with serialized bounded queue. Optional feature manifest required=false. ConsumerIrManager.transmit(frequencyHz, alternating mark/space microseconds) is synchronous and has pattern duration limit (<2 seconds per call per API documentation); enforce limits before JNI and before hardware. No generic repeat on toggle; repeat behavior comes from profile. Rust `encode(profile, command, state) -> Result<Frame, CodecError>`; `parse(format, bytes) -> Result<Profile, ParseError>`. Versioned bounded JSON or simple byte arrays across JNI, no raw pointer ownership exposed, translate errors, prevent panic crossing FFI, fuzz parsers. Validate positive durations, checked arithmetic, frame and input size bounds, frequency support, protocol repeat/checksum. AC codecs preserve complete state payload, mode constraints and model-specific checksums. No universal AC encoding guess. Store previous desired state separately from observed state (usually unknown).

## Local data
Room entities: Device(id, room, name, alias, profileId); Profile(id, category, brand, model, source, license, revision, verification); Command(profileId, action, payloadRef, semantics); DesiredState(deviceId, json, updatedAt); Receipt(id, deviceId, action, timestamp, result); Macro(id, steps); ModelMetadata(id, version, format, sha256, localPath, status). Use immutable catalog revisions, indexed normalized aliases, FK constraints and migration tests. DataStore preferences for locale/theme/STT. Catalog packs imported transactionally with rollback; no executable content, path traversal, XML external entities or unbounded archives.

## AI execution contract
LLM sees only authorized saved device summaries and supported actions, not file paths or arbitrary API access. Tool schema example:
```json
{"name":"control_device","arguments":{"device_id":"ac-bedroom","action":"set_temperature","temperature_c":24}}
```
Other allowlisted tools: list_devices, get_capabilities, request_clarification; action enum power_on/off/toggle, set_temperature, set_mode, set_fan_speed, set_swing, volume_up/down, mute, channel, input, navigation, validated macro. Validate exact schema, reject extra fields and unknown IDs, constrain values per profile, distinguish discrete power from toggle. One final transcript produces one request ID; replay suppression and bounded action count; never execute partial streaming JSON. Serialize commands; do not automatically retry uncertain transmission. High-risk actions require explicit confirmation. LLM can propose, deterministic dispatcher authorizes and executes. Results: SENT_UNVERIFIED, UNSUPPORTED, AMBIGUOUS, NEEDS_CONFIRMATION, FAILED, CANCELLED. Never say device is ON just from send success. User feedback may update observed state manually. Prompt injection from catalog, filenames or conversation cannot grant tool permissions.

## Model & audio lifecycle
SAF ACTION_OPEN_DOCUMENT_TREE with persistable read grant or ACTION_OPEN_DOCUMENT for one file; use ContentResolver streams, not guessed filesystem paths. If runtime needs seekable local path copy atomically into private no-backup storage, check free space for temporary copy, hash and runtime format, validate pinned manifest if available, progress/cancel, clean partials, preserve old working model. Model states absent/importing/validating/ready/loading/running/error. Runtime single session with bounded context and output, lazy load, cancellation, memory/thermal checks, unload on demand. CPU baseline, GPU only if verified; no assumption of universal NPU. Download is explicit online operation, inference offline. STT Android on-device availability and locale check; fallback one multilingual runtime, push-to-talk, RECORD_AUDIO permission and lifecycle release, final transcript only. No server fallback silently.

## Verification
`cargo fmt --all -- --check`, `cargo clippy --workspace --all-targets -- -D warnings`, `cargo test --workspace` from native; Windows `gradlew.bat :app:assembleDebug :app:testDebugUnitTest lintDebug` (add explicit module test tasks), `gradlew.bat :app:connectedDebugAndroidTest` on device. `adb devices`, `adb shell pm list features`, logcat filtered without private text. Golden IR vectors verified against known reference decoder or receiver, property/fuzz tests, JNI smoke on arm64, fake transport tests, Room migration, Compose UI semantics, physical AC/TV checklist, AI schema and bilingual evaluation, airplane mode and denied permissions. Emulator cannot certify IR transmission. Release signing secrets external to repo; SBOM/license review and dependency scan.

---

## Sprint 03 Revision 01 — Smart Home IoT & Unified Dispatch Extension
- Added modules: `:core:iot` (Tuya Local LAN `3.1`–`3.5`, LAN discovery via Tuya UDP `6666/6667` / NSD / SSDP, `LanAddressValidator`, `AndroidKeystoreCredentialStore`, `MqttLocalTransport`, `HomeAssistantLocalTransport`, `UniversalDeviceDispatcher`, `EnergyEngine`, `AutomationEngine`, `AutomationScheduler`), `:feature:energy`, and `:feature:automation`.
- Extended `native/ir-core` (`src/iot_codec.rs`) & `native/ir-jni` (`nativeTuyaCrc32`, `nativeValidateTuya55aaFrame`) without breaking ABI `v1`.
- Upgraded Room to `version = 3` (`Migration(2, 3)`, `schemas/.../3.json`) for multi-home spaces, room device groups, IoT devices/states, energy telemetry samples/aggregates, scenes, automation rules, and deduplicated execution logs.
- Security boundaries: AES-256-GCM Keystore vault in `noBackupFilesDir` (zero plaintext keys in SQLite), `network_security_config.xml` (`cleartextTrafficPermitted="false"`), private RFC1918/loopback host allowlisting, Biometric/PIN Child Lock across UI/Scenes/AI, and explicit UI confirmation before saving AI-proposed schedules.
- Verified end-to-end on physical **POCO X7 Pro (`2412DPC0AG`, Android 16)** alongside loopbacks; detailed evidence resides in [output/sprint-03/revision-01/summary.md](output/sprint-03/revision-01/summary.md).

---

## Sprint 03 Revision 03 — Tuya Smart Life Parity & Room v5 Extension
- **Domain & Room Schema (`v5`):** Extended `:core:model` with `SMART_PUMP` (high-risk load confirmation), `IOT_GATEWAY`, expanded `DeviceCapability` / `TuyaDpsProfile` variants (v2 metering with PF/DP 26 fault/inching, multi-gang strip, curtain, env/binary sensors), `OperationStats`, `SolarEvent`, `ConditionLogic`, and `AutomationCondition`. Upgraded Room to `version = 5` (`MIGRATION_4_5`, `core/database/schemas/.../5.json`) and DataStore `UserPreferences` (`showEnergyCard`, `showIndoorEnvCard`, `showQuickScenesCard`, `solarLatitude`, `solarLongitude`).
- **Offline Solar, QR & Rule Engine (`:core:iot`, `:core:ai`):** Added pure offline NOAA `SolarCalculator` (with polar null-guard), `QrProvisioningParser` (`remoteplus://pair?...` and JSON, `LanAddressValidator` enforcement, honest Matter `MT:` disclosure), `TuyaDpsMapper` DP 26 fault & DP 44 inching support, `EnergyEngine` period offsets (`< Prev / Next >`), `computeOperationStats`, and `clearLocalEnergyAndVerify`, `AutomationEngine` AND/OR condition evaluation + `DELAY_SECONDS`/`TRIGGER_SCENE`/`SEND_LOCAL_NOTIFICATION` actions + `detectRuleConflicts`, and expanded `RemoteToolExecutor` Tuya tools (`get_schedules`, `set_relay_status`, `set_light_mode`, confirmed `clear_energy_data`).
- **Camera2 + ZXing On-Demand QR (`:feature:devices`):** Added `OfflineQrCameraView` (`com.google.zxing:core:3.5.3`) gated strictly behind an explicit `Enable Camera Scanner` user action (zero startup `CAMERA` permission requests), plus inline manual QR payload parsing.
