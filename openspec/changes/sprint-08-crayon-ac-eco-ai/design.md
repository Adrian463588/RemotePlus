## Context

Sprint 08 builds directly on Sprint 07 (`v0.7.0`) without introducing new backend services, fifth-party cloud telemetry, additional bottom-bar tabs, or Room schema migrations. Baseline defects were reproduced against `com.remoteplus` on POCO X7 Pro (`2412DPC0AG`, Android 16) with paired `LG AC` (`ac-lg-standard-28`) and imported `gemma-4-E2B-it.litertlm` (`2,588,147,712` B).

## Decisions

1. **LG AC Eco / Energy Control & Quiet Protocol Encoding (`S08-04`)**
   - Documented open-source LG AC 28-bit protocol (`esphome/components/climate_ir_lg/climate_ir_lg.cpp`, MIT/Apache-compatible reference alongside `IRremoteESP8266` `LG`/`LG2`) defines system commands under `0x88C0000`:
     - `COOL_ENERG_CTRL_80`: `0x88C7D00` (`0x7D0`, nibble sum `0`)
     - `COOL_ENERG_CTRL_60`: `0x88C7E01` (`0x7E0`, nibble sum `1`)
     - `COOL_ENERG_CTRL_40`: `0x88C8004` (`0x800`, nibble sum `4`)
     - `COOL_ENERG_CTRL_OFF`: `0x88C7F02` (`0x7F0`, nibble sum `2`)
     - `QUIET_OUTDOOR_ON`: `0x88CA60C` (`0xA60`, nibble sum `C`)
     - `QUIET_OUTDOOR_OFF`: `0x88CA70D` (`0xA70`, nibble sum `D`)
   - Legacy LG non-DualCool e-Saver variant (`ac-lg-esaver-28`, `AcProtocol.LG_ESAVER_28BIT`, `nativeId = 15`) transmits documented discrete toggle word `0x8810045` (`IRremoteESP8266` #1008 / published empirical LG IR captures) when `eco = true` and restores Cool state frame when `eco = false`.
   - `LG_28BIT` (`8500/4250 us`) and `LG2_DUAL_28BIT` (`3200/9900 us`) share the `encode_lg_request` 28-bit MSB encoder and now match `AcTrigger::Eco` and `AcTrigger::Quiet` cleanly, rejecting `Eco` while AC power is OFF (`ParseError::CommandOutOfRange`) and preserving JNI `ABI v1` by carrying optional `eco_level` (`0..3`: default 80%, 80%, 60%, 40%) in bits `8..9` of `flags`.
   - When switching to `Eco`, mode transitions to `COOL` if not already cooling and clears mutually exclusive `turboMode`; switching away from `COOL` or powering OFF clears `ecoMode`. An in-place `"Try another remote profile"` switcher in AC Settings/More updates `profileId` among compatible LG presets (`ac-lg-standard-28`, `ac-lg-inverter-dual`, `ac-lg-esaver-28`) while preserving device alias and room.

2. **Clean Crayon Function-First Remote UX (`S08-02`, `S08-03`, `S08-11`)**
   - `AcRemoteScreen` moves `- / Power / +` into the primary centered rocker cluster matching Mi Remote ergonomics (`[ - ] (⏻) [ + ]`), followed by 3-column `[Mode] [Fan] [Swing]` and 2-column `[Eco] [More]`, removing duplicate below-the-fold Mode and Fan chip rows so every primary control fits within one 360dp/412dp viewport without scroll.
   - `More AC Controls` uses equal-width 2-column rows showing only supported features (no `(N/A)` disabled chips), exposes `80% / 60% / 40% / Off` Energy Control levels alongside Mode/Fan quick chips and discrete Power ON/OFF, and removes the `Protocol & Checksum` developer box from the daily UI.
   - Technical packet words (`0x...`), carrier frequency (`38,000 Hz`), protocol labels, and local model/token telemetry live exclusively in `ToolsSettingsScreen -> Hardware & Native Engine Diagnostics` (read from persisted receipt/model diagnostics).

3. **LiteRT-LM Token Budget & Hybrid Intent Execution (`S08-05..S08-09`)**
   - **Root fix for `2951 >= 2048`:** Split `RemoteToolExecutor.openApiToolProviders(...)` by intent bucket (`IntentToolScope`: `DEVICE_CONTROL`, `SCHEDULE_AUTOMATION`, `ENERGY_QUERY`, `PAIRING_DISCOVERY`, `GENERAL`) providing only 2-5 concise schemas per turn (~350 tokens instead of ~2,500 tokens), trim `SYSTEM_INSTRUCTION` under ~140 tokens, bound history via `AssistantContextBudget` (input budget + output headroom), and validate usable `maxNumTokens` (`2048` safe default, optional `4096` if benchmarked healthy under memory ceiling).
   - **Deterministic Fast-Path Router (`AssistantIntentRouter`):** Handles unambiguous bilingual device power, AC temperature/mode/fan/swing/eco, smart lamp/plug actions, energy/device queries, and schedule requests locally via shared policy/dispatcher (`RemoteToolExecutor`) without LLM latency or ambiguity drift. Ambiguous device names, missing power state on toggle-only, missing time period (`"jam 7"` without morning/evening), child lock, or invalid parameters immediately return safe clarification/block cards with zero hardware writes.
   - **Turn Idempotency & Safe Retry:** Assigns a stable `requestId` per user command; physical dispatch receipts are stored per turn and `regenerateLast()` strictly regenerates assistant phrasing from existing receipt context without re-calling IR/IoT dispatchers. Overflow retry shrinks history and minimal tools ONLY before any dispatch occurs.

4. **Scheduler & UI Insets (`S08-05`, `S08-08`, `S08-10`)**
   - Bilingual schedule parsing extracts `hour`, `minute`, `action`, resolved device target, local timezone, and explicit next-run date (`Hari ini` vs `Besok` when requested time has already elapsed today). Preview card shows exact schedule metadata (`Buat jadwal`, device + action, formatted time + timezone, date + repeat rule, and `Simpan jadwal` CTA) and registers via `SmartHomeRepository.saveAutomationRule(...)` + `AutomationScheduler.syncSchedules(...)` only after confirmation.
   - `AssistantScreen` moves `ID / EN` to a compact header pill (`AppLanguage.INDONESIAN` labeled `ID`, not `IN`), removes model filenames and bottom IR disclaimer walls from the composer, anchors `[Mic] [Ketik perintah...] [Send]` above IME via single inset owner, and formats human-readable error banners.
