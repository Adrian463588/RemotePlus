# Sprint 06 Unified IR Dataset Sources & Provenance

## Ingested Open-Source Datasets (License-Audited & GPL-3.0 Compatible)

| Repository | Commit SHA | License (SPDX) | Accepted Profiles | URL |
|---|---|---|---:|---|
| `flipperdevices/IRDB` | `f7b15366521c` | `MIT` | 3,382 | https://github.com/flipperdevices/IRDB |
| `Lucaslhm/Flipper-IRDB` | `d126fb1b6f1e` | `CC0-1.0` | 8,221 | https://github.com/Lucaslhm/Flipper-IRDB |
| `Natrinicle/remote_codes` | `464c00d469e7` | `CC0-1.0` | 6 | https://github.com/Natrinicle/remote_codes |
| `UberGuidoZ/Flipper` | `95a78f91d1d7` | `GPL-3.0-or-later` | 6 | https://github.com/UberGuidoZ/Flipper |
| `jfletchernsi/flipper-irdb` | `863686982b60` | `CC0-1.0` | 6 | https://github.com/jfletchernsi/flipper-irdb |
| `UberGuidoZ/Flipper-IRDB` | `c33f37e6f758` | `CC0-1.0` | 0 | https://github.com/UberGuidoZ/Flipper-IRDB |
| `smartHomeHub/SmartIR` | `3dca407e3c47` | `MIT` | 477 | https://github.com/smartHomeHub/SmartIR |
| `tonyperkins/smartir` | `5ccd3448add8` | `MIT` | 8 | https://github.com/tonyperkins/smartir |
| `ianchi/remotecodes` | `eb1865c14b3a` | `MIT` | 1 | https://github.com/ianchi/remotecodes |
| `bengtmartensson/GirrLib` | `9c1ddcf3a51e` | `CC0-1.0` | 17 | https://github.com/bengtmartensson/GirrLib |

## Clean-Room Engine & Architecture References (Not Redistributed Data)

| Repository | License | Role |
|---|---|---|
| `crankyoldgit/IRremoteESP8266` | `LGPL-2.1` | Clean-room stateful AC protocol timings, checksum, and bit-layout reference (Rust `ac_protocols.rs`). |
| `rdevz-ph/IR-Remote` | `MIT` | Android ConsumerIrManager encoder reference (verified MIT; Rust engine owns encoding in RemotePlus). |
| `xMasterX/flipper_ac` | `MIT` | Flipper Zero AC controller app reference (`sokogen/flipperzero-htw-ac-remote` fork; verified MIT, C app rather than `.ir` dataset repo). |
| `remote-ledger/SwiftRemote` | `GPL-3.0-or-later` | Architecture & IR importer reference only (`test/fixtures/ledger_api` excluded for unverified upstream SQL dump mix). |
