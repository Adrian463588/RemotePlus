## Why

Physical testing on **POCO X7 Pro (`2412DPC0AG`, Android 16)** showed a `P0` defect: none of the existing Samsung AC profiles in RemotePlus could power ON the user's bedroom Samsung split AC (wall-mounted white indoor unit with right-side dark LED display).

Root-cause auditing of `native/ir-core/src/ac_protocols.rs`, bundled Flipper captures (`samsung-ac-ar12k.ir`, `samsung-wind-free.ir`), and upstream licensed `IRremoteESP8266` (`src/ir_Samsung.h`, `src/ir_Samsung.cpp`, `test/ir_Samsung_test.cpp`) proved six concrete defects:

1. **Corrupted preamble and missing section headers (`ac_protocols.rs:835-841`):** `encode_samsung_ac` emitted `690 / 17844 µs` before every section and omitted `kSamsungAcSectionMark = 3086 µs` / `kSamsungAcSectionSpace = 8864 µs`, producing 231 pulses instead of 233 (14-byte) or 349 (21-byte).
2. **Missing 21-byte (3-section, 168-bit, 349-pulse) extended power/sleep frame (`ac_protocols.rs:782-845`):** Always emitted 14 bytes (2 sections), ignoring `AcTrigger::PowerOn`, `AcTrigger::PowerOff`, and `AcTrigger::Sleep`. Samsung split ACs require the 3-section extended sequence with middle section `01 D2 0F 00 00 00 00` to execute Power ON/OFF or Sleep changes.
3. **Corrupted fixed and bitfield bytes in the state section (`ac_protocols.rs:800-830`):** Wiped upper fixed bits `0xC0` in byte 13 (`0x30`/`0x00` instead of `0xF0`/`0xC0`), mandatory bit `0x01` in byte 12, bits `0x61` in byte 10, and bit `0x80` in byte 9, and skipped `Auto2 (6)` / `Turbo (7)` fan rules.
4. **Missing `AcCommandTrigger.POWER_ON` / `POWER_OFF` propagation across Kotlin layers:** `PairDeviceViewModel`, `UniversalDeviceDispatcher`, `WidgetActionExecutor`, `AcRemoteViewModel` (OFF→ON temp/mode/fan transitions), and `RemoteToolExecutor` (OFF→ON mutation for `SAMSUNG_AC`) left triggers as `FULL_STATE`.
5. **Manual IR Lab Easy AC discovery gap:** Easy mode did not surface the native Rust `SAMSUNG_AC` 21-byte extended Power ON candidate alongside raw Flipper captures.
6. **Stale catalog metadata:** `AcProtocol.SAMSUNG_AC` and `ac-samsung-ar09` still advertised `"(14-Byte)"` instead of `21-Byte Extended Power / 14-Byte State`.

## What Changes

- **Sprint 09 (`sprint-09-samsung-ac-ir-recovery`)** delivers:
  - **`samsung-ac-ir-recovery` (`S09-01`..`S09-07`):**
    - Exact `IRremoteESP8266`-verified Samsung AC encoder in `native/ir-core/src/ac_protocols.rs` (single source of truth) emitting 3-section 21-byte (`349` pulses) extended frames for `PowerOn`, `PowerOff`, and `Sleep`, and 2-section 14-byte (`233` pulses) state frames for live adjustments, with exact `690/17844` preamble, `3086/8864` section headers, `586/1432/436` LSB-first bits, `2886` inter-section gaps, and per-section inverted popcount checksums.
    - Clean `AcCommandTrigger.POWER_ON` / `POWER_OFF` propagation in `PairDeviceViewModel`, `AcRemoteViewModel`, `UniversalDeviceDispatcher`, `RemoteToolExecutor`, and `WidgetActionExecutor`.
    - Updated `SAMSUNG_AC` metadata (`21B Extended Power / 14B State`) and Easy Mode native `SAMSUNG_AC` 21-byte test candidate in `ManualIrLabViewModel`.
    - Golden-vector Rust tests (`sendOn`, `sendOff`, `Issue1648`, `DecodeHeatSample`, `Issue734QuietSetting`, `samsung-ac-ar12k.ir POWER`, `samsung-wind-free.ir POWER`) and Kotlin unit tests covering pairing, remote, dispatcher, and bilingual AI (`"nyalakan ac samsung"`, `"turn on Samsung AC"`, `"matikan ac samsung"`).
    - Full automated verification harness and honest hardware verification reporting under `output/sprint-09/`.

## Capabilities

### New Capabilities
- `samsung-ac-ir-recovery`: Validated Samsung AC 21-byte extended Power ON/OFF/Sleep and 14-byte state frame IR encoding, trigger propagation, catalog/lab discovery, and verification harness (`S09-01`..`S09-07`).

## Impact

- Preserves JNI `ABI v1` (`abiVersion = 1`) and Room `version = 7` with zero breaking schema changes.
- Keeps Rust `native/ir-core` as the single source of truth for Samsung AC encoding, checksums, and timings (zero protocol duplication in Kotlin).
- Preserves existing LG AC (including Eco/Quiet), TV, IoT, Widgets, AI/STT, Clean Crayon UI, and `GPL-3.0-or-later` licensing.
- Physical AC response (`S09-06`) is strictly marked `BLOCKED` until observed directly on the bedroom Samsung split AC via POCO X7 Pro IR blaster.
