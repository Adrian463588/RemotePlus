## Why

User testing, live device inspection on physical **POCO X7 Pro (`2412DPC0AG`, Android 16)**, and deep codebase audits identified four remaining structural gaps in `v0.5.0`:

1. **Limited IR Preset Coverage & Identical LG Dual Inverter Encoders (`P0`):** `LG AC` currently exposes only 4 profiles (`2` native entries both sharing identical `8500/4250 µs` `LG_28BIT` header timings without `LG2` `3200/9900 µs` Dual Inverter timings, plus `2` of `9` `Flipper-IRDB/ACs/LG/` files). Across all categories, RemotePlus bundles only `172` `.ir` assets in `ExpandedIrCatalog` instead of recursively ingesting, license-validating, normalizing, deduplicating, and indexing all compatible open-source datasets into an offline prebuilt SQLite catalog.
2. **Cluttered Home & Duplicated Add-Device Navigation (`P0`):** `Home` stacks 13+ vertical blocks (redundant room filter & search bars, full-width Add button alongside saved devices, diagnostic IR/ABI panels cluttering the bottom, multiple summary cards), while `AddDeviceScreen` duplicates `Popular brands` above `All brands` chips instead of Mi Remote's 3-step `Category Grid -> Clean Single Brand Selector -> Guided Test` and Tuya/Hemma's clean 2-col dashboard.
3. **Edge Gallery Multi-Model & SAF Folder Reuse Gaps (`P0`):** `SafModelManager` locks auto-discovery to a single filename (`gemma-4-E2B-it.litertlm`), rejects alternative models (e.g., `Gemma 3n`, `Qwen`, custom `.litertlm` filenames exported from installed `com.google.ai.edge.gallery`), and lacks an optional local OpenAI-compatible HTTP API Server client (`Edge Gallery` API Server / `litert-lm serve` over `127.0.0.1` or RFC1918 LAN) connected to RemotePlus's 31 deterministic tools.
4. **Remaining Runtime Permission & Asset Integrity Audits (`P1`)**: Every runtime permission (`RECORD_AUDIO`, `POST_NOTIFICATIONS`, `BLUETOOTH_SCAN/CONNECT`, `NEARBY_WIFI_DEVICES`, `CAMERA`, `BiometricPrompt`, `SCHEDULE_EXACT_ALARM`), Bluetooth-OFF recovery, ZIP-bomb safe multi-file `.ir` import/export, `network_security_config` loopback HTTP allowance, and updated `AGENTS.md` / `README.md` need full end-to-end hardening.

## What Changes

- **Sprint 06 (`sprint-06-unified-ir-edge-ai-redesign`)** implements:
  - **`unified-ir-database` (`FR-601..FR-604`):** Reproducible build-time dataset pipeline (`tools/build_unified_ir_db.py`) performing recursive discovery, license gating, normalization, deduplication, and prebuilt gzipped indexed SQLite generation (`unified_ir_catalog.db.gz`) across eligible audited repositories (`Lucaslhm/Flipper-IRDB`, `UberGuidoZ/Flipper-IRDB`, `flipperdevices/IRDB`, `UberGuidoZ/Flipper/Infrared`, `jfletchernsi/flipper-irdb`, `Natrinicle/remote_codes`, `smartHomeHub/SmartIR`, `tonyperkins/smartir-code-aggregator`, `ianchi/remotecodes`, `rdevz-ph/IR-Remote`, `bengtmartensson/GirrLib`, `remote-ledger/SwiftRemote`), strict exclusion logging for incompatible licenses (`probonopd/irdb`, `0xMartin/IRShark` PolyForm Noncommercial, GPLv2-only / unlicensed sources), lazy indexed SQLite queries keeping user Room `v6` devices isolated, dynamic categories/brands/aliases/pagination, and secure single/multi-`.ir`/SAF-folder/ZIP import & `.ir` export.
  - **`ir-engine-ac` (`FR-605..FR-607`):** Clean-room Rust stateful `LG2_28BIT` Dual Inverter AC encoder (`3200/9900 µs` header) + expanded stateful AC encoders (`Midea 48-bit`, `Fujitsu`, `Haier`, `Toshiba`, `Daikin2`, `Kelvinator`) + extended parsed consumer IR protocol encoders (`NEC42`, `NEC42ext`, `LG32`, `Pioneer`, `RCA`, `Denon`, `Sanyo`, `RC5X`, `Pronto Hex`), toggle bit & bounded repeat handling.
  - **`edge-gallery-saf` (`FR-608..FR-609`):** Complete SAF workspace persistence + multi-model scanner across `RemotePlus/models/` and user-granted external SAF folders (Gemma 4 E2B IT, Gemma 3n, Qwen `.litertlm` model switcher), Google AI Edge Gallery package detection/launch (`<queries>`), and optional local OpenAI-compatible HTTP client (`127.0.0.1` / RFC1918 LAN) driving RemotePlus's 31 local tools.
  - **`ui-redesign-and-permissions` (`FR-610..FR-612`):** FigCraft-prototyped Clean Crayon overhaul across `Home`, 3-step `Add Device`, `Pair Device`, dynamic capability-driven `Remote` views (TV/STB/Audio/AC/Other), `Energy`, `Smart`, `AI`, and `Settings` (relocating hardware/engine diagnostics cleanly into Settings + Dataset Attributions viewer), zero force-close Android 16 permission audit, and updated `AGENTS.md` + `README.md`.

## Capabilities

### New Capabilities
- `unified-ir-database`: Audited prebuilt indexed SQLite IR catalog (`core/remote/src/main/assets/unified_ir_catalog.db.gz`), isolated from user Room data, with multi-format import/export and attribution registry (`FR-601..FR-604`).
- `ir-engine-ac`: Expanded Rust clean-room stateful AC (`LG2` Dual Inverter, Midea, Fujitsu, Haier, Toshiba, Daikin2, Kelvinator) and consumer IR protocol encoders (`FR-605..FR-607`).
- `edge-gallery-saf`: Multi-model SAF library, Google AI Edge Gallery handoff & model reuse, and optional local Edge Gallery / `litert-lm serve` API client (`FR-608..FR-609`).
- `ui-redesign-and-permissions`: Clean Crayon UI/UX navigation (Mi Remote + Tuya / Hemma hierarchy via FigCraft) and full runtime permission/lifecycle hardening (`FR-610..FR-612`).

## Impact

- Reproducible catalog builder (`tools/build_unified_ir_db.py`) + dataset/license/coverage reports in `output/sprint-06/`.
- Native Rust additions in `native/ir-core` & `native/ir-jni` preserving ABI `v1` and adding `EncodeAcStateV2` protocol coverage + Rust validation CLI (`native/ir-core/src/bin/validate_catalog.rs`).
- Prebuilt compressed SQLite DB (`unified_ir_catalog.db.gz`) unpacked into `noBackupFilesDir/catalog/`, completely decoupled from Room `v6` (`remoteplus.db`).
- Manifest updates: `<queries><package android:name="com.google.ai.edge.gallery"/></queries>` and `network_security_config.xml` localhost-only cleartext exemption (`127.0.0.1`, `localhost`).
