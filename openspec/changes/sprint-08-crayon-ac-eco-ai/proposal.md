## Why

Live baseline inspection and real-hardware testing on **POCO X7 Pro (`2412DPC0AG`, Android 16)** with a real physical **LG Split AC** (`ac-lg-standard-28`, `LG_28BIT`) and imported **`gemma-4-E2B-it.litertlm`** exposed critical `P0` usability and functional blockers in Sprint 07 (`v0.7.0`):

1. **Broken LG AC Eco / Energy Control (`BUG-802`, `S08-04`):** `AcProtocol.LG_28BIT` disables `Eco Mode (N/A)` and `Quiet Mode (N/A)`, while `native/ir-core` (`encode_lg_request`) fails to match `AcTrigger::Eco` or `AcTrigger::Quiet` for either `LG_28BIT` or `LG2_DUAL_28BIT`, causing silent fallback to generic state packets or disabled controls instead of sending documented LG Energy Control / Energy Saving IR sequences.
2. **Cluttered AC Remote & Disproportionate More Sheet (`BUG-801`, `BUG-803`, `BUG-804`, `BUG-809`, `S08-02`, `S08-03`, `S08-11`):** Daily remote screens expose developer/protocol jargon (`LG AC (28-bit Checksum)`, `Desired · IR state unverified`, `Protocol & Checksum · 38,000 Hz carrier`, `Turbo / Spec`), repeat Mode and Fan selectors twice, force scrolling below the fold, and show unbalanced `(N/A)` chip clutter in `More AC Controls`.
3. **Local AI Token Overflow (`2951 >= 2048`) & Assistant UX Failure (`BUG-805`, `BUG-806`, `BUG-807`, `BUG-808`, `S08-05..S08-09`):** `LiteRtAiEngine` initializes `EngineConfig(maxNumTokens = 2048)` while injecting all 31 OpenAPI tool schemas (~7.5 KB) plus verbose system instructions into `ConversationConfig`, overflowing on turn 1 (`2951 >= 2048`) for `"nyalakan ac lg"`. Assistant UI also exposes model filenames, `"EN / IN"` language labels, cramped IME composer text, and unguarded schedule/retry flows.

## What Changes

- **Sprint 08 (`sprint-08-crayon-ac-eco-ai`)** delivers:
  - **`lg-ac-eco-recovery` (`S08-04`):** Verified clean-room implementation of LG AC Energy Control (`COOL_ENERG_CTRL` 80%/60%/40%/OFF `0x88C7D00`/`0x88C7E01`/`0x88C8004`/`0x88C7F02`) and Outdoor Quiet (`0x88CA60C`/`0x88CA70D`) for `LG_28BIT` (`8500/4250 µs`) and `LG2_DUAL_28BIT` (`3200/9900 µs`) sourced from documented open-source `esphome/components/climate_ir_lg` and `IRremoteESP8266`, plus legacy e-Saver (`0x8810045`) variant (`LG_ESAVER_28BIT`) and contextual in-place LG variant switching preserving saved device name and room.
  - **`clean-crayon-remote-ux` (`S08-02`, `S08-03`, `S08-11`):** Function-first Clean Crayon AC Remote hierarchy modeled on Mi Remote ergonomics (`- / Power / +`, `Mode / Fan / Swing`, `Eco / More` visible above the fold at 360dp/412dp portrait without duplicated Mode/Fan chip strips), balanced equal-width `More AC Controls` grid omitting N/A clutter, removal of routine protocol/checksum/frequency jargon from daily remote screens (moved cleanly to `Settings -> Hardware & Native Engine Diagnostics`), `>=48dp` targets, reduced motion/haptics polish, and full ID/EN copy parity.
  - **`local-assistant-reliability` (`S08-05`, `S08-06`, `S08-07`, `S08-09`):** Root fix for `2951 >= 2048` overflow via intent-scoped dynamic OpenAPI tool sets (2-5 compact schemas per intent instead of all 31), compact system prompt, explicit token-budget sliding history window, benchmarked engine context ceiling, deterministic bilingual fast-path router + guarded local Gemma fallback, turn `requestId` idempotency preventing duplicate writes on `Regenerate`/retry, and Clean Crayon `Asisten` redesign with header `ID / EN` control and IME-safe anchored composer.
  - **`assistant-automation-e2e` (`S08-08`, `S08-10`):** Natural bilingual time/date/timezone parsing (`"nyalakan lampu jam 7 malam"` → local `19.00 WIB`, ambiguity clarification for `"jam 7"` without period), approval-gated Room persistence and `AutomationScheduler` registration, reboot/permission reconciliation, zero regressions across Room `v7` / SAF / STT / Smart Plug / Child Lock / R8 signed APK, and complete `output/sprint-08/` deliverables.

## Capabilities

### New Capabilities
- `lg-ac-eco-recovery`: Model-specific LG AC Energy Control (80%/60%/40%/OFF) and Quiet IR command encoding + contextual variant switching (`S08-04`).
- `clean-crayon-remote-ux`: Function-first Clean Crayon AC/device remote UI, proportionate More bottom sheet, jargon-free daily copy, and diagnostics separation (`S08-02`, `S08-03`, `S08-11`).
- `local-assistant-reliability`: Token-budgeted LiteRT-LM execution, dynamic intent-scoped tool selection, hybrid bilingual router, idempotent dispatch, and Assistant UX redesign (`S08-05`, `S08-06`, `S08-07`, `S08-09`).
- `assistant-automation-e2e`: Timezone-safe bilingual schedule extraction/disambiguation, approval-gated scheduler wiring, and full end-to-end regression suite (`S08-08`, `S08-10`).

## Impact

- Native Rust IR codec (`native/ir-core/src/ac_protocols.rs`) and `:core:model` preserve JNI `ABI v1` (`abiVersion = 1`) cleanly by encoding optional Eco level in unused high bits (`8..9`) of `flags`.
- Room database remains at `version = 7` without destructive schema changes.
- All physical hardware/AI acceptance gates strictly distinguish simulated/unit checks from observed physical LG AC, smart lamp, and live Gemma 4 E2B IT execution on POCO X7 Pro.
