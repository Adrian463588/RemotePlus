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
- `crankyoldgit/IRremoteESP8266` (`LGPL-3.0`, https://github.com/crankyoldgit/IRremoteESP8266) — timing, bit ordering, and A/C state/checksum formats for NEC, NECext, NEC42, NEC42ext, LG32, Pioneer, RCA, Denon, Sanyo, Pronto Hex, Kaseikyo, Samsung32, Sony SIRC (12/15/20), Philips RC5/RC5X/RC6, JVC, plus all **15** full-state A/C encoders (`LG 28-bit`, `LG2 Dual Inverter 28-bit 3200/9900 us`, `Coolix 24-bit`, `Midea 48-bit`, `Gree 64-bit`, `Kelvinator 64-bit`, `Daikin ARC433 35-byte`, `Daikin2`, `Panasonic 27-byte Kaseikyo`, `Mitsubishi 144-bit`, `Sharp 13-byte`, `Samsung 14-byte`, `TCL 112-bit`, `Haier 9-byte`, `Fujitsu 16-byte`).

## 3. Bundled Offline IR Profiles & Unified SQLite Catalog

1. **Legacy Bundled `.ir` Starter & Expanded Assets (`CC0-1.0` — 172 Verified Assets)** under `app/src/main/assets/ir/` and `core/remote/src/main/assets/ir/` (`Lucaslhm/Flipper-IRDB`, `CC0-1.0`, commits `ad169afa`, `a5aabbbd`, `d126fb1b6f1e114c52b4a8c19839ea65e3a9c24d`).
2. **Prebuilt Unified IR SQLite Catalog (`core/remote/src/main/assets/unified_ir_catalog.db.gz`)**: **12,124** deduplicated profiles (**458,118** Rust-validated signals across **2,448** brands) built deterministically via `tools/build_unified_ir_db.py` from 10 audited `GPL-3.0-or-later`-compatible repositories:
   - `flipperdevices/IRDB` (`MIT`, commit `f7b15366`) — 3,382 profiles
   - `Lucaslhm/Flipper-IRDB` (`CC0-1.0`, commit `d126fb1b`) — 8,221 profiles
   - `smartHomeHub/SmartIR` (`MIT`, commit `3dca407e`) — 477 profiles
   - `bengtmartensson/GirrLib` (`CC0-1.0`, commit `9c1ddcf3`) — 17 profiles
   - `tonyperkins/smartir` (`MIT`, commit `5ccd3448`) — 8 profiles
   - `Natrinicle/remote_codes` (`CC0-1.0`, commit `464c00d4`) — 6 profiles
   - `UberGuidoZ/Flipper` (`GPL-3.0-or-later`, commit `95a78f91`) — 6 profiles
   - `jfletchernsi/flipper-irdb` (`CC0-1.0`, commit `86368698`) — 6 profiles
   - `ianchi/remotecodes` (`MIT`, commit `eb1865c1`) — 1 profile
   - `UberGuidoZ/Flipper-IRDB` (`CC0-1.0`, commit `c33f37e6`) — forked delta checked (`0` unique non-duplicate profiles added)
   - Incompatible/unlicensed datasets (`0xMartin/IRShark` PolyForm Noncommercial, `probonopd/irdb` custom restrictions, `probonopd/lirc-remotes` no license, `albertnis/stateful-ir-codes` no license, `openinfrared/database` ambiguous GPLv2-only) were audited and strictly excluded (`output/sprint-06/DATASET_LICENSE_REPORT.md`).

## 3A. Bundled Offline Smart Home IoT Schema Catalog (`unified_iot_catalog.db.gz`)

**9,097** verified local IoT device profiles (**38,454** entities/DPs across **1,840** manufacturers) packaged in `core/iot/src/main/assets/unified_iot_catalog.db.gz` via `tools/build_unified_iot_db.py` from 11 audited `GPL-3.0-or-later`-compatible sources:
- `Koenkk/zigbee-herdsman-converters` (`MIT`, `0d298966`) — 4,777 profiles
- `make-all/tuya-local` (`MIT`, `9f3493f0`) — 1,786 profiles
- `al-one/hass-xiaomi-miot` (`Apache-2.0`, `8ac4df70`) — 1,137 profiles
- `OpenBekenIOT/webapp` (`CC-BY-4.0`, `38f0ae78`) — 926 profiles
- `home-assistant-libs/aioshelly` (`Apache-2.0`, `1491f380`) — 157 profiles
- `python-kasa/python-kasa` (`GPL-3.0-or-later`, `84eacf43`) — 145 profiles
- `AlexxIT/SonoffLAN` (`MIT`, `5f376c25`) — 122 profiles
- `RemotePlus Clean-Room Standard Registry` (`GPL-3.0-or-later`, `cleanroom-v7`) — 24 profiles
- `jasonacox/tinytuya` (`MIT`, `e5ca5a7d`) — 12 profiles
- `home-assistant/core` (`Apache-2.0`, `caea9f80`) — 6 profiles
- `gtbuchanan/tuya-local-devices` (`MIT`, `4a7cdaec`) — 5 profiles
- Strictly excluded: `XiaoMi/ha_xiaomi_home` (Home-Assistant-only / non-commercial restriction), `blakadder/templates` (`EPL-2.0` without GPL Secondary License clause), `project-chip/connectedhomeip` XML (CSA restrictive redistribution notice), `dulfer/localtuya-device-datapoints` & `prolife86/LocalTuya-Templates` (no license). See `output/sprint-07/LICENSE_REPORT.md`.

All source/license metadata is also surfaced dynamically inside the Android UI (**Settings → Open-source licenses & notices**).

## 4. Optional User-Supplied AI Models & Google AI Edge Gallery (Not Bundled)

RemotePlus does **not** redistribute AI model weights inside source control or release APKs.

- Default local model: `litert-community/gemma-4-E2B-it-litert-lm` (Hugging Face, pinned revision `2e12bfd869b2962984f97a1f2a26807316d534cc`, `2,588,147,712` bytes, SHA-256 `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c`).
- Multi-model SAF library: Users may also select alternative `.litertlm` files (e.g., Gemma 3n, Qwen, or models exported from an installed **Google AI Edge Gallery** `com.google.ai.edge.gallery` workspace) via SAF (`RemotePlus/models/` or external user-granted SAF folders) or connect to an optional local loopback (`http://127.0.0.1:8080/v1`) OpenAI-compatible runtime.
- License: **Apache-2.0** packaging / **Gemma Terms of Use** or respective model license (separate from RemotePlus's `GPL-3.0-or-later` source license).
- Distribution: Users download on-demand via RemotePlus's verified WorkManager HTTP Range downloader (`Settings` / `AI`) or import a local `.litertlm` bundle via Android Storage Access Framework (`OpenDocument` / `OpenDocumentTree`). Users remain responsible for reviewing and complying with applicable model Terms of Use prior to download and offline use.
