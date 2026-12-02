## 1. Specification & Design Prototype (`S08-01`)
- [x] 1.1 Validate Sprint 08 OpenSpec change strictly (`npx @fission-ai/openspec validate --all --strict`).
- [x] 1.2 Capture before-change baseline screenshots (`01-baseline-home.png`, `02-baseline-ac-remote.png`, `03-baseline-ac-more-sheet.png`, `04-baseline-assistant-overflow.png`) on live POCO X7 Pro (`192.168.0.2:45403`).
- [x] 1.3 Prototype Sprint 08 Clean Crayon wireframes (`design/sprint-08-clean-crayon.figcraft` + `design/exports/sprint-08-overview.png`) via FigCraft CLI.

## 2. Workstream A — Rust + Kotlin LG AC Eco & Variant Recovery (`S08-04`, `BUG-802`)
- [x] 2.1 Add failing Rust unit tests for `LG_28BIT` / `LG2_DUAL_28BIT` `Eco` (`0x88C7D00` 80%, `0x88C7E01` 60%, `0x88C8004` 40%, `0x88C7F02` OFF), `Quiet` (`0x88CA60C`/`0x88CA70D`), `LG_ESAVER_28BIT` (`0x8810045`), power-off guard, and brand isolation.
- [x] 2.2 Implement `encode_lg_request` Eco/Quiet encoding and `LgEsaver28` variant in `native/ir-core/src/ac_protocols.rs`, preserving JNI `ABI v1` (`flags` bits 8..9 for Eco level).
- [x] 2.3 Update `AcProtocol` capabilities (`LG_28BIT`, `LG2_DUAL_28BIT`, `LG_ESAVER_28BIT`), `UniversalDeviceCatalog` (`20` AC engines), `AcRemoteViewModel` (`setEcoLevel`, state transitions, in-place compatible profile switcher preserving name/room), and Kotlin unit tests.
- [x] 2.4 Build Rust JNI (`arm64-v8a`, `x86_64`) and verify `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, and `cargo test --workspace --locked` (`22 + 3 = 25 passed`).

## 3. Workstream B — Clean Crayon Remote & Diagnostics Redesign (`S08-02`, `S08-03`, `S08-11`, `BUG-801/803/804/809`)
- [x] 3.1 Redesign `AcRemoteScreen` above-the-fold layout (`[ - ] [Power] [ + ]`, `[Mode] [Fan] [Swing]`, `[Eco] [More]`), remove duplicate chips and protocol/unverified jargon.
- [x] 3.2 Redesign `More AC Controls` bottom sheet with balanced 2-column grid of supported controls + Energy Control level chips (`80% / 60% / 40% / Off`) + contextual `"Try another remote profile"` trigger, removing `Protocol & Checksum` box.
- [x] 3.3 Clean technical protocol/IP jargon from `TvRemoteScreen` and `UniversalIotControlScreen`; add latest signal/model/token diagnostics rows to `ToolsSettingsScreen -> Hardware & Native Engine Diagnostics`.
- [x] 3.4 Complete English and Indonesian (`values` / `values-in`) strings, TalkBack semantics, reduced motion support, and Compose preview coverage.

## 4. Workstream C — Token Budget Fix, Hybrid Router, Scheduler & Assistant UI (`S08-05..S08-09`, `BUG-805/806/807/808`)
- [x] 4.1 Add failing tests reproducing tool-schema overflow estimation, bilingual router (`nyalakan ac lg`, `nyalakan lampu jam 7 malam`), ambiguity (`jam 7`, multiple devices), child lock block, and non-re-dispatch on `Regenerate`.
- [x] 4.2 Implement bucket-scoped `toolSchemasForBucket` (`AssistantIntentBucket`) and `AssistantContextBudget` in `RemoteToolExecutor` / `LiteRtAiEngine`, bounding instructions, history window, `4096 -> 2048` engine context, and pre-dispatch overflow retry.
- [x] 4.3 Implement `AssistantIntentRouter` (deterministic bilingual parser + smart schedule date/time/timezone, `ONCE:YYYY-MM-DD`, & AM/PM ambiguity resolution) + turn idempotency and text-only `Regenerate` in `AssistantViewModel`.
- [x] 4.4 Redesign `AssistantScreen` (`Asisten` + `ID|EN` header selector, Clean Crayon grounded cards & `Buat jadwal` preview card, anchored IME composer, human error messaging with diagnostics persistence).

## 5. Verification, Physical Testing, Benchmarks & Docs (`S08-10`)
- [x] 5.1 Run full Rust + JVM unit suites + module `lintDebug` + `lintVitalRelease` + `:app:assembleRelease` (`zipalign -c -P 16 4` & `16 KB` ELF `align 2**14` verified) + `:core:database` (`10/10`) & `:core:iot` (`1/1`) on POCO X7 Pro.
- [ ] 5.2 Deterministic `108`-utterance bilingual router & token-budget evaluation (`BilingualEvaluationSuiteTest`) verified PASS; live `gemma-4-E2B-it.litertlm` inference latency/TTFT on physical POCO X7 Pro `BLOCKED` (screen lock/device offline before interactive run).
- [ ] 5.3 Debug APK (`v0.8.0`, code `8`) installed cleanly on POCO X7 Pro; full `:app:connectedDebugAndroidTest` UI suite (compiled after fixing 4 Compose UI test selectors/locale wrappers), post-fix `after/` screenshots, and physical LG AC / smart lamp response remain `BLOCKED` by phone keyguard/unavailability of bench appliances.
- [x] 5.4 Update `design.md`, `README.md`, and complete `output/sprint-08/{summary.md,checklist.md,test-results.md,screen-coverage.md,device-compatibility.md,AI_BENCHMARK.md}` honestly.
