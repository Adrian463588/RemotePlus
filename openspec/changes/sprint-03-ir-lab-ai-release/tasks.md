## 1. Specs, Licensing & Design

- [x] 1.1 Create GPL-3.0-or-later `LICENSE`, `THIRD_PARTY_NOTICES.md`, `SECURITY.md`, and validate `sprint-03-ir-lab-ai-release` OpenSpec.
- [x] 1.2 Design Manual IR Lab, AC/Extended Remotes, Local AI Assistant, and Settings/Model Manager screens in FigCraft (`design/sprint-03-ir-lab-ai.figcraft`) and verify exports.

## 2. Rust Multi-Protocol & AC State Engine

- [x] 2.1 Add golden tests and Rust encoders for Samsung32, Sony SIRC (12/15/20), RC5, RC6, JVC, LG AC (28-bit checksum), and Coolix AC (24-bit byte+inv).
- [x] 2.2 Expand Flipper v1 parser for multi-protocol files and export `nativeEncodeManualSignal` + `nativeEncodeAcState` in `ir-jni` with `catch_unwind`.

## 3. Core Android Modules & Room v2

- [x] 3.1 Extend `core:model` (`RemoteTimeouts`, AC state, Manual Lab protocols, custom profile, receipt, model metadata) and `NativeBridge`.
- [x] 3.2 Expand `core:remote` (disjoint carrier range filter, SAF profile JSON codec, USB receiver gate, verified CC0-1.0 Flipper-IRDB multi-category starter assets).
- [x] 3.3 Upgrade `core:database` to Room v2 with `Migration(1, 2)` and schema export/migration tests.
- [x] 3.4 Implement `:core:ai` (`SafModelManager`, `LiteRtAiEngine`, `RemoteToolExecutor`) and `:core:speech` (`AndroidSpeechRecognizerAdapter` ID/EN) with unit tests.

## 4. Feature UI, Permissions, R8 & DevSecOps CI

- [x] 4.1 Build Manual IR Lab (Easy & Advanced + encoded waveform preview + external receiver honest gate) and 15-category / AC full-state / Favorites / Rename / Room UI in `:feature:devices` & `:feature:remote`.
- [x] 4.2 Build `:feature:assistant` (contextual `RECORD_AUDIO` push-to-talk ID/EN, HF disclosure, SAF model picker, receipts) and `:feature:settings` (Model Manager, History, SAF Backup, Theme/Language, Hardware, About GPL-3.0-or-later).
- [x] 4.3 Wire 4-tab navigation in `:app`, enable R8 release shrinking (`proguard-rules.pro`), add pinned GitHub Actions CI, and write professional `README.md`.

## 5. End-to-End Verification & Sprint Evidence

- [x] 5.1 Run Rust (`fmt`, `test`, `clippy`), Gradle unit tests, `lintDebug`, `:app:assembleRelease` (R8), `connectedDebugAndroidTest` (Migration + UI flows), OSV scan, and capture emulator screenshots.
- [x] 5.2 Record physical hardware / real `.litertlm` / GitHub Release gate status honestly in `output/sprint-03/` deliverables.
