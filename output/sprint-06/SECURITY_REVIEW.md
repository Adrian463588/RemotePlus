# Sprint 06 Security & Compliance Audit

## 1. Prebuilt IR Catalog & License Compliance (`GPL-3.0-or-later`)
- Audited all external IR dataset candidates in `tools/build_unified_ir_db.py` before asset packaging (`core/remote/src/main/assets/unified_ir_catalog.db.gz`).
- Strictly accepted only compatible open licenses (`MIT`, `CC0-1.0`, `GPL-3.0-or-later`). Explicitly excluded `0xMartin/IRShark` (`PolyForm-Noncommercial-1.0.0`), `probonopd/irdb` (restrictive custom clauses), `openinfrared/database` (ambiguous `GPL-2.0-only`), and unlicensed repos (`output/sprint-06/DATASET_LICENSE_REPORT.md`).
- Catalog database is stored under `noBackupFilesDir/catalog/` cleanly isolated from user Room database (`remoteplus.db`).

## 2. Custom IR Import & Parser Hardening (`UnifiedIrImporter` & Rust `ir-core`)
- Archive imports (`.zip`, `.ir`, `.json`, `.girr`) enforce bounded file counts, uncompressed byte limits (`ZipInputStream` decompression caps), and path traversal neutralization (`..` / absolute segments rejected before extraction).
- All imported waveforms and parsed protocols are validated inside clean-room Rust `ir-core` with `catch_unwind` JNI boundaries and `< 2,000,000 us` `ConsumerIrManager` pattern length caps.

## 3. Local AI, SAF Multi-Model & Network Boundary
- `network_security_config.xml` sets global `<base-config cleartextTrafficPermitted="false" />` and limits cleartext HTTP solely to `127.0.0.1` and `localhost`.
- `LocalOpenAiServerAiClient` checks `LanAddressValidator` / loopback enforcement before sending chat/tool requests; no cloud endpoints or external telemetry SDKs exist.
- SAF URIs (`OpenDocumentTree` / `OpenDocument`) persist read grants safely via `ContentResolver` without assuming mutable raw storage paths.
- Runtime permissions (`CAMERA`, `RECORD_AUDIO`, `NEARBY_WIFI_DEVICES`, `BLUETOOTH_SCAN/CONNECT`, `POST_NOTIFICATIONS`) prompt strictly on user action; zero startup prompts.
