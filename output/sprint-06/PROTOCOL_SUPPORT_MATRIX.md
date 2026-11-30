# Sprint 06 IR Protocol Support Matrix

## Consumer & Discrete Parsed Protocols (`ir-core` Rust Engine)

| Protocol | Carrier (Hz) | Timing / Frame Spec | Toggle Bit Support | Verified Catalog Signals | Status |
|---|---:|---|---|---:|---|
| `NEC` | 38,000 | 9000/4500, 32-bit LSB | N/A | 39,979 | Rust Validated & Encoded |
| `NECext` | 38,000 | 9000/4500, 16+16-bit LSB | N/A | 156,243 | Rust Validated & Encoded |
| `NEC42` | 38,000 | 9000/4500, 42-bit (13+13+8+8) LSB | N/A | 2,069 | Rust Validated & Encoded |
| `NEC42ext` | 38,000 | 9000/4500, 42-bit (26+16) LSB | N/A | 29 | Rust Validated & Encoded |
| `Samsung32` | 38,000 | 4480/4480, 32-bit LSB | N/A | 9,018 | Rust Validated & Encoded |
| `SIRC / SIRC15 / SIRC20` | 40,000 | 2400/600, 12/15/20-bit LSB x3 burst | N/A | 5,958 | Rust Validated & Encoded |
| `RC5 / RC5X` | 36,000 | Manchester T=889us, S2 field bit | Alternating T-bit | 15,081 | Rust Validated & Encoded |
| `RC6` | 36,000 | Mode 0 6T/2T + 2T trailer | Alternating T-bit | 3,080 | Rust Validated & Encoded |
| `JVC` | 38,000 | 8400/4200 + repeat frame | N/A | 0 | Rust Validated & Encoded |
| `Kaseikyo` | 38,000 | 3456/1728, 48-bit Panasonic | N/A | 3,940 | Rust Validated & Encoded |
| `RCA` | 38,000 | 4000/4000, 24-bit LSB | N/A | 1,146 | Rust Validated & Encoded |
| `Pioneer` | 40,000 | 8500/4225, 32-bit x2 + 26ms gap | N/A | 590 | Rust Validated & Encoded |
| `Flipper Raw` | 10k-1M | Microsecond mark/space validated <=1024 | N/A | 144,584 | Rust Validated |
| `Broadlink Base64 (0x26 IR)` | 38,000 | Decoded `0x26` ticks (`32.84us`) (`0xB2/0xD7/0xD8` RF excluded) | N/A | 87,191 | Rust Validated |
| `Pronto Hex / Girr Raw / ESPHome` | Variable | Pronto `0000` & Girr `<raw>` validated via `ir-core` | N/A | 4,394 | Rust Validated |

## Stateful Full-State AC Protocols (`ir-core::ac_protocols` ID 0..14)

| ID | Enum | Brands Covered | Preamble / Spec |
|---:|---|---|---|
| 0 | `Lg28` | LG Classic / GE6711 / Standard Split | 8500/4250 us, mark 550, 28-bit MSB + nibble checksum |
| 9 | `Lg2Dual28` | LG Dual Inverter / AKB74955603 / AKB75215403 | 3200/9900 us, mark 480, 28-bit MSB + nibble checksum |
| 1 | `Coolix24` | Midea Coolix / Toshiba Coolix / Sharp Coolix | 4692/4416 us, 24-bit byte+complement |
| 2 | `Gree64` | Gree / Cooper&Hunter / Tosot / Sinclair | 9000/4500 us, 64-bit LSB + nibble checksum |
| 3 | `DaikinArc` | Daikin ARC433 / Inverter Split | 3-frame (5B+8B+19B) + byte-sum checksum |
| 4 | `PanasonicAc` | Panasonic RKR / NKE / DKE | 27-byte Kaseikyo dual-frame + byte-sum |
| 5 | `Mitsubishi144` | Mitsubishi Electric KM/MSZ | 18-byte x2 + byte-sum |
| 6 | `SharpAc` | Sharp Plasmacluster J-Tech | 13-byte LSB + XOR nibble checksum |
| 7 | `SamsungAc` | Samsung AR / Wind-Free | 14-byte dual-section + bitcount checksum |
| 8 | `Tcl112` | TCL / Hisense TAC | 14-byte LSB + checksum |
| 10 | `Midea48` | Midea / Kaysun / Comfee / Lennox | 4480/4480 us, 48-bit MSB + inverted repeat + rev8 checksum |
| 11 | `HaierAc` | Haier HSU07 / Aqua AC | 3000/3000 + 3000/4300, 9-byte MSB + sum mod 256 |
| 12 | `ToshibaAc` | Toshiba RAS / Remote A/B | 4400/4300, 9B/10B MSB + XOR checksum |
| 13 | `FujitsuAc` | Fujitsu / OGeneral AR-RAH2E | 3324/1574, 16B long / 7B short LSB + complement checksum |
| 14 | `Kelvinator64` | Kelvinator / Gree OEM | 9010/4505, dual-block LSB + nibble checksum |
