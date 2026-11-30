# Sprint 06 Dataset License & Compliance Report

RemotePlus is distributed under `GPL-3.0-or-later`. Every ingested external IR database was audited before packaging; incompatible or unlicensed sources were strictly excluded.

## Compatible & Included Sources

| Source | SPDX | Compatibility Status | Attribution Included in SQLite & Notices |
|---|---|---|---|
| `flipperdevices/IRDB` | `MIT` | PASS (`GPL-3.0` compatible) | Yes |
| `Lucaslhm/Flipper-IRDB` | `CC0-1.0` | PASS (`GPL-3.0` compatible) | Yes |
| `Natrinicle/remote_codes` | `CC0-1.0` | PASS (`GPL-3.0` compatible) | Yes |
| `UberGuidoZ/Flipper` | `GPL-3.0-or-later` | PASS (`GPL-3.0` compatible) | Yes |
| `jfletchernsi/flipper-irdb` | `CC0-1.0` | PASS (`GPL-3.0` compatible) | Yes |
| `UberGuidoZ/Flipper-IRDB` | `CC0-1.0` | PASS (`GPL-3.0` compatible) | Yes |
| `smartHomeHub/SmartIR` | `MIT` | PASS (`GPL-3.0` compatible) | Yes |
| `tonyperkins/smartir` | `MIT` | PASS (`GPL-3.0` compatible) | Yes |
| `ianchi/remotecodes` | `MIT` | PASS (`GPL-3.0` compatible) | Yes |
| `bengtmartensson/GirrLib` | `CC0-1.0` | PASS (`GPL-3.0` compatible) | Yes |

## Excluded Sources (Audited & Rejected)

| Source | License / Issue | Exclusion Reason |
|---|---|---|
| `0xMartin/IRShark` | `PolyForm-Noncommercial-1.0.0` | GPL-3.0-or-later incompatible (noncommercial clause). |
| `probonopd/irdb` | `Custom-Restricted` | Non-free custom conditions #1 (mandatory notification) & #3 (hardware unit cap) incompatible with GPL-3.0. |
| `probonopd/lirc-remotes` | `NO_TOP_LICENSE_FILE` | No repository-level license declaring redistribution grant. |
| `xMasterX/flipper_ac` | `MIT` (App Code, Not IRDB) | Audited MIT Flipper Zero C AC controller app (`sokogen` fork); not a `.ir` database repo (clean-room Rust `ac_protocols.rs` implements AC engines). |
| `rdevz-ph/IR-Remote` | `MIT` (App Reference) | Audited MIT Android encoder reference; no separate static dataset redistributed. |
| `albertnis/stateful-ir-codes` | `NO_LICENSE_FILE` | No license file present in repository. |
| `openinfrared/database` | `GPL-2.0-only-ambiguous` | README states 'GPLv2' without 'or any later version' + Windows reserved path Other/rca/aux.json. |
| `remote-ledger/SwiftRemote/test/fixtures/ledger_api` | `Unverified-Mixed-Dump` | Derived from legacy irblaster.sqlite dump without per-record open license audit. |
| `remote-ledger.github.io/app/v1/` | `HTTP-404` | Published static JSON endpoint unavailable (404 Not Found). |
| `hifi-remote.com/forums/` | `HTTP-403` | Anti-bot / access restriction blocking automated retrieval. |
| `irdb.tih.tw / irdb.globalcache.com / remotecentral.com` | `Proprietary / Unlicensed` | Commercial ToS or missing permissive/copyleft open distribution license. |
