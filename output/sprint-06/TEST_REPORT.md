# Sprint 06 Comprehensive Test Report

## 1. Rust Native Core & JNI (`native/`)
- `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo test --workspace --locked` -> **PASS (`24/24`)**.
- `ir-core` (`21 passed`): verifies `LG2_DUAL_28BIT` (`3200/9900 us` header, `480 us` mark), `MIDEA_48`, `FUJITSU_AC`, `HAIER_AC`, `TOSHIBA_AC`, `KELVINATOR_64`, `DAIKIN_ARC` bounds (`>=18C`), `SHARP_AC` mode constraints, extended Flipper/IRremoteESP8266 protocols (`NEC42`, `NEC42ext`, `RC5X`, `RCA`, `Pioneer`, `Pronto Hex`), toggle bits, and frame duration invariants (`< 2,000,000 us`).
- `ir-jni` (`3 passed`): verifies `ABI v1` contract, null-pointer `catch_unwind` safety, and all 15 AC + extended manual protocol JNI dispatch IDs.

## 2. JVM Unit Suites (`:core` & `:feature`)
- Debug JVM (`41 suites / 126 tests`), Release JVM (`40 suites / 123 tests`) -> **PASS (`0 failed, 0 skipped`)**.
- Notable Sprint 06 suites verified:
  - `UnifiedIrCatalogAndImporterTest` (`:core:remote`): verifies SQLite schema read, search pagination, ZIP-bomb size cap rejection, path-traversal entry stripping (`../`), and `.ir` / SmartIR `.json` / `.girr` parsing.
  - `EdgeGalleryAndLocalServerTest` (`:core:ai`): verifies `.litertlm` SAF model indexing across internal & external URIs, Edge Gallery detection hooks, and `LocalOpenAiServerAiClient` JSON chat + allowlisted tool parsing while blocking public cleartext hosts.
  - `AddDeviceViewModelTest` (`:feature:devices`): verifies `26` IR categories, `19` native AC entries (`LG` Standard + `LG2` Dual Inverter), and brand scoping.

## 3. Physical Device Instrumentation (`POCO X7 Pro / Android 16`)
- `:app:connectedDebugAndroidTest`: `25` executed (`24 passed`, `1` expected non-IR `assumeFalse` skip, `0 failed`).
- Verified SQLite `.db` unpack on Android (`unified_ir_catalog.db.gz` stripped by AGP to `assets/unified_ir_catalog.db`), JNI encode via `NativeBridge.encodeAcState(AcProtocol.LG2_DUAL_28BIT, ...)`, Sanyo offline catalog search, Settings Hardware Diagnostics, Dataset Attributions modal rendering, and runtime permission dialogs.
