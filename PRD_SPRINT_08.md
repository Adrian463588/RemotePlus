# RemotePlus — PRD Sprint 08
## Functional Recovery, Clean Crayon UX & Local Assistant Reliability
**Status:** Proposed | **Date:** 1 December 2026 | **Owner:** Product/Engineering | **Baseline:** README v0.7.0 / Sprint 07 | **Output:** `output/sprint-08/`

## 1. Executive summary
Restore trust in daily device control. Make remote interactions as intuitive as Mi Remote while retaining original Clean Crayon identity. Deliver actual LG Eco/Energy Saving control for the user's compatible AC, reliable local bilingual assistant commands and real automation scheduling. Do not treat a successful build, simulated transport or attractive UI as appliance verification.

Inputs: README.md, design.md, SECURITY.md, PRD.md, PRD_NEXT_SPRINT2.md, PRD_SPRINT_03.md, PRD_SPRINT_04.md and respective prompts, two user screenshots. README records physical external appliance and actual local inference as BLOCKED; check current repository evidence before work. Sprint 08 is proposed based on latest documented Sprint 07, not a claim of previous acceptance. Keep GPL-3.0-or-later as current README license; do not revert to older noncommercial proposal. Existing stack Kotlin/Compose Material 3, Rust/JNI, Room, local LiteRT-LM, optional loopback, offline-first, five tabs Home/Energy/Smart/AI/Settings. No backend or replacement project.

## 2. Business needs and scope
Primary persona: household user familiar with Mi Remote, Indonesian or English, controlling saved AC and smart lights without technical knowledge. Jobs: turn AC on, set temperature, enable energy saving, ask assistant to control device, schedule light at a specific time, inspect/cancel automation. Secondary persona: advanced user diagnosing device compatibility in Settings.

In scope: remote layout across categories, LG model-specific Eco, assistant UI and inference, typed/voice command dispatch, scheduler integration, error recovery, accessibility, actual hardware regression. Out of scope: universal compatibility promises, cloud inference, new model training, proprietary Mi Remote database extraction, full protocol rewrite, new tabs, unrelated catalog expansion. Keep existing energy/IoT/manual lab/security features.

## 3. Requirements and acceptance traceability
| ID | Priority | Requirement / measurable acceptance | Owner role |
|---|---|---|---|
| S08-01 | P0 | Baseline screenshots and reproduction for both reported defects; record actual app build, AC model/remote part number, selected profile, LiteRT version/backend/context; isolate cause with failing tests | QA/BA |
| S08-02 | P0 | AC main controls power, +/- temperature, mode, fan, swing and supported Eco accessible without scrolling at reference portrait/default font; other devices capability-based; no technical banners | UX/Android |
| S08-03 | P0 | More controls sheet uses coherent grid/rows, no oversized pills or N/A clutter; reachable/dismissible with Back, gesture, TalkBack, large fonts | UX/Android |
| S08-04 | P0 | Exact LG model/profile mapping for Eco/Energy Saving/Energy Control; valid frame/sequence, physical ON/OFF or model-defined level changes observed; persistence and later commands tested | Rust/QA |
| S08-05 | P0 | AI chat redesigned with localized title, compact language selector ID/EN, anchored composer, keyboard safe insets, scroll, concise action receipts; no runtime jargon | UX/Android |
| S08-06 | P0 | Fix 2951 >= 2048 overflow; actual tokenizer/template budget, bounded history/tool definitions and response reservation; fresh and long chats succeed, oversized input handled without losing current intent | AI engineer |
| S08-07 | P0 | 'nyalakan ac lg' and English equivalent resolve saved target, execute once through shared policy/dispatcher, render actual result; deterministic fast path for clear requests and LLM for flexible language | AI/Android |
| S08-08 | P0 | 'nyalakan lampu jam 7 malam' resolves target/time, previews schedule, persists after approval, registers actual execution, visible in Smart; edit/cancel and reboot reconciliation tested | Automation/QA |
| S08-09 | P0 | No sends for ambiguous device, invalid parameters, lock, unsupported action, cancelled confirmation or malformed tool payload; no auto retry of uncertain write; Regenerate never repeats physical effect | Security/QA |
| S08-10 | P0 | Preserve SAF, model import, offline STT, local IoT readback, energy, child lock, existing IR profiles and signed minified APK behavior; no destructive migrations | Engineering/QA |
| S08-11 | P1 | Consistent tactile feedback, restrained crayon accents, natural Indonesian/English, full state coverage; usability walkthrough and before/after evidence | UX/QA |

## 4. UX specification
Reuse core:designsystem, RemoteTopBar, typography, existing palette: paper #FAF7EF, ink #252A28, action #285C46, sage #DCE9DA; dark #1C211F/#272E29/#F4F0E7/#A9D4B7. Sketch original appliance art only; crisp controls, no random texture on text, gradients/glass or nested cards. 4dp grid, padding 16dp, spacing 8/12/16/24dp, body 14–16sp, labels 12–14sp, title 22–24sp, temperature 56–72sp, icons 20–24dp, visual controls 40–48dp with nonoverlapping hit targets >=48dp. Normal text contrast >=4.5:1, meaningful non-text >=3:1. Adapt to 200% font rather than rigid height. Motion 120–220ms, respect reduced motion, optional haptics; feedback tied to actual state, not simulated typing or success.

Illustrative AC layout (not final screenshot):
```
‹  AC LG · Kamar                ☆  ⋮
             [AC sketch]
                19°C
             Dingin · Auto
         [ − ]   [⏻]   [ + ]
         [Mode]  [Kipas] [Ayun]
         [Hemat energi] [Lainnya]
             Sinyal terkirim
```
More controls: equal-width cells for supported horizontal swing, turbo, display, timer/sleep/quiet if verified; explicit on/off only if genuinely discrete. No fake toggle state. Eco cycles/levels shown only where documented. If feature unknown for saved profile, give contextual “Coba profil remote lain” via device settings; do not silently hide a feature known to work on user hardware. Remove protocol/checksum/frequency block from daily UI; keep in Settings > Diagnostics or explicit Advanced. Preserve desired setpoint vs actual measurement distinction with brief contextual status.

Assistant layout:
```
Asisten                 Indonesia ▾  ⋮
Siap
[conversation, clear hierarchy]
Anda: Nyalakan AC LG
Asisten: Sinyal untuk menyalakan AC LG
sudah dikirim. [Buka remote]
[Mic] [Ketik perintah…          ] [Send]
Home    Energy    Smart    AI    Settings
```
Use compact single language menu or ID/EN segmented control in header, not large bottom buttons; persist preference, separate UI locale/STT language if existing. Model filename, token count, stack trace, raw JSON, tool names, IR disclaimers wall go to diagnostics. Keep concise result honesty, error and consent information. No keyboard auto-open on navigation. One inset owner; composer stays above IME, conversation scrolls to latest only when user near bottom. New chat/clear/model management in overflow; retry after inference error only when no uncertain device effect. Loading/cancel/send/empty/missing model/ambiguous/offline states. Use localized string resources, TalkBack labels and state descriptions.

Copy examples: `Desired · IR state unverified` → `Pengaturan terakhir`; `Protocol & Checksum` → Diagnostics only; `Eco Mode (N/A)` → contextual capability recovery; raw inference error → `Asisten belum bisa menjawab. Coba lagi.` with technical detail accessible in diagnostics. IR send receipt: `Sinyal untuk menyalakan AC LG sudah dikirim.` IoT readback: `Lampu kamar sudah menyala.` Schedule persisted/registered: `Jadwal dibuat: lampu kamar, 19.00 WIB.` No unsupported claims.

## 5. LG Eco implementation design
1. Reproduce on saved profile and identify indoor unit model and original remote part number, operating mode and supported Eco semantics. User's Mi Remote success is evidence of desired functionality, not proof of a particular frame. Compare documented LG Energy Control vs Energy Saving cooling and LG/LG2 model variants.
2. Inspect catalog entries, capability resolver, existing Rust codec, JNI ABI and AcRemoteScreen/ViewModel, dispatcher. Determine whether command is full-state, discrete special frame, toggle or multi-level sequence. Use official manual and licensed upstream fixtures; if not documented, capture user-owned original remote using compatible external IR receiver; phone transmitter alone cannot learn. No brute force, invented codes or proprietary database extraction.
3. Add model-specific capability and command encoding in existing Rust engine; preserve carrier/timing/checksum rules and state semantics. Reuse native bridge; version compatibility and migration only if necessary. Record source/commit/license. Golden vectors for supported LG variants, invalid input, checksum, repeat, no capability leakage to unrelated brands. Verify with actual transmitter and AC response, not only JNI success.
4. Verify Eco on/off or level sequence, temperature/fan/mode changes after Eco, power cycle and original remote use. If later state frames cancel Eco, define correct model-specific behavior; never silently resend extra frames unless protocol requires. Toggle unknown state requires clear action/confirmation; no invented active status. If exact command cannot be confirmed, block this P0 rather than enable dummy control. Preserve saved device alias/room when switching compatible profiles.

## 6. Event-driven architecture and assistant execution
Use existing Clean MVVM and UDF; event-driven internally (typed UI intents, coroutine/Flow, durable state), no external event bus or microservices. Reuse actual contracts after inspection.
```mermaid
flowchart TD
 U[Compose UI or final STT] --> V[ViewModel intent]
 V --> R[Deterministic router or local LLM]
 R --> X[Typed command and device resolution]
 X --> P[Capability and policy validation]
 P --> D[Existing shared dispatcher]
 D --> I[Rust JNI IR]
 D --> L[Authenticated LAN adapter]
 P --> A[Automation proposal approval]
 A --> S[Existing scheduler and Room]
 S --> D
 I --> E[Execution receipt]
 L --> E
 E --> V
```
Use StateFlow immutable UI state and lifecycle-aware collection, stable request ID, per-device serialized bounded dispatch, cancellation and persisted outcomes where needed. UI never calls JNI/network directly. Model cannot choose raw IR pulses, arbitrary endpoints or unlock bypass. Inspect RemoteToolExecutor, IrDispatcher, UniversalDeviceDispatcher and model lifecycle; one writer per shared contract. Use existing typed result semantics SENT_UNVERIFIED, CONFIRMED, ACKNOWLEDGED, UNKNOWN_OUTCOME, FAILED, LOCKED, UNSUPPORTED; map to human copy. Separate response generation from side effect; deterministic receipt must render even if LLM follow-up fails. Do not retry physical write on recomposition, rotation, cancellation, timeout or regenerate. Regenerate is text-only; explicit new action gets new request ID.

### Context management
- Reproduce exact 2951 >= 2048 using installed LiteRT-LM SDK and actual .litertlm file. Distinguish engine context limit, model supported limit, input limit, output cap and memory budget; inspect actual chat template overhead. Record cold/warm RAM, latency and backend. Never assume model advertised window equals usable Android context.
- Budget system + serialized tools + selected devices + bounded history + current user input + tool result/follow-up + output reservation + margin below effective limits. Count with runtime/tokenizer when available; otherwise conservative estimates validated on actual model, shrink and retry inference only before any side effect. Example provisional 2048 context: system/template 350, tools 350, devices 150, history 350, user 150, result 200, output 300, margin 148; allocations are ceilings to tune, not guaranteed runtime counts. Use compact intent-specific tools, not all 31 definitions or entire catalog. Query Room for top matching saved device candidates, clarify ambiguity instead of arbitrary first match. Trim/summarize older messages; preserve current input and unresolved confirmation; never truncate JSON mid-schema.
- Prefer deterministic bilingual parsing for unambiguous common commands including aliases, capitalization, mixed ID/EN, explicit temperature, power and Eco; no hardcoded one-off response for LG. LLM handles natural language variations and complex requests; constrain structured output where supported and validate schema independently. Verify actual model/tool support; use installed SDK automaticToolCalling=false or equivalent controlled execution where feasible. Do not blindly upgrade. If context increase justified, benchmark supported 4096/8192 only where actual memory/model permits. Model absent: manual controls remain available; disclose any deterministic-only command mode.
- Handle overflow, cancellation, unload, OOM, malformed output, missing model and no match separately. No cloud fallback. Store only necessary local chat/history, redact secrets and raw device credentials, clear chat independently of persisted automation or device state.

### Automation contract
Parse target/action/time/date/repeat/timezone. “jam 7” without morning/evening or otherwise ambiguous → clarify; “jam 7 malam” → 19:00 local zone, show actual date and one-off/repeat, clarify if past/uncertain. Preview device, action, local date/time, repeat, execution owner and timing limitations. Persist only after user approval (existing security policy). Use existing editor/repository/scheduler; no parallel AI scheduler. Store stable rule ID and execution ID, reconcile registration failure, handle duplicate request, reboot/timezone change, permissions, disable/edit/delete and missed run policy. Prefer device-native, then configured local gateway, then Android AlarmManager/WorkManager as appropriate. WorkManager not exact clock scheduler; exact alarm permission only when justified and granted. Phone off/force stop/LAN disconnect may prevent execution; IR needs line of sight. At due time revalidate lock/capabilities and actual availability. Schedule creation ≠ appliance execution; verify history and physical outcome separately. Default skip stale ON; no hidden risky commands or AI lock bypass.

## 7. Acceptance scenarios (Given / When / Then)
| TC | Given / When | Then |
|---|---|---|
| 01 | Matched LG AC with Eco; tap Eco | Correct model-specific frame sent once; actual appliance response observed; truthful receipt |
| 02 | Eco enabled; adjust temp/fan/power | Correct documented persistence or reset; no false state |
| 03 | Other LG variant/unsupported profile | No invalid frame; contextual compatible-profile recovery |
| 04 | AC at 360/412dp default; open More | Main controls visible; sheet reachable, balanced, no debug copy |
| 05 | Font 200%, ID/EN, light/dark, keyboard, rotation | No clipped critical content, focus or inset failures |
| 06 | Loaded model, saved unique LG AC; type 'nyalakan ac lg' | Actual send once; user-readable receipt; no overflow |
| 07 | Long chat + 31-tool baseline + many saved devices | Budget stays within effective limits; actual model answers flexible request; no forced loss of latest intent |
| 08 | Two LG ACs or unknown alias | Clarification; zero sends until selection |
| 09 | Power toggle only / unknown state | Explicit toggle confirmation, no claim of ON |
| 10 | AI result malformed/locked/out-of-range | Reject; zero hardware calls |
| 11 | Send succeeds, follow-up inference fails; regenerate/rotate | Same receipt retained; no repeat send |
| 12 | Smart lamp saved; request 'nyalakan lampu jam 7 malam' | Preview with date/time zone; approval persists one rule; visible in Smart |
| 13 | Trigger due on authorized real lamp | Actual dispatch/readback; execution history; cancel prevents future trigger |
| 14 | Schedule rejected/permission denied/reboot/force stop/time change | Honest state; reconcile or explicit limitation; no stale unintended ON |
| 15 | WAN off, LAN on; local model and IR available | Actual offline commands and local IoT control; no internet fallback |
| 16 | Signed minified release with existing user data | JNI, model, SAF, STT, automation, energy and locks regressions pass |

## 8. Quality and verification
Proposed targets: >=95% intent + target + arguments accuracy on >=100 labeled ID/EN utterances, including mixed language/negative/ambiguous; separately report deterministic and actual LLM paths, zero unintended dispatches on negative cases; 0 context overflow for normal benchmark set; no P0 accessibility defects; warm manual tap-to-dispatch p95 <150ms (excluding frame duration), warm simple intent <=5s target (report cold/warm TTFT, p50/p95, RAM/thermal, no guarantee). Compare same device/config baseline. At least 3 representative user tasks (power, Eco, schedule) with target 100% completion in small available usability sample; report sample size or expert walkthrough, not invented metrics. Test physical POCO X7 Pro Android 16, actual LG AC, actual smart lamp and imported Gemma model. Emulators/fakes only for automated checks; separate actual physical response. Test 320/360/412dp, landscape, 100/130/200% font, dark/light, gesture/3-button, TalkBack, IME, process recreation. Use existing Gradle wrapper, Rust fmt/clippy/test, Compose semantics, accessibility checks, ADB logcat/screenshots, Maestro optional; inspect actual tasks. Test signed R8 release, 16KB native alignment, secret/dependency/license scans, Room migration, no new permissions without justification. No model weights, credentials, raw private logs in Git.

## 9. Delivery plan and management
Suggested sequence, not a calendar commitment: W1 audit/reproduction and OpenSpec delta; W2 remote UX + LG capability (parallel only separate ownership); W3 context/router and assistant UI; W4 automation end-to-end; W5 integration/physical/release gate. Dependencies: model/remote identification and trusted fixtures before Eco implementation; runtime budget and policy contract before assistant write actions; scheduler registration before claiming schedule saved. Android lead owns shared contracts, Rust lead owns codec, AI lead owns inference/router, UX owns tokens/copy, QA independently verifies, PM/BA controls scope/acceptance. Solo agent may perform roles sequentially, no fictitious independent reviewers. P0 changes require traceability; P1 deferral documented and approved. Risks: wrong IR variant, context/RAM limit, unavailable hardware, Android scheduler restrictions, duplicate sends, migration regressions, skill supply-chain risks. Mitigate with capture/golden vectors, measured budgets, explicit BLOCKED gates, policy checks, backups and reviewed pinned dependencies.

## 10. Spec-driven workflow and skills
Canonical OpenSpec existing change structure: proposal/design/spec delta/tasks; validate with installed CLI, map S08 IDs to scenarios and code/tests. Superpowers systematic debugging, writing-plans, TDD, review, verification-before-completion. Spec Kit principles specify→clarify→plan→tasks→implement→analyze without creating duplicate spec tree. Apply only installed/reviewed skills; inspect SKILL.md and pin source/revision, no untrusted scripts or automatic global installs. Use native Compose instead of copying web CSS.

Leaderboard snapshot consulted 1 Dec 2026 (popularity, not quality benchmark): https://www.skillleaderboard.com/ lists Superpowers #2, Andrej Karpathy skills #3, Ponytail #5, UI/UX Pro Max #6, gstack #8, Taste #10, Impeccable #12, Unslop #48. Rankings can change and are not independent proof of quality. Select minimal core: UI/UX Pro Max (hierarchy/tokens), Unslop (critique and remove generic clutter), Superpowers TDD/systematic debugging (test skill), OpenSpec, Spec Kit. Optional Ponytail/Karpathy (small changes), Taste/Impeccable (only if extra critique needed), gstack QA or existing test skill (only if compatible), Context7/ADB existing integrations. Verify exact names and availability; if unavailable use manual review/test equivalents and report.

## 11. Definition of done and evidence
- [ ] Current repository and prior BLOCKED gates audited; scope mapped and spec validated.
- [ ] Actual LG model/profile and licensed command evidence recorded; physical Eco on/off or levels verified.
- [ ] Clean remote and bottom sheet across categories; no routine technical jargon; diagnostics preserved.
- [ ] Chat UI and language/IME/accessibility matrix verified.
- [ ] Actual Gemma inference overflow fixed; real LLM and deterministic benchmark results attached separately.
- [ ] Actual AI AC command and scheduled smart lamp execution observed; ID/EN/STT regression.
- [ ] No duplicate sends, false receipts, lock bypass, or approval bypass.
- [ ] Existing IR/IoT/energy/SAF/Room features and signed minified release verified.
- [ ] Security/license/16KB alignment and reviewed diff; no unrelated changes.
- [ ] Update canonical specs, design.md, README, MANUAL_GUIDE.md and output/sprint-08/{summary.md,checklist.md,test-results.md,screen-coverage.md,device-compatibility.md,AI_BENCHMARK.md,evidence/}. Record commands/exit codes, device/model/OS, before/after screenshots, test IDs, PASS/FAIL/BLOCKED/NOT RUN/N/A. No fake PASS, no archive or release until P0 gates met. Commit/push/merge/release only within explicit authorization and repo policy.

## 12. References (consulted or implementation references)
- LG official Energy Saving guidance: https://www.lg.com/ph/support/product-support/troubleshoot/help-library/cs-CT32012443-20153301918376/ ; remote controls: https://www.lg.com/za/support/product-support/troubleshoot/help-library/cs-CT52008953-20154832401594/
- LG/LG2 protocol and fixtures: https://github.com/crankyoldgit/IRremoteESP8266/blob/master/SupportedProtocols.md ; https://github.com/crankyoldgit/IRremoteESP8266/blob/master/src/ir_LG.cpp ; https://github.com/crankyoldgit/IRremoteESP8266/blob/master/test/ir_LG_test.cpp (reference only; check license and exact model, does not establish Eco support).
- LiteRT-LM Kotlin: https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md ; https://github.com/google-ai-edge/LiteRT-LM/blob/main/kotlin/java/com/google/ai/edge/litertlm/Config.kt ; https://developers.google.com/edge/litert-lm/android
- Android: https://developer.android.com/develop/ui/compose/accessibility/api-defaults ; https://developer.android.com/develop/ui/compose/accessibility/testing ; https://developer.android.com/reference/android/app/AlarmManager.html ; https://developer.android.com/topic/architecture/ui-layer/events
- SDD: https://github.com/Fission-AI/OpenSpec ; https://github.com/github/spec-kit ; https://github.com/obra/superpowers
- Skills: https://www.skillleaderboard.com/ ; https://www.skills.sh/nextlevelbuilder/ui-ux-pro-max-skill/ui-ux-pro-max ; https://github.com/heydamir/unslop ; https://github.com/DietrichGebert/ponytail ; https://github.com/multica-ai/andrej-karpathy-skills ; https://github.com/pbakaus/impeccable ; https://github.com/Leonxlnx/taste-skill
