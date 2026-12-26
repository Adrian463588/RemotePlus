# Sprint 09 — Samsung AC Golden-Vector & Timing Diff

Reference specifications:
- `IRremoteESP8266` (`src/ir_Samsung.h`, `src/ir_Samsung.cpp`, `test/ir_Samsung_test.cpp`)
- Bundled CC0 Flipper captures (`core/remote/src/main/assets/ir/ac/samsung-ac-ar12k.ir`, `samsung-wind-free.ir`)

## 1. Frame Structure & Pulse Timing Diff

| Parameter | Before (`d54e314`, broken) | After (Sprint 09, fixed) | Reference (`IRremoteESP8266`) |
| :--- | :--- | :--- | :--- |
| Carrier frequency | `38,000 Hz` | `38,000 Hz` | `38,000 Hz` |
| Frame preamble | Repeated `690 / 17,844 µs` per section | Single `690 / 17,844 µs` at start | `kSamsungAcHdrMark=690`, `kSamsungAcHdrSpace=17844` |
| Section header | **Missing** | `3,086 / 8,864 µs` before each section | `kSamsungAcSectionMark=3086`, `kSamsungAcSectionSpace=8864` |
| Bit mark / 0 / 1 space | `586 / 436 / 1,432 µs` (LSB-first) | `586 / 436 / 1,432 µs` (LSB-first) | `586 / 436 / 1432 µs` (LSB-first) |
| Section footer / gap | `586 / 2,886 µs` | `586 / 2,886 µs` | `kSamsungAcBitMark=586`, `kSamsungAcSectionGap=2886` |
| Power ON/OFF frame | 14 bytes (2 sections, `231` pulses) | **21 bytes (3 sections, `349` pulses)** | `kSamsungAcExtendedStateLength = 21` (`349` pulses) |
| Live state update | 14 bytes (2 sections, `231` pulses) | **14 bytes (2 sections, `233` pulses)** | `kSamsungAcStateLength = 14` (`233` pulses) |

## 2. Byte-Level State Section Diff

| Byte (14B index / 21B index) | Before (broken) | After (fixed) | Impact |
| :--- | :--- | :--- | :--- |
| Byte 9 / 16 (`Swing`, `SumUpper`) | `(state[9] & 0x0F) \| (swing << 4)` | `0x80 \| (swing << 4) \| (sum >> 4)` | Restores mandatory bit 7 (`0x80`) |
| Byte 10 / 17 (`FanSpecial`, `Display`) | `(special << 1) \| (display << 4)` | `0x61 \| (special << 1) \| (display << 4)` | Restores mandatory bits `0x61` (`0x71` with Display ON) |
| Byte 12 / 19 (`Mode`, `Fan`) | `(fan << 1) \| (mode << 4)` | `0x01 \| (fan << 1) \| (mode << 4)` + `Auto2=6`, `Turbo=7` | Restores mandatory bit `0x01` & Auto/Turbo fan rules |
| Byte 13 / 20 (`Power2`) | `0x30` (ON) / `0x00` (OFF) | `0xC0 \| (power ? 0x30 : 0x00)` (`0xF0` / `0xC0`) | Restores mandatory upper fixed bits `0xC0` |

## 3. Verified Golden Vectors (Rust `cargo test`)

All decoded directly from generated microsecond pulse trains (`decode_samsung_ac_sections` verifies preamble, section headers, bit timings, footer, gap, and per-section inverted popcount checksum):

| Vector | Trigger | Pulses | Decoded Hex Sections | Status |
| :--- | :--- | :--- | :--- | :--- |
| `IRremoteESP8266 sendOn` (24°C Cool Auto SwingOff) | `PowerOn` | `349` | `02 92 0F 00 00 00 F0 \| 01 D2 0F 00 00 00 00 \| 01 E2 FE 71 80 11 F0` | PASS |
| `IRremoteESP8266 Issue1648 onState` (25°C Cool Low) | `PowerOn` | `349` | `02 92 0F 00 00 00 F0 \| 01 D2 0F 00 00 00 00 \| 01 C2 FE 71 90 15 F0` | PASS |
| `samsung-ac-ar12k.ir POWER` (24°C Cool Auto SwingV) | `PowerOn` | `349` | `02 92 0F 00 00 00 F0 \| 01 D2 0F 00 00 00 00 \| 01 02 AF 71 80 11 F0` | PASS |
| `samsung-wind-free.ir POWER` (24°C Cool Med SwingOff) | `PowerOn` | `349` | `02 92 0F 00 00 00 F0 \| 01 D2 0F 00 00 00 00 \| 01 D2 FE 71 80 19 F0` | PASS |
| `IRremoteESP8266 sendOff` (24°C Cool Auto SwingOff) | `PowerOff` | `349` | `02 B2 0F 00 00 00 C0 \| 01 D2 0F 00 00 00 00 \| 01 02 FF 71 80 11 C0` | PASS |
| `IRremoteESP8266 Issue1648 expectedState` (Off 24°C Cool Low SwingV) | `PowerOff` | `349` | `02 B2 0F 00 00 00 C0 \| 01 D2 0F 00 00 00 00 \| 01 12 AF 71 80 15 C0` | PASS |
| `IRremoteESP8266 DecodeHeatSample` (17°C Heat Auto SwingV) | `FullState` | `233` | `02 92 0F 00 00 00 F0 \| 01 02 AF 71 10 41 F0` | PASS |
| `IRremoteESP8266 Issue734QuietSetting` (16°C Cool Auto QuietOn) | `FullState` | `233` | `02 82 0F 00 00 20 F0 \| 01 F2 FE 71 00 11 F0` | PASS |
