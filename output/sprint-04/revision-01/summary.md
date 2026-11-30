# RemotePlus — Sprint 04 Continuation Summary (`output/sprint-04/revision-01`)

- **Branch:** `feat/sprint-04-continuation` (from `main` @ `5145bcc` / tag `v0.4.0`)
- **OpenSpec Change:** [openspec/changes/sprint-04-continuation](../../../openspec/changes/sprint-04-continuation/proposal.md) (`FR-401..FR-413`, `8 passed, 0 failed`)
- **License & Architecture:** `GPL-3.0-or-later`, Modular Clean MVVM (`:app`, `:core:*`, `:feature:*`, Rust `native/ir-core` + `native/ir-jni`), offline-first Room schema `v5` preserved with zero destructive migrations.

---

## Scope & Key Additions

1. **Agentic AI (`:core:ai`, `:feature:assistant`, `:app` — `FR-401..FR-404`)**
   - Expanded `RemoteToolExecutor` from `15` to **`26` allowlisted `OpenApiTool` functions**, adding `find_device`, `get_device_state`, `set_device_power`, `set_ac_temperature`, `set_ac_mode`, `set_ac_fan_speed`, `set_ac_swing`, `send_ir_command`, `search_ir_profiles`, `set_smart_off`, and `start_pairing`.
   - Enforced `1500 ms` identical mutating-call deduplication (`DUPLICATE_SUPPRESSED`), `"Name (Room)"` ambiguity disambiguation (`disambiguationOptions`), range/capability validation, and navigation route payloads (`navigationRoute`, `navigationLabel`).
   - Extracted `LocalModelController` interface from `SafModelManager` so `AssistantViewModel` session logic stays JVM-testable without Robolectric.
   - Upgraded `AssistantViewModel` & `AssistantScreen` with Room-driven dynamic `suggestedPrompts`, Crayon `ActionFeedbackCard` (human-readable state pills without raw JSON), clickable disambiguation chips & navigation CTAs (`IR Lab` / `Add Device`), top-bar `Clear session`, and `Cancel` active-generation button via `LiteRtAiEngine.cancelActive()`.

2. **Manual IR Lab & Custom IR Remote (`:core:model`, `:feature:devices`, `:feature:remote` — `FR-405..FR-409`)**
   - Added `IrSequenceStep` (`EmitSignal`, `DelayMs`), `IrTestHistoryEntry`, and `IrCatalogSearchMatch` in `:core:model`.
   - Upgraded `ManualIrLabScreen` & `ManualIrLabViewModel` with 3-tab toggle (`Easy Mode`, `Advanced`, `Sequence`), `GlobalIrSearchCard` (`ImeAction.Search`), 4-step Guided Discovery (`Step 1..4 of 4`, live `WaveformPreviewCanvas` with `kHz` carrier readout, `Prev`/`Retry`/`Skip`/`Pause`/`Stop`, secondary-command verification, session history), and ordered Sequence Builder (`50..10000 ms` bounded waits, step reorder/edit/delete, `Run Sequence`, `Step`, `Stop`).
   - Added Custom IR Remote layout editor (`Add`, `Rename`, `Move`, `Remove`, `Reset`) and SAF JSON export on `TvRemoteScreen` / `TvRemoteViewModel` while keeping bundled profiles immutable.
   - Retained honest one-way Android `ConsumerIrManager` disclosure and gated USB/BLE/LAN external receiver notice.

3. **Smart Plug Compact Dashboard, Smart Off Grace & Pairing Guides (`:core:iot`, `:feature:energy`, `:feature:devices`, `:app` — `FR-410..FR-413`)**
   - Extended `AutomationEngine` to reject stale telemetry (`StateConfirmationSource.STALE` / `TELEMETRY_STALE_MS`) and enforce a `0..60` minute startup grace period (`AutomationRule.durationMinutes` on `OVERCHARGE_CUTOFF`, preserving Room `v5`).
   - Upgraded `SmartPlugDetailScreen` Power tab with side-by-side `Live power` (`W`) + `Today` (`kWh`) cards and a 2×2 `Quick controls` grid (`Schedule`, `Countdown`, `Child lock`, `Smart Off`), plus configurable `Threshold (W)` / `Obs (min)` / `Grace (min)` controls and amber `High-Risk Pump / Critical Load Notice` on `PlugSettingsTab`.
   - Added protocol-specific `PairingGuideCard(transportType)` inside `AddDeviceScreen` (`Tuya Wi-Fi / LAN Pairing Guide`, `Local MQTT`, `Home Assistant LAN`) and honest BLE/Matter disclosure.
   - Fixed mid-word bottom navigation label wrapping (`Energ\ny`) at `font_scale = 2.0` in `MainActivity.kt` (`maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis`).

---

## Honest Blockers & Boundaries
- **Physical External Appliances & Live Tuya LAN Hardware:** `BLOCKED` pending physical external IR receivers and Tuya port-6668 plugs on the local subnet; verified via POCO X7 Pro `ConsumerIrManager` hardware dispatch, loopback `UniversalDeviceDispatcher`, and clean-room unit/connected tests.
- **On-Device `.litertlm` Token Generation:** `BLOCKED` on device until external `gemma-4-E2B-it-litert-lm` weights are imported via Android SAF.
- **Play Store / Keystore Release Signing:** `N/A` / `NOT RUN` per repository scope (unsigned R8 release APK distributed via GitHub flow).
