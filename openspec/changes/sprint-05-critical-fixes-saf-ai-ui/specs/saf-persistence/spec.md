## ADDED Requirements

### Requirement: FR-501 Crash-Free ActivityResult & Biometric Host
RemotePlus SHALL host all Compose `ActivityResultLauncher` pickers (`OpenDocumentTree`, `OpenDocument`, `RequestPermission`) and `BiometricPrompt` inside `MainActivity` without exceeding 16-bit `FragmentActivity` request codes across any navigation route or localized `ContextWrapper`.

#### Scenario: TC-01 Launching file or folder pickers never throws requestCode overflow
- **GIVEN** the user opens AI Assistant (`Settings -> Local AI -> Import .litertlm`), Storage Onboarding, or Settings `Workspace folder` on Android 16
- **WHEN** tapping `Select Storage Folder` or `Select .litertlm file`
- **THEN** system DocumentsUI opens cleanly without throwing `IllegalArgumentException: Can only use lower 16 bits for requestCode` and child lock `BiometricPrompt` continues functioning

### Requirement: FR-502 First-Launch SAF Workspace Initialization & Recovery
RemotePlus SHALL guide first-time users to configure a persistent `RemotePlus/` folder via Storage Access Framework (`OpenDocumentTree` + `takePersistableUriPermission`) with an explicit non-blocking app-private fallback, automatically create required subfolders, and restore valid existing workspace data non-destructively.

#### Scenario: TC-02 Selecting a folder initializes structured RemotePlus subfolders
- **WHEN** the user selects a directory tree on first launch (or later in Settings)
- **THEN** RemotePlus persists URI permissions and creates `RemotePlus/models/`, `devices/infrared/`, `devices/smart_home/`, `profiles/{ac,tv,others}/`, `automation/`, `energy/`, `ai/sessions/`, `settings/`, and `backups/`

#### Scenario: TC-03 App reinstall or storage restore recovers valid SAF workspace data
- **GIVEN** a `RemotePlus/` folder containing valid saved IR devices, IoT configs (without plaintext secrets), automations, settings, and/or `.litertlm` model
- **WHEN** the user attaches that folder on launch or runs `Restore`
- **THEN** RemotePlus restores and merges non-destructively into Room `v6` and DataStore while ignoring corrupt files safely with an explicit user warning

### Requirement: FR-503 Hybrid Sync, Security Boundary & Permission Revocation Recovery
RemotePlus SHALL synchronize devices, profiles, automation, energy snapshots, AI sessions, and non-secret settings atomically to checksummed JSON in SAF while keeping sensitive credentials encrypted in Android Keystore (`CredentialStore`), and SHALL never crash if SAF permissions are revoked externally.

#### Scenario: TC-04 Synced SAF JSON excludes plaintext credentials
- **GIVEN** Tuya, MQTT, or Home Assistant devices with saved secrets
- **WHEN** SAF backup/sync executes
- **THEN** JSON files contain device metadata and schema checksums without plaintext local keys, passwords, or tokens

#### Scenario: TC-05 Revoked SAF permission degrades safely with re-link prompt
- **GIVEN** persistable SAF permission is revoked by OS or user
- **WHEN** opening Home, AI, or Settings
- **THEN** the app keeps operating on local Room cache, reports `SAF permission missing` accurately, and offers `Reconnect Workspace Folder`
