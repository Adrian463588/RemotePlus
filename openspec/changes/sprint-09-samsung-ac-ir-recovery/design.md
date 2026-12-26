## Context

Samsung split ACs ignore malformed or short 14-byte packets for Power ON/OFF transitions. Upstream `IRremoteESP8266` (`src/ir_Samsung.h`, `src/ir_Samsung.cpp`, `test/ir_Samsung_test.cpp`) and bundled CC0 Flipper captures (`core/remote/src/main/assets/ir/ac/samsung-ac-ar12k.ir`, `samsung-wind-free.ir`) both confirm the exact wire format:

- **Carrier:** `38,000 Hz`
- **Frame preamble (emitted once per message):** `690 µs` mark, `17,844 µs` space (`kSamsungAcHdrMark`, `kSamsungAcHdrSpace`)
- **Per 7-byte section (LSB-first bit order):**
  - Section header: `3,086 µs` mark, `8,864 µs` space (`kSamsungAcSectionMark`, `kSamsungAcSectionSpace`)
  - 56 data bits: `586 µs` mark + `1,432 µs` space (bit `1`) or `436 µs` space (bit `0`)
  - Section footer mark: `586 µs`
  - Inter-section gap (between sections, not after last): `2,886 µs` space (`kSamsungAcSectionGap`)
- **Pulse counts:**
  - 2-section (14-byte state update): `2 + 2 * (2 + 112 + 1) + 1 = 233` pulses (~`154 ms`)
  - 3-section (21-byte extended Power ON/OFF/Sleep): `2 + 3 * (2 + 112 + 1) + 2 = 349` pulses (~`233 ms`)

## Before vs. After Wire Diff

| Field | Previous `encode_samsung_ac` (Broken) | Fixed `encode_samsung_ac` (IRremoteESP8266) |
| :--- | :--- | :--- |
| Frame preamble | `690/17844` repeated before every section | `690/17844` once at frame start |
| Section header | **Missing** | `3086/8864` before every 7-byte section |
| Pulse count (Power ON/OFF) | `231` pulses (14B) | `349` pulses (21B extended with `01 D2 0F 00 00 00 00`) |
| Pulse count (state update) | `231` pulses (14B) | `233` pulses (14B) |
| Section 0 byte 6 (Power) | `0xF0` (ON) / `0xC0` (OFF) | `0xF0` (ON) / `0xC0` (OFF) + `Sleep5` / `Quiet` in byte 5 |
| State byte 9 (`Swing`) | `(state[9] & 0x0F) \| (swing << 4)` (lost bit 7 `0x80`) | `0x80 \| (swing << 4) \| (sum_upper & 0x0F)` |
| State byte 10 (`FanSpecial`, `Display`) | Wiped fixed `0x61` bits (`kReset[10] = 0x71`) | `0x61 \| (special << 1) \| (display << 4)` |
| State byte 12 (`Mode`, `Fan`) | Wiped fixed bit 0 (`0x01`); missed `Auto2=6` / `Turbo=7` | `0x01 \| (fan << 1) \| (mode << 4)` |
| State byte 13 (`Power2`) | `0x30` (ON) / `0x00` (OFF) — wiped fixed `0xC0` | `0xC0 \| (power ? 0x30 : 0x00)` (`0xF0` / `0xC0`) |

## Decisions

1. **Single Source of Truth in Rust `ir-core` (`S09-02`, `S09-03`):**
   - Decompose `encode_samsung_ac` into small cohesive helpers (`build_samsung_section0`, `build_samsung_extended_middle`, `build_samsung_state_section`, `encode_samsung_sections`) reusing `update_samsung_checksum` and `push_lsb_bytes`.
   - Emit 3-section 21-byte extended frames for `AcTrigger::PowerOn`, `AcTrigger::PowerOff`, and `AcTrigger::Sleep`; emit 2-section 14-byte state frames for live adjustments.
   - Preserve exact JNI `ABI v1` (`encode_ac_state_v2_packed` signature unchanged).
2. **Trigger Propagation Across Kotlin Layers (`S09-04`):**
   - `PairDeviceViewModel`: explicit `POWER_ON` for Power test, `FULL_STATE` for Cool 22°C, `POWER_OFF` for Power OFF.
   - `AcRemoteViewModel`: OFF→ON transitions via temp/mode/fan emit `POWER_ON` (already-ON adjustments emit `FULL_STATE`).
   - `UniversalDeviceDispatcher`: preserve explicit non-`FULL_STATE` triggers; otherwise derive `POWER_ON` for `UniversalActionType.POWER_ON` (and OFF→ON transitions) and `POWER_OFF` for `UniversalActionType.POWER_OFF`.
   - `RemoteToolExecutor`: emit `POWER_ON` for `SAMSUNG_AC` when `!existing.powerOn && requestedPower`.
   - `WidgetActionExecutor`: emit `POWER_ON` / `POWER_OFF` on AC power toggle and `POWER_ON` when OFF→ON via temp/mode widget actions.
3. **Catalog & Manual IR Lab Discovery (`S09-04`):**
   - Update `AcProtocol.SAMSUNG_AC.label` and `ac-samsung-ar09` model description to `21B Extended Power / 14B State`.
   - Surface the native Rust `SAMSUNG_AC` 21-byte extended Power ON candidate in `ManualIrLabViewModel.loadEasyCandidatesForCategory(DeviceCategory.AC)` alongside Flipper raw assets (`samsung-ac-ar12k.ir`, `samsung-wind-free.ir`).
4. **Hardware Honesty Rule (`S09-06`):**
   - `ConsumerIrManager.transmit()` returning without exception is never proof that the AC responded. Physical bedroom Samsung AC testing is marked `BLOCKED` until observed directly on POCO X7 Pro facing the AC unit.

## Revision 01 — Multi-OEM Samsung Indonesia Variants & SmartIR Power-ON Fix (`v0.9.2`)

Forensic inspection of `unified_ir_catalog.db.gz` (all 14 Samsung AC entries) and POCO X7 Pro `remoteplus.db` revealed four additional root causes:

1. **Samsung Indonesia OEM protocols missing under `"Samsung"`:** `SmartIR #1405 (AR**TSHQBURN)` and `#1410 (RG10A/BGEF)` use **`COOLIX_24BIT` (`B2 4D`, 2 bursts, `199` pulses)**; `SmartIR #1402 (AR**TSHGAWK)` uses **`KELVINATOR_64` (`9010/4505`, `279` pulses)**. Added `ac-samsung-coolix-oem`, `ac-samsung-kelvinator-oem`, and `ac-samsung-midea-oem` under `NATIVE_AC_ENTRIES` and `ManualIrLabViewModel`.
2. **`COOLIX_24BIT` single-burst defect:** `encode_coolix_request` emitted `99` pulses instead of `IRremoteESP8266` standard 2-burst `199` pulses (`kCoolixDefaultRepeat = 1`, `kCoolixMinGap = 5244 µs`).
3. **SmartIR `"off"` tagged as `TvAction.POWER`:** `PairDeviceViewModel.findPowerSignal` and `ManualIrLabViewModel` selected `"off"` for AC pairing tests. Updated to prioritize explicit ON/toggle or `cool 24` signals and place `"off"` in secondary test actions.
4. **Opaque catalog key fallback to `LG_28BIT`:** Added `AcProtocol.resolve(profileId, brand, model, protocolLabel)` and switched all 4 AC dispatch layers (`AcRemoteViewModel`, `UniversalDeviceDispatcher`, `RemoteToolExecutor`, `WidgetActionExecutor`) to use it.
