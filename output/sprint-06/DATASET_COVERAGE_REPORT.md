# Sprint 06 Unified IR Dataset Coverage Report

- **Asset:** `core/remote/src/main/assets/unified_ir_catalog.db.gz` (`26.03 MB` gzipped, `98.98 MB` SQLite)
- **Accepted Deduplicated Profiles:** `12,124` community profiles (+ 15 built-in Rust stateful AC engines)
- **Rust-Validated Signals:** `458,118` (`224,618` parsed toggle/re-encodable + `233,500` raw frames across `183,652` unique waveform blobs)
- **Distinct Normalized Brands:** `2,448`
- **Deduplication Collisions Removed:** `20,217` exact SHA-256 duplicates + `467` identical signal-fingerprint duplicates
- **Invalid / Corrupted Payloads Caught by Rust Validator:** `1,110` unique failed payloads (logged in `FAILED_IMPORTS.csv`)

## Category Breakdown

| Category | Profiles |
|---|---:|
| `CUSTOM` | 5,492 |
| `TV` | 1,881 |
| `DVD_BLURAY` | 1,165 |
| `AV_RECEIVER` | 1,028 |
| `AC` | 577 |
| `PROJECTOR` | 516 |
| `FAN` | 358 |
| `SET_TOP_BOX` | 350 |
| `LIGHTING` | 173 |
| `SOUNDBAR` | 116 |
| `HDMI_SWITCH` | 95 |
| `EXT_SPEAKER` | 69 |
| `CAMERA` | 55 |
| `EXT_MONITOR` | 39 |
| `WATER_HEATER` | 34 |
| `EXT_VCR` | 26 |
| `EXT_CAR_AUDIO` | 25 |
| `EXT_VACUUM` | 25 |
| `SMART_BOX` | 22 |
| `AIR_PURIFIER` | 20 |
| `EXT_FIREPLACE` | 18 |
| `EXT_HUMIDIFIER` | 14 |
| `CHINESE_SATELLITE_TV` | 10 |
| `EXT_GAME_CONSOLE` | 8 |
| `HOME_THEATER` | 5 |
| `MI_TV_BOX` | 3 |

## Reconciliation & Coverage Summary (Actual Post-Build Counts)

| Metric | Actual Result | Notes / Verification Basis |
| :--- | :---: | :--- |
| Total dataset/reference/exclusion entries audited | `23` | `10` ingested dataset repos + `4` verified code/encoder refs (`IRremoteESP8266`, `IR-Remote`, `flipper_ac`, `SwiftRemote`) + `9` excluded dataset entries |
| Total eligible dataset repositories ingested | `10` | Audited under `MIT`, `CC0-1.0`, or `GPL-3.0-or-later` (`flipperdevices/IRDB`, `Lucaslhm/Flipper-IRDB`, `smartHomeHub/SmartIR`, etc.) |
| Unique accepted remote profiles (`profiles` table) | `12,124` | Plus `19` curated native AC entries backed by `15` clean-room stateful Rust encoders (`+ 172` legacy `.ir` assets) |
| Unique `(brand, model)` combinations | `10,800` | Preserves distinct regional/signal variants (`12,124` profiles across `10,800` `(brand, model)` pairs) |
| Duplicate profiles removed (`dedup_skipped`) | `20,684` | `20,217` exact file SHA-256 duplicates + `467` identical signal-fingerprint duplicates |
| Signal/file validation failures logged (`FAILED_IMPORTS.csv`) | `3,196` rows (`156` files) | Caught by Rust `ir-core` (`1,110` unique payloads + `4` SmartIR JSON parse errors) |
| Non-IR RF / unlicensed / empty exclusions (`EXCLUDED_PROFILES.csv`) | `6,775` rows (`711` items) | Includes `79` RF packets (`0xB2/0xB1/0x78/0x79/0x24`), `6,004` invalid SmartIR payloads, `137` param-only Girr, `9` excluded repo entries |
| Unique device categories (`categories` table) | `26` | Dynamic category mapping covering all Mi Remote categories + extended appliances |
| Unique normalized brands (`brands` table) | `2,448` | Aliases indexed via normalized `search_text` and `aliases_text` |
| Rust-validated IR signals (`profile_signals`) | `458,118` | `224,618` parsed compact + `233,500` raw across `183,652` unique frame blobs |
| Distinct protocols (`signal` + `ac_protocols`) | `18` manifest tags / `15` AC engines | `72` protocol summary variants in catalog + `15` stateful Rust AC encoders |
| Physical hardware verified profiles (`POCO X7 Pro`) | `Transmitted (ConsumerIrManager)` | Android hardware IR emission verified (`30–56 kHz`, `LG2` & `Sanyo` JNI); external target appliance reception `BLOCKED` |
| Final offline SQLite catalog size | `27,289,761` B gz (`103,784,448` B SQLite) | Packaged cleanly in `core/remote/src/main/assets/unified_ir_catalog.db.gz` |
| Final R8 Release / Debug APK size | `87,131,805` B Rel / `113,381,376` B Dbg | Includes both `unified_ir_catalog.db.gz` (`~26 MiB`) and `unified_iot_catalog.db.gz` (`~2.9 MiB`) |

## Top Rust Validation Rejections

| Error | Unique Payloads |
|---|---:|
| `CommandOutOfRange` | 392 |
| `InvalidHexBytes` | 370 |
| `AddressOutOfRange` | 162 |
| `FrameTooLong` | 156 |
| `InvalidTimingValue` | 26 |
| `UnsupportedProtocol` | 3 |
| `InvalidTimingsCount` | 1 |
