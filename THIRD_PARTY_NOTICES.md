# Third-Party Notices and Provenance

RemotePlus is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, Copyright (c) 2026 Adrian Syah Abidin. See [LICENSE](LICENSE).

This document lists open-source dependencies, protocol references, bundled IR profile provenance, and optional user-provided artifacts.

## 1. Application Dependencies

### Kotlin & AndroidX (Apache-2.0)
- Kotlin Standard Library & Kotlinx Coroutines (`org.jetbrains.kotlin`, `org.jetbrains.kotlinx`) — `Apache-2.0`
- Kotlinx Serialization JSON (`org.jetbrains.kotlinx:kotlinx-serialization-json`) — `Apache-2.0`
- AndroidX Core KTX, Activity Compose, Lifecycle, Navigation Compose — `Apache-2.0`
- AndroidX Jetpack Compose & Material 3 — `Apache-2.0`
- AndroidX Room (`room-runtime`, `room-ktx`, `room-compiler`, `room-testing`) — `Apache-2.0`
- AndroidX WorkManager (`work-runtime-ktx`) & Biometric (`biometric`) — `Apache-2.0`
- AndroidX DataStore Preferences (`datastore-preferences`) — `Apache-2.0`
- AndroidX DocumentFile (`documentfile`) — `Apache-2.0`
- AndroidX Test, JUnit4 extensions, Espresso — `Apache-2.0` / `EPL-1.0`

### Local AI Runtime (Apache-2.0)
- `com.google.ai.edge.litertlm:litertlm-android` (`0.13.1`) — `Apache-2.0`

### Offline QR Barcode Decoder (Apache-2.0)
- `com.google.zxing:core` (`3.5.3`) — `Apache-2.0`

### Rust Native Workspace
- `jni-sys` (`0.3.1`, locked in `native/Cargo.lock`) — `MIT OR Apache-2.0`

## 2. Protocol Specifications Referenced

Clean-room Rust encoders in `native/ir-core` (`lib.rs` and `ac_protocols.rs`, licensed `GPL-3.0-or-later`) implement public infrared modulation and frame timing specifications verified against:
- `crankyoldgit/IRremoteESP8266` (`LGPL-3.0`, https://github.com/crankyoldgit/IRremoteESP8266) — timing, bit ordering, and A/C state/checksum formats for NEC, NECext, Kaseikyo, Samsung32, Sony SIRC (12/15/20), Philips RC5/RC6, JVC, plus all 9 full-state A/C encoders (`LG 28-bit`, `Coolix 24-bit`, `Gree 64-bit`, `Daikin ARC433 35-byte`, `Panasonic 27-byte Kaseikyo`, `Mitsubishi 144-bit`, `Sharp 13-byte`, `Samsung 14-byte`, `TCL 112-bit`).

## 3. Bundled Offline IR Profiles (`CC0-1.0` — 172 Verified Assets)

All 172 `.ir` assets under `app/src/main/assets/ir/` and `core/remote/src/main/assets/ir/` originate from `Lucaslhm/Flipper-IRDB` (https://github.com/Lucaslhm/Flipper-IRDB), dedicated to the public domain under **`CC0-1.0`**. Exact upstream paths, pinned commit SHAs, and SHA-256 digests are tracked in `BundledTvCatalog` and `ExpandedIrCatalog` / `UniversalDeviceCatalog` and verified through Rust `ir_core`:

- **Starter commits (`ad169afa` / `a5aabbbd`, 2 files):**
  - `TVs/ContinentalEdison/ContinentalEdison_CELD55SQLDV24B6.ir` (`sha256: 9b6d9d22...`)
  - `TVs/Sanyo/Sanyo_ds32224.ir` (`sha256: 41c3d463...`)
- **Pinned Sprint 03 / 05 commit (`d126fb1b6f1e114c52b4a8c19839ea65e3a9c24d`, 170 deduplicated files across all Mi Remote categories including AC `.ir` packs, TV, Fan, STB, Projector, AVR, Soundbar, Smart Box, Camera, Purifier, Heater, Lighting, Mi TV, HDMI Switch, Satellite, and Home Theater):**
  - Mi TV / Mi Box (`TVs/Xiaomi/Xiaomi_TV.ir`, `Streaming_Devices/Xiaomi/Xiaomi_MiBox1.ir`)
  - TV (`TVs/LG/LG.ir`, `LG_32LF650V.ir`, `Samsung.ir`, `Samsung_AA59-00484A.ir`, `SonyTV.ir`, `Sony_Bravia.ir`, `Panasonic/N2QAYB001109_full.ir`, `Sharp/Aquos.ir`, `Philips/PhilipsTV.ir`, `Toshiba/Toshiba_50C350LC.ir`, `Hisense/Hisense_32A4HAU.ir`, `TCL/TCL_50S423.ir`)
  - Set-top Box & Satellite (`Cable_Boxes/ARRIS/ARRIS_VIP_2952_V2.ir`, `Huawei/Huawei_dn300_mgts(mts).ir`, `DVB-T/FranSat/Fransat_NewSat_Maestro.ir`, `Cable_Boxes/Humax/Humax_generic_cable_box.ir`)
  - Fan (`Fans/Acoolir/Acoolir_AC-018.ir`, `Fans/Honeywell/Honeywell_Fan_CL18PE.ir`)
  - Smart Box (`Streaming_Devices/Bqeel/Bqeel_R1-Plus.ir`, `Streaming_Devices/Roku/Roku.ir`)
  - A/V Receiver (`Audio_and_Video_Receivers/ASR/ASR_EMITTER1HD.ir`, `Denon/Denon_AVR_Receiver.ir`, `Onkyo/Onkyo.ir`)
  - DVD / Blu-ray (`DVD_Players/LG/LG_DKS-6100Q.ir`, `Philips/Philips_DVDR3475.ir`, `Brandt/Brandt_DVDP-7R.ir`)
  - Projector (`Projectors/BenQ/BenQ_TH671ST.ir`, `Epson/Epson.ir`, `Anker/NebulaMarsLite.ir`)
  - Camera (`Cameras/Canon/Canon_Camera_JJC RM-E6A.ir`, `Cameras/Nikon/Nikon.ir`)
  - Soundbar & Home Theater (`SoundBars/LG/LG_SL10YG.ir`, `Xiaomi/Xiaomi_MITVS26.ir`, `Amazon/Firetv_EVG487.ir`, `Sony/Sony_Soundbar_HT-XT3.ir`, `Audio_and_Video_Receivers/Philips/Philips_BTD2180.ir`)
  - HDMI Switch & Converter (`Miscellaneous/MonoPrice/MonoPrice-HDMI-Switch.ir`, `Converters/OSSC/OSSC.ir`)
  - Lighting (`LED_Lighting/Amazon/Amazon_LED_Lights.ir`, `LED_Lighting/ADJ/ADJ_UC-IR.ir`)
  - Air Purifier (`Air_Purifiers/Dyson/Dyson_PureCool_TP00.ir`, `Blueair/Blueair_T10i_T20i.ir`)
  - Heater / Water Heater (`Heaters/DeLonghi/Delonghi_heater.ir`, `Heaters/Blyss/BLYSS_ZE-82.ir`)

See [device-compatibility matrix documentation](output/sprint-03/revision-02/device-compatibility.md), `BundledTvCatalog.kt`, and `UniversalDeviceCatalog.kt` for complete SHA-256 verification records.

## 4. Optional User-Supplied AI Model (Not Bundled)

RemotePlus does **not** redistribute AI model weights inside source control or release APKs.

- Recommended local model: `litert-community/gemma-4-E2B-it-litert-lm` (Hugging Face, pinned revision `2e12bfd869b2962984f97a1f2a26807316d534cc`, `2,588,147,712` bytes, SHA-256 `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`).
- License: **Apache-2.0** packaging / **Gemma Terms of Use** for model weights (separate from RemotePlus's `GPL-3.0-or-later` source license).
- Distribution: Users download on-demand via RemotePlus's verified WorkManager HTTP Range downloader (`Settings` / `AI`) or import a local `.litertlm` bundle via Android's Storage Access Framework (`OpenDocument` / `RemotePlus/models/`). Users remain responsible for reviewing and complying with Gemma Terms of Use prior to download and offline use.
