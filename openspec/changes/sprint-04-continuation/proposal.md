## Why

Visual and functional parity benchmarking against **Tuya Smart / Smart Life**, **Xiaomi Mi Remote**, **irplus / KaijinLab IR Blaster**, and **Gemma 4 E2B IT** agentic flows highlights concrete UX and functional gaps in the merged `v0.4.0` baseline (`sprint-04-ui-redesign`):

1. **Agentic AI Disambiguation, Structured Tool Coverage & Verified Action Feedback (`Gemma 4 E2B IT`):** While `RemoteToolExecutor` exposes 15 coarse tools, natural-language assistant commands lack dedicated structured schemas (`find_device`, `get_device_state`, `set_device_power`, `set_ac_temperature`, `set_ac_mode`, `set_ac_fan_speed`, `set_ac_swing`, `send_ir_command`, `search_ir_profiles`, `set_smart_off`, `start_pairing`), a duplicate-dispatch cooldown guard, clickable ambiguity disambiguation chips, dynamic suggestions seeded from actual saved Room devices, `Clear session` / `Cancel` controls, and Crayon-styled verified Action Feedback Cards (showing `State confirmed` vs honest `SENT_UNVERIFIED` without raw JSON).
2. **Guided IR Discovery Waveform, Global Code Search & Signal Sequence Builder (`irplus` / `KaijinLab`):** `ManualIrLabScreen` supports Easy vs Advanced tabs, but Easy Mode lacks explicit 4-step progress (`Step 1..4 of 4`), live candidate waveform preview in `kHz`, `Previous`/`Retry`/`Skip`/`Pause`/`Stop` transport, secondary-command verification before saving, test history logs, cross-category offline IR code search across all 62 profiles (48 Flipper-IRDB + 14 native AC), and a programmable multi-step Signal Sequence Builder (`Sequence` tab with explicit `ms`/`s` delays, reordering, cancellation, and history). Furthermore, custom IR remotes need an interactive button layout editor (`Add`/`Rename`/`Remove`/`Reorder`/`Reset` + SAF export).
3. **Smart Plug Compact Quick Controls, Smart Off Grace Period & Device-Specific Pairing Guides (`Tuya Smart / Smart Life`):** `PlugPowerTab` lacks compact side-by-side `Live power` / `Today` pastel summary cards and the 2×2 `Quick controls` grid (`Schedule`, `Countdown`, `Child lock`, `Smart Off`). `OVERCHARGE_CUTOFF` in `AutomationEngine` needs explicit stale-telemetry rejection and configurable startup **grace period** alongside threshold and observation window (with clear high-risk pump warnings). `AddDeviceScreen` needs transport/manufacturer-specific pairing steps (`Tuya Wi-Fi EZ/AP`, `MQTT`, `Home Assistant LAN`) and honest BLE/Matter disclosures.

## What Changes

- Preserve existing 5-tab navigation (`Home`, `Energy`, `Smart`, `AI`, `Settings`), Room `v5` schema (zero destructive migrations), Rust JNI ABI, `GPL-3.0-or-later` license, offline-first privacy, and Crayon Sketch design system (`Paper` light / `Slate` dark).
- **Workstream 1 (`:core:ai`, `:feature:assistant`, `:app`):** Expand `RemoteToolExecutor` to 26 structured tools delegating cleanly to shared IR/IoT controllers, add `1500ms` duplicate-execution protection, enrich `ToolExecutionResult` with `statePill`, `disambiguationOptions`, and UI `navigationRoute` hints, add dynamic Room-backed suggestions + `clearSession()` + `cancelGeneration()` + Crayon Action Feedback Cards & disambiguation chips.
- **Workstream 2 (`:core:model`, `:feature:devices`, `:feature:remote`):** Upgrade Manual IR Lab with 4-step Guided Discovery (`Step 1..4 of 4`), Easy Mode live waveform + `kHz` carrier display, secondary verification, session test history, Global IR Code Discovery offline search, a third `Sequence` tab (step-by-step IR macro + bounded wait steps with run/step/stop), and a Custom Remote button layout editor on `TvRemoteScreen`.
- **Workstream 3 (`:core:iot`, `:feature:energy`, `:feature:devices`):** Add compact `Live power` / `Today` tiles and 2×2 `Quick controls` to `PlugPowerTab`, implement Smart Off startup grace period & stale-telemetry rejection in `AutomationEngine` + `PlugSettingsTab`, and add protocol/device-specific pairing guidance in `AddDeviceScreen`.

## Capabilities

### New Capabilities
- `continuation`: Sprint 04 Continuation functional and UX upgrades for Agentic AI (`RemoteToolExecutor` + `AssistantScreen`), Guided IR Discovery / Global Code Search / Sequence Builder / Custom Remote Editor (`ManualIrLab` + `TvRemote`), and Smart Plug compact Quick Controls / Smart Off grace period / protocol-specific pairing guidance (`SmartPlugDetail` + `AddDevice`).

## Impact

- Modified modules: `:core:model`, `:core:ai`, `:core:iot`, `:feature:assistant`, `:feature:devices`, `:feature:remote`, `:feature:energy`, `:app`, plus documentation (`design.md`, `README.md`, `output/sprint-04/revision-01/`).
- Room DB remains at version `5` (reuses unused `AutomationRule.durationMinutes` for `OVERCHARGE_CUTOFF` grace period; IR sequences stored safely in session/SAF JSON).
- Zero cloud calls, zero model weights or secrets committed, zero unrequested permissions on cold launch.
