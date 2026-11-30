# RemotePlus — PRD Sprint 04: UI/UX Refinement & Anti-AI Slop
Status: Proposed | 30 November 2026 | Output: `output/sprint-04/`

## 1. Context and objective
Continue the approved Sprint 03 smart-home extension and revision 01, not the historical Sprint 04 roadmap for model lifecycle in the original PRD. Reconcile numbering in the canonical spec without rewriting history. Read AGENTS.md, PRD.md, architecture.md, design.md, Sprint 02/03 PRDs/prompts and actual evidence. Existing design.md revision 01 defines Home, Energy, Smart, AI, Settings; retain these five tabs. Screenshots show disproportionate buttons, excessive top whitespace, clipped content, text-heavy category chips, technical-first onboarding and inconsistent sketch identity. Root causes require repository/device inspection.

Goal: daily remote control and onboarding as intuitive as Mi Remote and Smart Life, with original Modern Minimalist Hand-Drawn & Crayon Sketch identity. Preserve Kotlin/Compose, Rust IR/JNI, dispatcher, Clean MVVM, Room, local Gemma/STT, offline-first, existing security/permissions/locks, energy, scenes and schedules. No backend, new account, protocol rewrite, new dependency without justification, proprietary assets or unsupported device claims.

## 2. Design contract
Reuse core:designsystem and existing Material 3 components. Keep current light palette (paper #FAF7EF, ink #252A28, action #285C46, sage #DCE9DA) and dark palette (canvas #1C211F, surface #272E29, ink #F4F0E7, accent #A9D4B7); validate actual contrast. Original deterministic crayon vectors only for appliance illustrations, empty states and selective accents; no texture on text, buttons or state indicators. Use consistent stroke weight, restrained colors and one visual language. Avoid gradients, glass, excessive nested cards, full-width pills everywhere, random illustrations and verbose copy.

Proposed tokens: 4dp baseline; spacing 8/12/16/24/32dp; horizontal content padding 16dp; compact top app bar ~56–64dp excluding system insets; body 14–16sp, labels 12–14sp, section 18–20sp, screen title 22–24sp, AC temperature 56–72sp; system Roboto; card radius 12–16dp, hero max 24dp. Standard control visual height 40–48dp, primary 48–56dp, icons 20–24dp with nonoverlapping touch targets >=48x48dp. AC power may be 56–64dp. These are starting tokens, not fixed heights for scaled text. WCAG contrast normal text >=4.5:1, large text and meaningful non-text UI >=3:1 where applicable. Motion 120–220ms, respect reduced motion; optional haptics, no blocking main thread. Use string resources ID/EN, TalkBack semantics and state descriptions.

Use one Scaffold/inset owner per screen, consume padding once; audit safeDrawing, navigationBars, ime and edge-to-edge according to target SDK. No hardcoded status/nav bar heights, oversized spacer, nested vertical scrolling without reason or clipped bottom content. Lazy grids/lists for catalogs. Adaptive columns for width, not device names; compact default two columns when fits, fallback for large font, landscape and wider devices. Restore scroll, selection and drafts when returning; no duplicate navigation destinations. Do not hide controls only to fit screen.

## 3. Functional requirements and acceptance
| ID | Priority | Requirement / acceptance |
|---|---|---|
| S04-01 | P0 | Audit every reachable route, dialog, sheet and state; capture before/after at same device/theme/font scale; identify root causes and severity. |
| S04-02 | P0 | Shared tokens/components, compact top bars, consistent original crayon icons, safe insets; no overlap, truncation of critical content or inaccessible controls at supported configurations. |
| S04-03 | P0 | Home: unified IR/IoT device grid/list, title/home selector, add icon, search and room filters; card tap opens remote/detail, favorite and overflow actions (rename/move/remove); destructive confirmation. No redundant Open/Edit/Remove row. Preserve all existing home/energy/scene functions; replace misleading Add TV device with Add device. |
| S04-04 | P0 | Add Device hub: Infrared and Smart device (Wi-Fi/LAN) as primary choices, manual/advanced/import contextual; category grid with original appliance art; search brands/models offline, popular brands only from actual catalog, alphabetical list, empty search and fallback. |
| S04-05 | P0 | IR wizard: category → brand/model or profile → explicit signal test → yes/no response → next candidate or confirm relevant controls → name/room → save and open. Display actual candidate index/count, preserve progress on back/rotation, prevent duplicate sends/save. Never infer all AC controls from power test. |
| S04-06 | P0 | Manual IR Lab Easy: reachable from Add Device fallback and Settings; friendly guidance, category/optional brand, one candidate per explicit tap, response feedback, cancel/next/save. Hardware info in concise status and expandable details. |
| S04-07 | P0 | Advanced IR Lab: clearly separate protocol, carrier frequency presets/units, address/command/raw timing, waveform and import/export; retain validation, bounds and per-command provenance. Show errors inline and actual supported carrier ranges; no fake measured wavelength. |
| S04-08 | P0 | AC remote: compact top bar, prominent temperature and mode, grouped power, +/- rocker, fan, mode and swing; direction/timer/sleep/more only when existing verified capability. Primary controls visible without scroll on agreed reference portrait at default font scale; scroll safely at larger scales. IR desired/last commanded state distinct from measured/confirmed IoT state. |
| S04-09 | P0 | TV/STB/projector: power/source, D-pad/OK, back/home/menu, volume/channel, mute and numeric pad where supported; fan/audio/lighting/other categories use capability-driven layouts and existing controls, no dummy buttons. Long-press/repeat bounded per existing protocol. |
| S04-10 | P0 | Smart device flow: explicit scan, contextual native permission, progress/cancel, discovered results, select/authenticate/readback/name/room/save; manual IP/key and SAF import as fallback; explain same LAN/initial provisioning when needed. No simulated pairing or cloud fallback. |
| S04-11 | P0 | IoT detail: compact capability-driven controls, online/offline/stale and last seen, relay, lock and device settings; smart plug W/V/A/kWh and schedule only as supported; preserve readback and lock enforcement. |
| S04-12 | P0 | Energy: compact summary, period selector, readable charts/units, cost/tariff, history/export; measured vs estimated vs unavailable explicit. Smart: scenes, automation rules, history, schedule owner and permission/precision limitations. |
| S04-13 | P0 | AI: compact chat, keyboard/insets, transcript, model readiness, approval and actual receipts; manual remote independent of model. Settings: native grouped rows, navigation to IR Lab, tariff, lock, models, backup, theme/language, permissions and notices; preserve actual values. |
| S04-14 | P0 | Every applicable screen supports loading, empty, error, offline, stale, unsupported, permission denied, cancellation and recovery. Accessibility, dark/light and ID/EN verified; navigation back and process recreation tested. |
| S04-15 | P0 | Preserve IR/JNI, LAN auth/readback, energy aggregation/export, scenes/schedules, lock policy, Gemma/STT and R8 release behavior; UI uses existing ViewModels/dispatcher, no direct transport calls. |
| S04-16 | P1 | Consistent motion, feedback, optional haptics, profile search performance and visual polish; remove needless decorations only after functionality is preserved. |

## 4. Illustrative wireframes (not measured screenshots)
```text
HOME                    ADD DEVICE              AC REMOTE
RemotePlus      [+]     < Add device            < Bedroom AC     ⋮
My home         [v]     [Infrared] [Smart]          (AC sketch)
All | Bedroom | ...     Choose appliance               24°C
[Search devices]        [TV]       [AC]           Cool · Fan Auto
[AC ★] [Plug]          [Fan]      [STB]          Last command · IR
Bedroom  43 W           [Audio]    [More]         [ − ] [⏻] [ + ]
[TV]   [Bulb]           Can't find device?       [Mode] [Fan] [Swing]
Quick scenes            Manual IR Lab →          [More controls]
Home Energy Smart AI Settings                     Last send result
```
IR pairing: `Test remote • 3/12` → short instruction → Power test → user confirms response → relevant command verification → save. No automatic brute force. Smart pairing: scan only on user request; show discovered vs authenticated vs saved separately; credentials hidden; no duplicate save.

## 5. Given/When/Then scenarios
- Given Home has a saved AC, when tapped, then its remote opens directly and back restores Home scroll/filter; opening alone sends no signal.
- Given candidate 1 fails, when No is selected, then candidate 2 is shown without transmitting automatically; cancel stops queued tests and never saves an unconfirmed profile as verified.
- Given IR supports only specific carrier ranges, when a gap frequency is entered, then inline validation prevents dispatch; valid waveform is labelled encoded, not measured.
- Given IR AC temperature is changed, when the dispatcher sends, then desired state and result SENT_UNVERIFIED are presented; a failed send is not shown as confirmed. IoT readback is separate.
- Given Wi-Fi discovery finds a device, when authentication fails, then show actionable error and manual fallback without creating a connected device or exposing key.
- Given user denies permission or cancels SAF, when returning, then previous state remains and unrelated features are usable.
- Given app lock enabled, when any UI/AI/automation tries a blocked write, then existing dispatcher policy rejects it. Rapid taps do not bypass cooldown.
- Given 200% font scale, IME visible or gesture/three-button navigation, when using any screen, then all actions remain reachable and no system bar/keyboard covers critical controls.

## 6. Proposed usability/performance gates
Baseline on physical POCO X7 Pro at default density/font, same build type and setup; record Android version, dimensions in dp, scale and navigation mode. Saved remote opens in one tap; primary AC control available in one tap after opening (mode selection may need a second); Add hub in one tap; standard IR path no more than six logical stages, excluding candidate/verification repeats. Existing warm manual tap-to-dispatch p95 <150ms (excluding signal duration), cold launch target <2s retained as proposed goals, not measured facts. Measure >=30 warm iterations and record actual results; no material regression, investigate >10% relative degradation under matched conditions. Use existing benchmark tools or minimal justified harness, report unmeasured metrics. For 3–5 representative users if available: add IR device, adjust AC, find manual lab, connect authorized smart device, create schedule; target >=90% completed applicable tasks without assistance, report denominator, errors, elapsed time and feedback; expert walkthrough is not user-study evidence. P0 usability task blockers must be resolved or explicitly approved as deferral.

## 7. Spec-driven execution & skills
OpenSpec canonical per AGENTS.md (if repository actually uses Spec Kit as canonical, preserve that instead); proposal, design, delta specs with IDs/scenarios, tasks, apply, verify, archive only after gate. Spec Kit principles specify/plan/tasks/analyze/implement without parallel tree. Superpowers brainstorming, writing-plans, systematic-debugging, test-driven-development, code review, verification-before-completion. Inspect installed skills and CLI help before invoking; use actual names. Existing FigCraft design artifact may be extended if installed. Impeccable critique/audit/polish/distill or equivalent, existing Taste/design skills if available; adapt web-oriented heuristics to native Compose, not CSS or web detector claims. Existing test skill plus Compose UI tests, screenshot comparison, accessibility and ADB; no unreviewed skill install. Ponytail/Craftsman/RTK optional per AGENTS. Single writer per module, lead owns shared contracts, QA independent review; no sibling project/worktree or duplicate specs.

## 8. QA and release gates
- Unit: UI state mapping, capability filtering, navigation state, localization, validation and existing dispatcher tests. Compose semantics/instrumented tests for all P0 flows, one-send assertions, back/rotation/IME, denied permissions, cancellation and empty/error states. Screenshot tests for key screens using existing supported infrastructure; actual device capture separately.
- Matrix: 320/360/412dp compact and >=600dp adaptive where supported; portrait/landscape; light/dark, ID/EN, font 100/130/200%, gesture/three-button, keyboard visible, TalkBack. Cover every route; pairwise combinations plus high-risk combinations. No clipping, overlap, inaccessible controls or false status.
- ADB: inspect actual devices/package/tasks, authorized install preserving data; POCO X7 Pro physical IR AC/TV, real authorized metering smart plug and other available LAN devices, WAN off with LAN enabled; compare physical feedback; fakes only for tests. Test schedules, locks and AI/STT regression, permission denial, restart and Room persistence.
- Run existing Gradle lint/unit/build/connected tasks, Rust fmt/clippy/test as relevant, signed minified R8 release regression (JNI/LiteRT/SAF), security/license audit of changed assets/dependencies. No secret/local key screenshots, no signing change, no push/merge/release without authorization.
- Capture before/after on same configuration, record exact command, exit code, device/profile, observed behavior and PASS/FAIL/BLOCKED/NOT RUN/N/A. No false PASS. If hardware or tooling absent mark blocked; do not advance/archive with unresolved P0 absent explicit approval.

## 9. Deliverables and checklist
Use `output/sprint-04/summary.md`, `checklist.md`, `test-results.md`, `screen-coverage.md`, `device-compatibility.md` if applicable, `MANUAL_GUIDE.md`, `evidence/` (redacted before/after and logs). Revisions under revision-NN only. Update canonical design.md, README screenshot gallery and existing guide; no duplicate project or spec tree.
- [ ] Every route and prior sprint feature mapped to evidence
- [ ] Shared design tokens, crayon consistency, compact controls and inset fixes
- [ ] Home and Add Device, category/brand/profile wizard
- [ ] Manual IR Lab Easy/Advanced and actual AC/TV control
- [ ] LAN discovery/authentication and manual fallback
- [ ] Energy, Smart, AI, Settings and all other remote screens
- [ ] Accessibility, localization, large text and navigation matrix
- [ ] No placeholder success, duplicate sends or lock bypass
- [ ] Physical ADB, performance/usability evidence, R8 regression
- [ ] Independent review, docs, clean diff and blocker report

## 10. References
Project inputs: AGENTS.md, design.md revision 01, PRD.md, Sprint 02/03 PRD and prompts, 11 supplied screenshots. External references (interaction inspiration, not copied assets):
- https://www.mi.com/global/support/article/KA-36411/
- https://support.tuya.com/en/help/_detail/K9hut2yw4mz9n
- https://developer.tuya.com/en/docs/iot/user-manual-for-tuya-smart-v3177?id=K9obrofrfk4sk
- https://developer.android.com/codelabs/jetpack-compose-accessibility
- https://developer.android.com/guide/topics/ui/accessibility/apps
- https://github.com/Fission-AI/OpenSpec
- https://github.github.com/spec-kit/
- https://github.com/obra/superpowers
- https://github.com/pbakaus/impeccable
