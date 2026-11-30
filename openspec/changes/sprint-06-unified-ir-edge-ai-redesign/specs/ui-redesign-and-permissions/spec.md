## ADDED Requirements

### Requirement: FR-610 Clean Crayon UI/UX Navigation Overhaul
RemotePlus SHALL use Clean Crayon Material 3 hierarchy modeled on Mi Remote and Tuya/Hemma clarity: Home prioritizes a clean header, single room/view filter strip, compact energy/scenes strip, and 2-column device grid with hardware diagnostics in Settings; Add Device uses a 3-step `Category -> Single Brand -> Guided Test` flow without duplicate chips; and remotes render capability-matched layouts with progressive disclosure.

#### Scenario: TC-10 Add Device renders single non-duplicated brand selection and dynamic capability remotes
- **WHEN** opening `Add Device -> Air Conditioner` and selecting a paired TV or AC
- **THEN** brands appear in one clean searchable list without duplicate `Popular` + `All brands` chip repetition, and saved devices open capability-matched remotes with progressive-disclosed secondary buttons

### Requirement: FR-611 Complete Runtime Permission & Picker Stability Audit
Every permission prompt, SAF picker, ZIP/file importer, Bluetooth OFF/denied check, Nearby Wi-Fi/mDNS/SSDP discovery, Microphone `SpeechRecognizer`, Camera2 QR scanner, `BiometricPrompt`, and WorkManager foreground notification SHALL safely unwrap `Activity` contexts, enforce double-tap guards, recover gracefully on denial/missing activity, and execute without force-close or unhandled exceptions on Android 16.

#### Scenario: TC-11 Bluetooth-OFF, permission denials, and native pickers recover safely with zero crashes
- **WHEN** invoking BLE scan with Bluetooth disabled, denying Camera/Mic/Notifications/Wi-Fi permissions, or canceling OS DocumentsUI pickers
- **THEN** the UI shows clear inline recovery actions without throwing uncaught exceptions or crashing

### Requirement: FR-612 Synchronized Engineering Documentation (`AGENTS.md` & `README.md`)
`AGENTS.md`, `README.md`, `THIRD_PARTY_NOTICES.md`, and `output/sprint-06/` reports SHALL accurately reflect the current modular codebase, unified prebuilt SQLite database, license audit, Edge Gallery / SAF architecture, and verified physical device test metrics.

#### Scenario: TC-12 OpenSpec validation and repo documentation consistency pass strictly
- **WHEN** running `npx @fission-ai/openspec validate --all --strict`
- **THEN** all OpenSpec specifications pass without errors and `AGENTS.md` / `README.md` match implemented modules and verified outputs
