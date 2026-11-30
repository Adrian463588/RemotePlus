## Architecture & Invariants

1. **Single-Owner Transport & Domain Integrity (DRY / SOLID):**
   - Expanded AI tools (`find_device`, `get_device_state`, `set_device_power`, `set_ac_temperature`, `set_ac_mode`, `set_ac_fan_speed`, `set_ac_swing`, `send_ir_command`, `search_ir_profiles`, `set_smart_off`, `start_pairing`) sit inside `:core:ai`'s `RemoteToolExecutor` and delegate strictly to existing `control_device`, `get_device_status`, `UniversalDeviceCatalog`, and `SmartHomeRepository` — zero duplicated JNI calls, Tuya LAN crypto, or Child Lock bypasses.
   - Mutating AI calls pass through a deterministic `1500 ms` duplicate-execution suppression map keyed by `(tool, target, action, params)`.
   - Smart Off (`OVERCHARGE_CUTOFF`) uses `AutomationRule.thresholdWatts`, `AutomationRule.belowWattsDurationMinutes`, and `AutomationRule.durationMinutes` (reused strictly for grace period `0..60` min when `ruleType == OVERCHARGE_CUTOFF`) so Room `RemotePlusDatabase` remains untouched at schema `v5`.
2. **One-Way IR Honesty & External Receiver Disclosure:**
   - Android `ConsumerIrManager` cannot receive IR; Guided Discovery Easy Mode and Global Search never fabricate receiver feedback or room temperatures. All IR dispatches record and render honest `SENT_UNVERIFIED`.
3. **Composable Responsive & Accessibility Rules:**
   - All newly added buttons, 2×2 Quick Controls, Sequence step arrows, Custom Remote editor controls, and AI disambiguation chips use interactive Material 3 `Surface(onClick = ...)` / `Button` / `IconButton` / `AssistChip` with `>= 48dp` minimum touch bounds, localized strings (`values` + `values-in`), and `.imePadding()` on `WindowInsets.systemBars` Scaffolds without nested inset duplication.
