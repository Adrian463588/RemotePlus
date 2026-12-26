# Changelog

All notable changes to **RemotePlus** are documented in this file.

## [0.9.2] — 2026-12-26

### Fixed
- **Samsung Indonesia OEM AC protocols & SmartIR Power-ON pairing fix (`native/ir-core`, `core/model`, `core/remote`, `feature/devices`, `feature/remote`, `core/iot`, `core/ai`, `app/widget`):**
  - Updated `COOLIX_24BIT` (`encode_coolix_request`) to emit standard 2-burst `199`-pulse frames (`5,244 µs` inter-frame gap, matching `IRremoteESP8266 kCoolixDefaultRepeat = 1` and `SmartIR #1405 / #1410` Samsung `B2 4D` OEM units).
  - Added 3 verified Samsung OEM native AC profiles right under **Samsung** (`ac-samsung-coolix-oem`, `ac-samsung-kelvinator-oem`, `ac-samsung-midea-oem`), exposed in **Add Device → AC → Samsung**, **AC Remote → More → Try another remote profile**, and **Manual IR Lab → Easy → AC**.
  - Added `AcProtocol.resolve(profileId, brand, model, protocolLabel)` so opaque catalog keys (SmartIR / Flipper hashes) and Samsung OEM units never silently fall back to `LG_28BIT`.
  - Fixed `PairDeviceViewModel.findPowerSignal()` and `ManualIrLabViewModel` so SmartIR AC profiles whose only `TvAction.POWER` button is named `"off"` never send **Power OFF** during the **Test Power** pairing step (now picks `cool auto 24` / non-off ON signal and keeps `"off"` in secondary test buttons).

## [0.9.1] — 2026-12-26

### Fixed
- **Samsung AC 21-byte extended Power ON/OFF & timing recovery (`native/ir-core`, `core/iot`, `core/ai`, `feature/devices`, `feature/remote`, `app/widget`):**
  - Fixed missing `3086/8864 µs` section headers and repeated `690/17844 µs` preamble in `encode_samsung_ac` (`native/ir-core/src/ac_protocols.rs`).
  - Added 3-section 21-byte (`349`-pulse) extended frames for `PowerOn`, `PowerOff`, and `Sleep` (`01 D2 0F 00 00 00 00` middle section) alongside 2-section 14-byte (`233`-pulse) state updates, verified byte-for-byte against `IRremoteESP8266` and bundled CC0 Flipper captures (`samsung-ac-ar12k.ir`, `samsung-wind-free.ir`).
  - Restored mandatory fixed bits in state bytes `9`, `10`, `12`, and `13`, plus `Auto2 (6)`, `Turbo (7)`, `Quiet`, and `Eco` rules.
  - Propagated `AcCommandTrigger.POWER_ON` / `POWER_OFF` across `PairDeviceViewModel`, `AcRemoteViewModel`, `UniversalDeviceDispatcher`, `RemoteToolExecutor`, and `WidgetActionExecutor`, preventing stale trigger reuse on `POWER_OFF`.
  - Updated `SAMSUNG_AC` catalog metadata (`21B Extended Power / 14B State`) and surfaced the native Samsung 21-byte Power ON test candidate in **Manual IR Lab → Easy → AC**.

## [0.9.0] — 2026-12-08

### Added
- **Home Screen Device Remote Widget (`DeviceRemoteWidgetProvider`, `DeviceWidgetConfigureActivity`):**
  - Multi-instance launcher widgets linked independently per `appWidgetId` to any saved IR (`AC`, `TV` / media) or local LAN/Tuya (`Smart Plug`, `Smart Bulb`) device via a searchable Compose device picker.
  - Tailored controls by category: **AC** (Power, Temp `−`/`+`, Mode cycle), **TV** (Power, Mute, Vol `−`/`+`, Ch `−`/`+`), **Smart Plug** (Power toggle + Refresh + live Watts badge), and **Smart Bulb** (Power + `25%`/`60%`/`100%` brightness presets).
  - Direct background execution through shared `UniversalDeviceDispatcher` (`CommandSource.WIDGET`) with Child Lock and high-risk interlocks enforced.
- **Home Screen AI Assistant Widget (`AiAssistantWidgetProvider`, `AiWidgetPromptActivity`):**
  - Compact launcher widget featuring up to 2 dynamic quick-command chips from saved devices plus a tap-to-prompt translucent Compose overlay supporting keyboard input and voice capture.
  - Routes natural-language commands through `AssistantIntentRouter` → real IR blaster or LAN transport, updates concise widget feedback (`"<Device>: <State> (IR/LAN)"`), and syncs pinned Remote Widgets for the same device.

## [0.8.2] — 2026-12-08

### Fixed
- **Assistant voice-to-text (`core/speech`, `feature/assistant`):**
  - Added automatic fallback from on-device `SodaSpeechRecognizer` (`ERROR_LANGUAGE_UNAVAILABLE` / missing offline pack) to the system default `RecognitionService` (`GoogleTTSRecognitionService` via `SpeechRecognizer.createSpeechRecognizer`), instead of aborting recording in 0 ms.
  - Tuned silence endpointing (`2,000 ms` complete silence, `1,500 ms` minimum speech) and preserved partial transcripts when `NO_MATCH`, `TIMEOUT`, or empty `onResults` occur.
  - Marshaled all `SpeechRecognizer` operations onto `Looper.getMainLooper()`, added `android.speech.action.RECOGNIZE_SPEECH` `<queries>`, and guarded against creation/start exceptions.
  - Synced `onStartVoiceCapture()` with active `uiState.speechLanguage` (`ID | EN`), allowed identical voice phrases across repeated captures, and surfaced active listening state plus localized `SpeechState.Error` feedback with a **System Voice** (`ACTION_RECOGNIZE_SPEECH`) fallback launcher.

## [0.8.1] — 2026-12-07

### Fixed
- **Assistant direct IR execution offline:** Colloquial and reversed device phrasing (`"matikan ac lg"` matching saved `LG AC`, `"matiin ac"`, `"nyalain ac lg"`, `"ac lg off"`, `"lg ac on"`, `"ac lg 22"`, and space-normalized room matching like `"bedroom"` for `"bed room"`) now routes deterministically to IR/IoT hardware without requiring an imported `.litertlm` model.
- **Natural dispatch confirmations:** Assistant replies now state the executed action and saved room clearly (`"Turning off LG AC in bed room — infrared signal sent."` / `"Mematikan LG AC di bed room — sinyal inframerah terkirim."`).
- **Missing-model spam & Regenerate guard:** Removed the `Regenerate` button and execution path when no local or loopback LLM is active, collapsed duplicate consecutive missing-model guidance bubbles, and fixed `LazyColumn` scroll clipping on finalized replies.
- **Assistant header subtitle:** Shortened offline direct-mode label (`Direct mode · Offline` / `Mode langsung · Offline`) so it no longer truncates beside the `ID | EN` language switcher.

### Changed
- **AC Remote UI/UX (`AcRemoteScreen`):** Removed duplicate `"Off"` status text in the hero display (now shows `Last: 24°C · Cool` when off), updated the Eco tile icon to `EnergySavingsLeaf`, and redesigned **Ask Assistant** into a Clean Crayon bottom action bar anchored cleanly above system insets.
- **Documentation & Release Metadata:** Overhauled `README.md` with clear 8-section structure, User Flow and Entity Relationship (ERD) Mermaid diagrams, and updated version metadata to `v0.8.1` (`versionCode = 9`).

## [0.8.0] — 2026-12-06

### Added
- Clean Crayon redesign of `AcRemoteScreen` and `AssistantScreen` with bilingual `ID | EN` toggle.
- Native LG AC Energy Control (`80% / 60% / 40% / OFF`), Outdoor Quiet, and `LG_ESAVER_28BIT` support across Rust `ir-core` + JNI.
- Scoped LiteRT-LM tool budgets, `Status Code: 3` overflow recovery, and schedule proposal cards (`"daftar jadwal"` / `"nyalakan lampu jam 7 malam"`).
- Pastel project banner (`design/exports/remoteplus-banner-pastel.jpg`).

## [0.7.0] — 2026-11-30

### Added
- Unified offline IoT catalog (`unified_iot_catalog.db.gz`, `9,097` schemas / `38,454` entities) and unified IR catalog (`unified_ir_catalog.db.gz`, `12,124` profiles / `458,118` signals).
- Room database `v7` (`MIGRATION_6_7` without destructive fallback) and local Smart Bulb color wheel / Curtain controls.

## [0.4.0] — 2026-11-28

### Added
- Initial tagged public release pipeline (`release.yml`), 16 KB ELF page alignment, Rust IR engine (`ABI v1`), and Android Keystore AES-256-GCM vault.
