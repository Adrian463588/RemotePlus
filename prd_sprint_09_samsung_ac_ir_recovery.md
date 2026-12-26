# RemotePlus — PRD Sprint 09
## Samsung AC Infrared Protocol Recovery, Verification Harness & Reliability
**Status:** Proposed | **Date:** 26 December 2026 | **Owner:** Product/Engineering | **Baseline:** Sprint 08 / Current `HEAD` | **Output:** `output/sprint-09/`

## 1. Executive summary
Restore reliable infrared (IR) power and climate control for Samsung split air conditioners—specifically resolving the P0 defect where **none of the existing Samsung AC profiles in RemotePlus can power ON the user's bedroom Samsung split AC** (reference hardware photo attached: wall-mounted white Samsung split unit with right-side dark LED display panel).

Do not treat a green Rust/Gradle build, a successful `ConsumerIrManager.transmit()` return value, or a UI receipt as proof of appliance control. Every Samsung AC protocol fix must be grounded in verified protocol specifications, deterministic golden-vector tests, JNI timing integrity checks, and observed physical appliance response (audible beep, louver actuation, and indoor LED state change) on the target POCO X7 Pro IR blaster.

Inputs: `AGENTS.md`, `PRD.md`, `architecture.md`, `design.md`, `SECURITY.md`, `README.md`, Sprint 02–08 PRDs/prompts, canonical OpenSpec artifacts, and the user's bedroom Samsung AC photo. Preserve the existing stack (Kotlin/Compose Material 3, Rust `ir-core` + JNI `nativebridge`, Clean MVVM + UDF, `core:remote` shared dispatcher, Room, offline-first Gemma/STT, GPL-3.0-or-later). No backend, cloud fallback, proprietary database extraction, duplicate project, or architectural rewrite.

## 2. Problem statement and technical hypotheses
**Observed defect:** Attempting every available Samsung AC profile in RemotePlus fails to power ON the user's bedroom Samsung split AC via the phone's built-in IR emitter.

**Primary root-cause hypotheses to investigate systematically (do not assume before inspecting code and hardware):**
1. **Missing 21-byte (3-section) extended Power ON/OFF frame:** Classic Samsung split ACs (`SAMSUNG_AC` in `IRremoteESP8266`) use 14-byte (2-section, 112-bit) frames for routine state changes (temperature, mode, fan) but **strictly require a 21-byte (3-section, 168-bit) extended frame** (`sendExtended`) to execute Power ON/OFF. Sending a 14-byte frame for power commands is silently ignored by most Samsung indoor units.
2. **Timing, header, or inter-section gap drift:** Incorrect leader mark/space, inter-section gap durations, LSB-first bit ordering, or 38 kHz carrier configuration in Rust `ir-core` or during JNI microsecond-array marshalling.
3. **Checksum or byte-mapping defect:** Incorrect per-section 7-byte checksum (inverted count of `1` bits in Samsung AC sections) or wrong power/quiet/mode nibble flags.
4. **Catalog, profile routing, or dispatcher mismatch:** Samsung AC profiles mapped to the wrong codec variant, missing power-state transition flag (e.g., `power_toggle` vs `extended_power_on`), or `ConsumerIrManager` pattern length/duration truncation on Android 16 (POCO X7 Pro).
5. **Hardware/emitter or variant mismatch:** Uncovered Samsung AC sub-variant (e.g., older/OEM Samsung split protocol) or IR emitter regression in `IrDispatcher` / `Manual IR Lab`.

## 3. Scope
**In scope:**
- End-to-end audit of Samsung AC IR encoding in Rust (`ir-core`), JNI bridge (`nativebridge`), profile catalog, capability resolver, `IrDispatcher` / `UniversalDeviceDispatcher`, `AcRemoteViewModel`, and `Manual IR Lab`.
- Root-cause reproduction with failing unit/golden-vector tests before any production code change.
- Implementation of verified Samsung AC protocol support (including 21-byte extended Power ON/OFF and 14-byte state frames, plus any verified model-specific Samsung variants) with strict SOLID/DRY reuse of existing codecs and dispatcher contracts.
- Guided Samsung AC profile matching / diagnostic recovery UX (only minimal, targeted updates within existing Clean Crayon design system if needed to let the user test and save the working Samsung profile cleanly).
- Physical ADB verification on POCO X7 Pro against the actual bedroom Samsung AC, plus full regression testing of existing LG/other IR devices, IoT, AI/STT, and signed R8 release APK.

**Out of scope:**
- Unattended IR brute-forcing, invented pulse trains, or proprietary Mi Remote database extraction.
- Rewriting `core:remote` dispatcher, adding new bottom tabs, or introducing third-party cloud/network dependencies.
- Unrelated UI redesigns or catalog expansion beyond verified Samsung AC recovery.

## 4. Requirements and acceptance traceability
| ID | Priority | Requirement / measurable acceptance | Owner role |
|---|---|---|---|
| S09-01 | P0 | Audit current Samsung AC catalog entries, Rust codec, JNI marshalling, and `ConsumerIrManager` dispatch; inspect AC nameplate model / original remote part number if available; isolate exact root cause with failing tests. | Rust/Android/QA |
| S09-02 | P0 | Implement verified Samsung AC encoding in Rust `ir-core` (e.g., exact 21-byte extended Power ON/OFF frame + 14-byte state update frame, per-section checksums, exact mark/space/gap timings, 38 kHz carrier) using licensed upstream references (`IRremoteESP8266`) without code duplication (DRY). | Rust Engineer |
| S09-03 | P0 | Preserve and verify JNI ABI, checked arithmetic, bounded pulse counts, and Android `ConsumerIrManager.transmit()` delivery with zero truncation, zero silent fallback, and strict 38 kHz carrier validation. | Rust/Android |
| S09-04 | P0 | Update Samsung AC profile catalog and capability resolver so Power ON, Power OFF, Temperature (+/-), Mode (Cool/Dry/Fan/Auto/Heat as supported), Fan Speed, and Swing route through the single shared `IrDispatcher` / `UniversalDeviceDispatcher` contract. | Android Engineer |
| S09-05 | P0 | Ensure both IR Pairing Wizard and Manual IR Lab (Easy & Advanced) can test Samsung AC candidates one explicit tap at a time, display encoded waveform accurately, and save the verified working profile without duplicate sends. | Android/UX |
| S09-06 | P0 | Physical hardware verification on POCO X7 Pro aimed at the user's bedroom Samsung AC: Power ON, Power OFF, temperature change, mode change, and fan change all produce observed physical AC response; record evidence honestly. | QA / User |
| S09-07 | P0 | Regression & release gate: existing LG AC (including Eco), TV/other IR devices, Manual IR Lab, local IoT, Gemma/STT voice command ("nyalakan ac samsung" / "turn on Samsung AC"), child lock, and signed minified R8 release APK pass with zero regressions. | QA / DevSecOps |

## 5. Architecture & engineering standards
- **SOLID & DRY:** Keep a single source of truth for Samsung AC frame construction, checksum calculation, and timing constants inside Rust `ir-core`. Do not duplicate protocol logic in Kotlin or across multiple Samsung profile classes. Extend existing traits/sealed contracts rather than modifying unrelated brand codecs (Open/Closed Principle).
- **Clean MVVM & Single Writer:** Compose UI -> ViewModel intent -> shared `UniversalDeviceDispatcher` / `IrDispatcher` -> `nativebridge` (JNI) -> Rust `ir-core` -> `ConsumerIrManager`. UI never invokes JNI or `ConsumerIrManager` directly.
- **No Unverified Claims:** IR results remain `SENT_UNVERIFIED` at the transport layer; physical confirmation is recorded via user confirmation in pairing/lab and in QA evidence artifacts. No automatic retries of uncertain writes.
- **KISS & YAGNI:** Make the smallest, cleanest, well-tested change that solves Samsung AC IR control reliably.

## 6. Acceptance scenarios (Given / When / Then)
| TC | Given / When | Then |
|---|---|---|
| 01 | Bedroom Samsung AC is OFF; user taps Power ON in RemotePlus (matched Samsung profile) | Rust encodes valid 21-byte extended Power ON frame (or verified model-specific frame); `ConsumerIrManager` transmits once at 38 kHz; AC beeps, louver opens, and LED turns ON. |
| 02 | Bedroom Samsung AC is ON; user adjusts Temp (e.g., 24°C -> 22°C), Mode, and Fan | Valid Samsung state frame transmits once; AC physically updates setpoint/mode/fan without accidentally powering OFF. |
| 03 | Bedroom Samsung AC is ON; user taps Power OFF | Valid Power OFF frame transmits once; AC beeps, louver closes, and unit powers OFF. |
| 04 | User runs Add Device > AC > Samsung wizard | Each candidate transmits strictly once on explicit tap; confirmed working profile saves with room/alias and opens directly to AC remote. |
| 05 | User triggers Samsung AC via local AI/STT ("nyalakan ac samsung") | Resolves saved Samsung AC, validates lock/capability policy, dispatches once via shared dispatcher, renders honest receipt (`SENT_UNVERIFIED`). |
| 06 | Invalid carrier frequency, out-of-range temperature, or app lock active | Validation/policy rejects before JNI/IR transmission; zero IR pulses emitted. |
| 07 | Signed minified R8 release APK installed on POCO X7 Pro | JNI symbols, Rust `ir-core` Samsung codec, LG AC regression, and physical Samsung AC Power ON/OFF all pass. |

## 7. Agentic harness & spec-driven workflow
- **Canonical Spec:** Update existing OpenSpec (`proposal`, `design`, `spec delta`, `tasks`) mapped to `S09-01`..`S09-07`. No parallel spec trees.
- **Agentic Verification Harness:** Enforce a strict Red -> Green -> Refactor -> Hardware-Verify loop:
  1. **Reproduce & Trace (Red):** Capture current Samsung AC encoded frames/pulses and compare bit-for-bit and microsecond-for-microsecond against licensed `IRremoteESP8266` golden vectors (`test/ir_Samsung_test.cpp`). Write failing Rust + Kotlin unit tests first.
  2. **Focused Implementation (Green):** Apply minimal, modular SOLID/DRY fixes (Ponytail discipline: small, surgical, reviewable diffs).
  3. **Automated Gate:** Run `cargo fmt --check`, `cargo clippy -- -D warnings`, `cargo test`, Gradle unit/lint/build/connected tests, and R8 release build.
  4. **Physical Hardware Gate:** Deploy via ADB to POCO X7 Pro and verify physical Samsung AC response. If the user is unavailable to test physically or if the exact model requires external IR capture, mark `S09-06` explicitly `BLOCKED` with exact diagnostic instructions—never fabricate a `PASS`.
- **Skills:** Inspect installed skills before use (`SKILL.md`). Use **OpenSpec**, **Superpowers** (`systematic-debugging`, `test-driven-development`, `writing-plans`, `verification-before-completion`, `code-review`), **Ponytail** (disciplined minimal edits), and **Spec Kit** principles. Do not blindly install unreviewed external skills.

## 8. Deliverables and Definition of Done
Output directory: `output/sprint-09/` containing `summary.md`, `checklist.md`, `test-results.md`, `device-compatibility.md`, and `evidence/` (redacted logs, waveform dumps, golden-vector diffs, ADB outputs).
- [ ] Root cause of Samsung AC Power ON failure identified and proven with failing -> passing golden-vector tests.
- [ ] Rust `ir-core` Samsung AC codec (including extended Power ON/OFF vs state frames, checksums, timings) verified with `cargo fmt`, `cargo clippy`, and `cargo test`.
- [ ] JNI bridge, catalog mapping, and `IrDispatcher` / `UniversalDeviceDispatcher` verified with Kotlin unit/instrumentation tests.
- [ ] Physical POCO X7 Pro -> bedroom Samsung AC Power ON/OFF and climate controls verified (or explicitly marked `BLOCKED` if awaiting physical test/capture, with zero fake `PASS`).
- [ ] Zero regressions on LG AC, other IR profiles, Manual IR Lab, IoT, AI/STT, and signed R8 release APK.
- [ ] Clean, minimal SOLID/DRY Git diff reviewed; canonical OpenSpec and `output/sprint-09/` artifacts updated.

## 9. References
- `IRremoteESP8266` Samsung AC protocol & extended 21-byte power frame reference:
  - https://github.com/crankyoldgit/IRremoteESP8266/blob/master/src/ir_Samsung.h
  - https://github.com/crankyoldgit/IRremoteESP8266/blob/master/src/ir_Samsung.cpp
  - https://github.com/crankyoldgit/IRremoteESP8266/blob/master/test/ir_Samsung_test.cpp
- Android `ConsumerIrManager`: https://developer.android.com/reference/android/hardware/ConsumerIrManager
- OpenSpec / Superpowers / Ponytail: existing repository `AGENTS.md` and installed `SKILL.md` definitions.