## 1. OpenSpec & Audit
- [x] Audit `v0.4.0` baseline against Sprint 04 Continuation wireframe & functional benchmark
- [x] Author and validate `openspec/changes/sprint-04-continuation` via `openspec validate --all --strict`

## 2. Workstream 1 — Agentic AI (`:core:ai`, `:feature:assistant`, `:app`)
- [x] Expand `RemoteToolExecutor` with `find_device`, `get_device_state`, `set_device_power`, `set_ac_temperature`, `set_ac_mode`, `set_ac_fan_speed`, `set_ac_swing`, `send_ir_command`, `search_ir_profiles`, `set_smart_off`, `start_pairing`, `1500ms` dedup guard, and `statePill` / `disambiguationOptions` / `navigationRoute`
- [x] Update `AssistantViewModel` with Room-driven dynamic `suggestedPrompts`, `clearSession()`, `cancelGeneration()`, and `selectDisambiguationOption()`
- [x] Upgrade `AssistantScreen` + `MainActivity` with verified `ActionFeedbackCard`, clickable disambiguation chips, navigation CTA button, `Clear session`, and active-turn `Cancel`
- [x] Add JVM unit tests in `:core:ai` and `:feature:assistant`

## 3. Workstream 2 — IR Lab (`irplus`/`KaijinLab`) & Custom Remote Editor
- [x] Add `IrSequenceStep`, `IrTestHistoryEntry`, `IrCatalogSearchMatch` in `:core:model`
- [x] Upgrade `ManualIrLabViewModel` & `ManualIrLabScreen`: 4-step Guided Discovery progress + Easy Mode `WaveformPreviewCanvas` (`kHz`) + `Prev`/`Retry`/`Skip`/`Pause`/`Stop` + secondary command verification + session history + Global IR Code Search + `Sequence` tab builder & runner
- [x] Add Custom Remote button editor (`Add`/`Rename`/`Move`/`Remove`/`Reset` + SAF export) in `TvRemoteViewModel` & `TvRemoteScreen`
- [x] Add JVM unit tests for IR Lab continuation and Custom Remote editing

## 4. Workstream 3 — Smart Plug Compact Dashboard, Smart Off Grace Period & Pairing Guides
- [x] Enforce stale telemetry rejection and startup grace period for `OVERCHARGE_CUTOFF` in `AutomationEngine` + unit tests
- [x] Add compact `Live power` / `Today` tiles, 2×2 `Quick controls`, and configurable Threshold / Observation / Grace controls + high-risk warning in `SmartPlugDetailViewModel` & `SmartPlugDetailScreen`
- [x] Add device/protocol-specific pairing guidance in `AddDeviceScreen`

## 5. Verification, Physical Device Evidence & Release PR
- [x] Add `Sprint04ContinuationAndroidTest` covering IR Lab, Smart Plug, and AI Assistant on POCO X7 Pro
- [x] Run post-final-edit Rust (`fmt`, `test`, `clippy`), Gradle (`test`, `testDebugUnitTest`, `:app:lintDebug`, `assembleDebug`, `assembleRelease`), `zipalign`, 16 KB ELF checks, and POCO X7 Pro connected tests
- [x] Measure cold launch & `gfxinfo`, capture + inspect screenshots in `output/sprint-04/revision-01/evidence/`
- [x] Complete `output/sprint-04/revision-01/` reports, update `README.md` & `design.md`, and merge PR via DevSecOps CI gate
