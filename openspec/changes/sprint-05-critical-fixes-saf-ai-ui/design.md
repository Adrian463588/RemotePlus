## Architecture & Engineering Design

### 1. Crash Fix (`FR-501`)
- Keep `MainActivity : FragmentActivity` so `androidx.biometric.BiometricPrompt` continues functioning identically for Child Lock authentication.
- Pin `androidx.fragment:fragment-ktx:1.8.6` (and `androidx.fragment:fragment:1.8.6`) in `gradle/libs.versions.toml` and constrain/implement it cleanly so `biometric:1.1.0` cannot force legacy `fragment:1.2.5`.
- Add `context.findFragmentActivity()` unwrapping nested `ContextWrapper` layers (from in-app locale wrapping) before invoking system pickers or biometric prompts.

### 2. Hybrid Room/DataStore SSoT + Folder-Based SAF Workspace (`FR-502..FR-503`)
- **Rule:** Never open SQLite/Room directly over a SAF `DocumentFile` URI (`ParcelFileDescriptor`/WAL instability across scoped storage providers).
- **Solution:** Retain Room `v6` + DataStore as reactive local SSoT and bridge every mutation cleanly via `SafWorkspaceManager` (`:core:database`) using `ContentResolver` + `DocumentFile`:
  - Folder layout inside user-chosen tree root (creating `RemotePlus/` if the picked folder is not already named `RemotePlus`):
    - `RemotePlus/models/` (downloaded or imported `.litertlm` + `.sha256` manifest)
    - `RemotePlus/devices/infrared/devices.json`
    - `RemotePlus/devices/smart_home/devices.json`
    - `RemotePlus/profiles/{ac,tv,others}/` (exported/custom IR profiles & `.ir` packs)
    - `RemotePlus/automation/rules.json`, `scenes.json`
    - `RemotePlus/energy/energy.json`
    - `RemotePlus/ai/sessions/sessions.json`
    - `RemotePlus/settings/preferences.json`
    - `RemotePlus/backups/snapshot-latest.json` (versioned schema `1`, SHA-256 checksum)
- **Non-destructive Restore & Sync:**
  - Every JSON document stores `schemaVersion = 1`, `updatedAtEpochMs`, and deterministic SHA-256 checksum envelope (`SafJsonEnvelope<T>`).
  - Restoring on first launch or workspace re-selection merges non-destructively (newer or missing local IDs preserved, corrupt JSON isolated/skipped with explicit warning state instead of crashing).
  - Sensitive credentials (Tuya localKey, MQTT password, Home Assistant token) stay encrypted in Android Keystore (`CredentialStore`) and are NEVER serialized in plaintext to SAF JSON.
- **First Launch Onboarding:**
  - `StorageOnboardingScreen` appears only when `storageOnboardingCompleted == false`.
  - Primary CTA: `Select Storage Folder` (`OpenDocumentTree` + `takePersistableUriPermission(READ | WRITE)`).
  - Secondary CTA: `Use App-Private Storage` (marks setup complete without blocking automated UI tests or offline evaluation when no folder is chosen, allowing folder selection any time later in Settings).

### 3. Verified One-Click AI Model Download & Streaming LiteRT-LM (`FR-504..FR-506`)
- **Pinned Source:** Hugging Face `litert-community/gemma-4-E2B-it-litert-lm` at commit `2e12bfd869b2962984f97a1f2a26807316d534cc`, file `gemma-4-E2B-it.litertlm` (`2,588,147,712` bytes, SHA-256 `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`, `apache-2.0`).
- **Execution Architecture:**
  - `ModelDownloadWorker` (`CoroutineWorker` with `ForegroundInfo(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)`) executes HTTP `GET` with `Range: bytes=<offset>-` into `filesDir/ai/gemma-4-E2B-it.litertlm.part` (resuming on HTTP `206`, restarting cleanly on `200`, resetting corrupt tail on `416`), reports real progress (`bytesDownloaded`, `totalBytes`, `bytesPerSec`, `etaSeconds`), verifies exact byte length + streaming SHA-256, atomically promotes to private runtime model path (needed for LiteRT `EngineConfig` native `mmap`), and copies into SAF `RemotePlus/models/gemma-4-E2B-it.litertlm` when SAF workspace is attached.
  - Discovery on launch / AI tab open: checks existing runtime model first, then scans SAF `RemotePlus/models/*.litertlm` and verifies header/checksum before prompting download.
  - Controls: `Download AI Model`, `Pause`, `Resume`, `Cancel`, `Retry`, `Delete Model`, `Move/Sync to SAF`, plus `Import .litertlm` moved to `Settings -> Local AI`.
  - **LiteRT-LM Streaming & Tools:** Use `Conversation.sendMessageAsync` wrapped in Kotlin `Flow<String>` with cancellation (`conversation.cancelProcess()`). Expand `RemoteToolExecutor` to support all deterministic device, AC, TV, IR, profile lookup, automation, schedule, energy, disambiguation, and high-risk confirmation actions offline. Persist sessions in Room `v6` (`ai_sessions`, `ai_messages`) mirrored to SAF `ai/sessions/sessions.json`.

### 4. Strict Brand Pairing, Expanded CC0-1.0 Catalog & Clean Crayon UI (`FR-507..FR-512`)
- **Strict Brand Isolation (`UniversalDeviceCatalog.candidateProfileIdsFor`):** Filter strictly by `(category + primaryBrand)`. Never include sibling brands when stepping profiles (`Profile 1 of N`). Keep `Manual IR Lab` / `Change brand` as explicit user choices.
- **TV Action Normalization (`TvAction.fromSignalName`):** Map `up_arrow`/`down_arrow`/`left_arrow`/`right_arrow`, color buttons (`red`/`green`/`yellow`/`blue`), media playback, and inputs so real Flipper-IRDB Sony/LG/Samsung profiles drive native D-pad controls instead of overflowing to `Additional profile keys`.
- **CC0-1.0 IR Database Curation:** Run deterministic build-time validation script ingesting curated multi-profile packs from pinned `Lucaslhm/Flipper-IRDB@d126fb1b6f1e114c52b4a8c19839ea65e3a9c24d`, deduplicating identical signal command signatures, sorting rich multi-command TV profiles ahead of 6-key stubs, validating 100% of `.ir` files through Rust `parse_flipper_ir` (`cargo test`), and recording attribution (`LICENSE-CC0-FLIPPER-IRDB.txt` / metadata).
- **UI Redesign:** Clean Crayon Style across `Home` (immediate 2-column grid + room/fav filter + clean empty state), `Energy`, `Smart`, `AI` (`Model belum tersedia` vs clean `● Ready` chat), `Settings`, `AC Remote` (compact Mi-Remote-inspired single-viewport layout + snackbar feedback), and `TV Remote` (clean header + volume/channel rockers + D-pad + action dock, strictly capability-driven).
