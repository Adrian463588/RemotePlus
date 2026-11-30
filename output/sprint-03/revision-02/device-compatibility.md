# RemotePlus Device & Protocol Compatibility Matrix (Sprint 03 Revision 02)

## 1. Clean-Room Rust Stateful A/C Protocols (`native/ir-core/src/ac_protocols.rs`)

All 9 encoders run in `#![forbid(unsafe_code)]` Rust via `nativeEncodeAcStateV2` (`38,000 Hz`, `<= 1,024` timings, `< 2,000,000 µs`):

| Protocol (`AcProtocol`) | Temp Range | Catalog Models | Highlighted Capabilities |
|---|---:|---|---|
| `LG_28BIT` | `16–30 °C` | `ac-lg-standard-28`, `ac-lg-inverter-dual` | Modes Cool/Heat/Dry/Auto/Fan, 4 Fans, V/H Swing, Direction, Sleep, Turbo, LED |
| `COOLIX_24BIT` | `17–30 °C` | `ac-coolix-midea-24`, `ac-toshiba-coolix-24` | Midea/Coolix/Toshiba compatible complementary checksum, V/H Swing, Sleep, Turbo, LED |
| `GREE_64BIT` | `16–30 °C` | `ac-gree-yaw1f-64`, `ac-gree-universal-64` | 64-bit block checksum, Timer, Sleep, Turbo, Eco, Display LED |
| `DAIKIN_ARC` | `18–30 °C` | `ac-daikin-arc433`, `ac-daikin-ftxm` | ARC433 35-byte multi-frame, V/H Swing, Timer, Turbo, Eco, Quiet |
| `PANASONIC_AC` | `16–30 °C` | `ac-panasonic-dke` | 27-byte Kaseikyo checksum, V/H Swing, Direction, Timer, Turbo, Quiet |
| `MITSUBISHI_144` | `16–31 °C` | `ac-mitsubishi-144` | 144-bit double frame, V/H Swing, Direction, Timer, Eco |
| `SHARP_AC` | `15–30 °C` | `ac-sharp-a907` | 13-byte XOR checksum, Cool/Heat/Dry/Auto, Timer, Turbo |
| `SAMSUNG_AC` | `16–30 °C` | `ac-samsung-ar09` | 14-byte parity checksum, V/H Swing, Sleep, Turbo, Eco, Quiet, LED |
| `TCL_112` | `16–31 °C` | `ac-tcl-tac112`, `ac-hisense-tcl112` | 112-bit checksum, Full feature set (Modes, Fans, V/H Swing, Direction, Timer, Turbo, Eco, Quiet, LED) |

---

## 2. Bundled `CC0-1.0` Flipper-IRDB Profiles (`48` Verified `.ir` Assets)

- **Starter Baseline (`ad169afa` / `a5aabbbd`, 2 profiles):** Continental Edison `CELD55SQLDV24B6`, Sanyo `DS32224` (`BundledTvCatalog`).
- **Sprint 03 Expansion (Pinned commit `d126fb1b6f1e114c52b4a8c19839ea65e3a9c24d`, 46 profiles in `UniversalDeviceCatalog`):**
  - `MI_TV_BOX`: Xiaomi Mi TV Series, Xiaomi Mi Box 1 / S
  - `TV`: LG (2), Samsung (2), Sony (2), Panasonic N2QAYB001109 (`Kaseikyo`), Sharp Aquos, Philips Ambilight (`RC6`), Toshiba 50C350LC, Hisense 32A4HAU, TCL 50S423
  - `SET_TOP_BOX` & `CHINESE_SATELLITE_TV`: ARRIS VIP 2952 V2, Huawei DN300 IPTV, Fransat NewSat Maestro, Humax Generic Receiver
  - `FAN`: Acoolir AC-018, Honeywell CL18PE
  - `SMART_BOX`: Bqeel R1 Plus, Roku Streaming IR
  - `AV_RECEIVER`: ASR Emitter 1 HD, Denon AVR, Onkyo TX AVR
  - `DVD_BLURAY`: LG DKS-6100Q, Philips DVDR3475, Brandt DVDP-7R
  - `PROJECTOR`: BenQ TH671ST, Epson 3LCD, Anker Nebula Mars Lite
  - `CAMERA`: Canon JJC RM-E6A, Nikon ML-L3
  - `SOUNDBAR` & `HOME_THEATER`: LG SL10YG, Xiaomi Mi TV Soundbar S26, Amazon FireTV EVG487, Sony HT-XT3 (`SIRC15/20`), Philips BTD2180
  - `HDMI_SWITCH`: Monoprice HDMI Switch, OSSC Converter
  - `LIGHTING`: Generic/Amazon RGB LED Strip, ADJ UC-IR
  - `AIR_PURIFIER`: Dyson Pure Cool TP00, Blueair T10i/T20i
  - `WATER_HEATER`: DeLonghi Tower Heater, Blyss ZE-82 Heater

Every `.ir` asset undergoes runtime SHA-256 verification against pinned hashes in `BundledTvCatalog` / `UniversalDeviceCatalog` and protocol/raw validation in `native/ir-core`.

---

## 3. Physical Emitter & Protocol Engine Verification

- **Native Decoders Supported:** `NEC`, `NECext`, `Kaseikyo`, `Samsung32`, `Sony SIRC (12/15/20)` (minimum 3-frame IR burst repetition aligned with Sony spec), `Philips RC5 / RC6`, `JVC`, plus bounded `Raw` (`<= 1,024` pulses).
- **Verified Phone Emitter (`POCO X7 Pro`, Android 16):** `30,000`, `33,000`, `36,000`, `38,000`, `40,000`, and `56,000` Hz discrete intervals.
