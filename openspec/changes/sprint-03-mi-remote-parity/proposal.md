## Why

RemotePlus currently supports 15 IR device categories with 16 offline profiles (`Lucaslhm/Flipper-IRDB`, CC0-1.0) and 2 Rust stateful AC encoders (`LG AC 28-bit` and `Coolix AC 24-bit`). To achieve realistic functional feature parity with Xiaomi Mi Remote while preserving RemotePlus's Modern Hand-Drawn & Crayon Sketch UI, offline privacy guarantees, one-way IR honesty, and Sprint 01–03 Smart Home/IoT/Energy/Automation/AI capabilities, RemotePlus needs:

1. **P0 — Complete 18-Category Offline IR Coverage & Rust Protocol Encoders**: Expose all 18 Mi Remote IR categories (`Mi TV / Mi Box`, `TV`, `Set-top Box`, `AC`, `Fan`, `Smart Box`, `A/V Receiver`, `DVD / Blu-ray`, `Projector`, `Chinese Satellite TV`, `Camera`, `Soundbar`, `Home Theater`, `HDMI Switch`, `Lighting`, `Air Purifier`, `Water Heater / Heater`, `Custom IR Remote`), expand verified priority-brand `.ir` profiles (`Xiaomi`, `LG`, `Samsung`, `Sony`, `Panasonic`, `Sharp`, `Philips`, `Toshiba`, `Hisense`, `TCL`, `Denon`, `BenQ`, `Epson`, `Nikon`, `Dyson`, `DeLonghi`, etc.), add `Kaseikyo` decoding + SIRC/JVC repeat bursts in `ir-core`, and implement 9 verified clean-room Rust AC encoders (`LG28`, `Coolix24`, `Gree64`, `Daikin ARC433`, `Panasonic AC`, `Mitsubishi144`, `Sharp AC`, `Samsung AC`, `TCL 112`).
2. **P1 — Complete AC Remote Parity, Capability Gating & Guided Multi-Profile Pairing**: Provide a Mi Remote-parity AC screen (`18 °C` display, cooling/heating/dry/fan/auto modes, fan speeds, airflow direction, vertical & horizontal swing, timer, sleep, turbo, eco, quiet, LED display, More bottom sheet) with strict protocol-capability gating, Room v3 -> v4 persistence (`DesiredStateEntity`), and a guided multi-profile pairing wizard (`Test Power` -> `Yes / No` -> `Previous / Next Profile` -> `Test Additional Commands` -> `Save & Open Remote`).
3. **P2 — Category-Specific Remote Layouts, Dashboard 2-Column Grid & Safety Dialogs**: Provide dedicated category-adaptive control layouts (including Water Heater confirmation dialog before power/temp increase), a Mi Remote-inspired 2-column Saved Remotes grid with favorite star and rename/room/duplicate/delete overflow, and Manual IR Lab fallback + SAF import/export.
4. **P3 — Shared Dispatcher Cooldown, AI Integration & POCO X7 Pro Verification**: Enforce inter-frame cooldown and rapid-tap debounce in `IrDispatcher`, sync `RemoteToolExecutor` + `UniversalDeviceDispatcher` across all 9 AC protocols and expanded IR key aliases, and run full verification + screenshot audit on physical POCO X7 Pro (`2412DPC0AG`, Android 16).

Realistic boundary: Proprietary Mi Remote cloud databases and internal assets are never extracted or copied; offline profiles use CC0-1.0 Flipper-IRDB records and clean-room Rust protocol encoders (`IRremoteESP8266` timing references). Physical appliance state verification remains impossible over one-way IR, and physical verification without every external appliance/TV/AC receiver on site tests IR transmission cleanly at the blaster boundary while marking unverified target-hardware appliance reactions honestly as `BLOCKED` or `SENT_UNVERIFIED`.

## What Changes

- Expand `:core:model` (`DeviceCategory`, `TvAction`, `AcProtocol`, `AcProtocolCapabilities`, `AcAirflowDirection`, `AcCommandTrigger`, `DesiredAcState`, `RemoteTimeouts`).
- Upgrade `:core:database` to Room v4 (`MIGRATION_3_4`, schema `4.json`, `duplicateDevice`).
- Expand `native/ir-core` (`ac_protocols.rs`, `Kaseikyo`, SIRC/JVC repeat behavior) and `native/ir-jni` (`nativeEncodeAcStateV2`) + `:core:nativebridge`.
- Expand `:core:remote` (`UniversalDeviceCatalog` across 18 categories and priority brands, `IrDispatcher` cooldown & rapid-tap debounce, `IrSendReceipt.COOLDOWN_DEBOUNCED`).
- Upgrade `:core:designsystem` (`CategorySketch`), `:feature:devices` (2-col grid, duplicate, 18-category search/brand wizard, multi-profile pairing + additional command check), `:feature:remote` (Mi Remote parity AC UI + category layouts + Water Heater safety confirmation), `:core:ai` + `:core:iot` (shared AC/alias/safety parity), and `:app` navigation.

## Capabilities

### New Capabilities
- `mi-remote-ir-parity`

## Impact

Completes Mi Remote functional feature parity for offline infrared devices alongside Sprint 03 Smart Home IoT, delivering verification evidence under `output/sprint-03/revision-02/`.
