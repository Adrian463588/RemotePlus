# Sprint 09 Revision-01 Summary — Samsung OEM Protocols & SmartIR Power-ON Fix (`v0.9.2`)

## Newly Proven Root Causes (Why `v0.9.1` Still Did Not Power On the Rented-Room Samsung AC)

Auditing all 14 Samsung AC entries in `unified_ir_catalog.db.gz` and inspecting `remoteplus.db` on the POCO X7 Pro revealed four additional root causes beyond `v0.9.1`'s 21-byte extended Samsung AC fix:

1. **Samsung Indonesia OEM AC protocols missing under `"Samsung"`:**
   - Decoded waveforms in `unified_ir_catalog.db.gz` prove that `SmartIR #1405 (AR**TSHQBURN)` and `SmartIR #1410 (RG10A/BGEF)` use **`COOLIX_24BIT` (`B2 4D`, 2 bursts, `199` pulses)**, while `SmartIR #1402 (AR**TSHGAWK)` uses **`KELVINATOR_64` (`9010/4505`, `279` pulses)**.
   - Previously `NATIVE_AC_ENTRIES` only exposed `ac-samsung-ar09` (`SAMSUNG_AC`) under `"Samsung"`.
2. **`COOLIX_24BIT` single-burst defect (`ac_protocols.rs`):**
   - `encode_coolix_request` emitted only `99` pulses (1 burst) instead of the `IRremoteESP8266` standard 2-burst `199`-pulse sequence (`kCoolixDefaultRepeat = 1`, `kCoolixMinGap = 5,244 µs`).
3. **SmartIR `"off"` tagged as `TvAction.POWER` (`build_unified_ir_db.py:506`):**
   - For all 11 SmartIR Samsung AC profiles, `"off"` was the only button tagged `TvAction.POWER`, so `PairDeviceViewModel.findPowerSignal()` and `ManualIrLabViewModel` transmitted **Power OFF** during the **Test Power** step against an AC that was already off.
4. **Silent fallback to `LG_28BIT` for opaque catalog keys:**
   - `AcProtocol.fromProfileId(profileId)` only inspected `profileId`, causing SmartIR/Flipper hash keys (`smarthomehub_smartir:e047c346654e`, `lucaslhm_flipper_irdb:b71ae6e9aca7`) to silently fall back to `LG_28BIT`.

## Changes Implemented (`v0.9.2`, `versionCode = 13`)

- **Rust `native/ir-core/src/ac_protocols.rs`:** Updated `encode_coolix_request` to emit 2 repeated bursts (`199` pulses with `5,244 µs` gap), verified against `SmartIR #1405 / #1410` (`0xB2_BF40` Cool 24°C Auto, `0xB2_7BE0` OFF).
- **Kotlin `AcProtocol.resolve(...)` (`AcAndManualModels.kt`):** Wired into `AcRemoteViewModel`, `UniversalDeviceDispatcher`, `RemoteToolExecutor`, and `WidgetActionExecutor` so opaque catalog keys and Samsung OEM models resolve to `COOLIX_24BIT`, `KELVINATOR_64`, `MIDEA_48`, or `SAMSUNG_AC` instead of `LG_28BIT`.
- **Catalog & Lab (`UniversalDeviceCatalog.kt`, `ManualIrLabViewModel.kt`):** Added `ac-samsung-coolix-oem`, `ac-samsung-kelvinator-oem`, and `ac-samsung-midea-oem` under **Samsung** (`23` native AC entries total) and surfaced all 4 Samsung Power ON candidates first in **Manual IR Lab → Easy → AC**.
- **Pairing Power-ON Fix (`PairDeviceViewModel.kt`, `ManualIrLabViewModel.kt`):** Never sends `"off"` for AC pairing tests when a non-off ON/`cool 24` signal exists, keeping `"off"` in secondary test actions.
- **Note on `2A 20` vs OEM:** In our `unified_ir_catalog.db.gz`, all 14 Samsung AC profiles are one of: `02 92` 21B extended (`SAMSUNG_AC`), `B2 4D` (`COOLIX_24BIT` x2), or `9010/4505` (`KELVINATOR_64`). No `2A 20` Samsung frames exist in our licensed offline dataset.

## Status
- **Automated Gates & On-Device ARM64 JNI / IR Transmit (`POCO X7 Pro`, `v0.9.2`):** **PASS**
- **Physical Rented-Room Samsung Split AC Response (`S09-06`):** **BLOCKED** (awaiting user testing all 4 Samsung profiles directly against the AC unit)
