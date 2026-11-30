## Why

RemotePlus currently covers hardware probing (Sprint 01) and bounded NEC/NECext TV pairing and transmission (Sprint 02). Users also need:
1. Full universal remote support across all PRD device categories (especially AC full-state encoding with checksums, Fan, Projector, STB, DVD/Blu-ray, AVR, Soundbar, HDMI Switch, Camera, Smart Box, Lighting, Air Purifier, Heater, and Custom remotes), plus durable command receipts, favorites, rename, and room grouping.
2. **Manual IR Lab & Calibration** (Easy guided discovery and Advanced frequency/protocol/raw waveform testing + custom profile export/import) for legacy or unlisted appliances when offline catalog entries are unavailable, while respecting Android IR hardware limits (no false LED optical wavelength control/measurement).
3. Offline-first **Local AI Agent** (`Gemma 4 E2B IT` via `litertlm-android`, SAF model import, allowlisted tool execution over shared `IrDispatcher`) and **bilingual Indonesian/English push-to-talk Speech-to-Text**.
4. **Contextual Native Android Permissions**, **R8/DevSecOps hardening**, **GPL-3.0-or-later licensing**, and release/CI/documentation readiness.

Note: Sprint 02 physical TV observation and any Sprint 03 physical IR / real `.litertlm` model execution / public GitHub release remain gated on hardware, user-imported model files, signing credentials, and explicit publication authorization.

## What Changes

- Expand `native/ir-core` and `native/ir-jni` with golden-tested encoders and bounded Flipper `.ir` decoding for `Samsung32`, `Sony SIRC` (12/15/20), `RC5`, `RC6`, `JVC`, plus full-state AC encoders with checksums (`LG AC 28-bit` nibble checksum, `Coolix AC 24-bit` byte inversion) and manual JNI entry points (`nativeEncodeManualSignal`, `nativeEncodeAcState`).
- Bundle SHA-256 verified `CC0-1.0` starter profiles from `Lucaslhm/Flipper-IRDB` across PRD categories, add Room v2 migration (`Migration(1, 2)`) for favorites/rooms/custom profiles/desired AC states/command receipts/model metadata, and SAF JSON profile import/export + backup/restore.
- Implement **Manual IR Lab** (Easy & Advanced modes, disjoint Android carrier range filter, encoded waveform preview in µs, bounded 20-test / >=1s cooldown Easy session, honest external USB IR receiver gating).
- Add `:core:ai` (`SafModelManager`, `LiteRtAiEngine`, `RemoteToolExecutor` wired to shared `IrDispatcher`), `:core:speech` (`AndroidSpeechRecognizerAdapter` ID/EN), `:feature:assistant`, and `:feature:settings`.
- Enforce contextual native permissions (`RECORD_AUDIO`, SAF pickers, optional USB/BT triggers on action only; no startup prompts or forced Settings redirects).
- Enable release R8 shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`), add GPL-3.0-or-later `LICENSE`, `THIRD_PARTY_NOTICES.md`, `SECURITY.md`, GitHub Actions DevSecOps CI, `README.md`, and `output/sprint-03/` verification evidence.

## Capabilities

### New Capabilities

- `ir-lab`
- `universal-ac-and-remotes`
- `local-ai-and-speech`
- `permissions-security-release`

## Impact

Implements `IR-01`..`IR-06`, `UX-01`, `SEC-01`, `SEC-02`, `REL-01` (local prep), `DOC-01` from `PRD_NEXT_SPRINT2.md` alongside PRD `FR03`–`FR14` (excluding cloud-only / unverified third-party USB adapter drivers). Replaces PolyForm recommendation with `GPL-3.0-or-later` per explicit user directive.
