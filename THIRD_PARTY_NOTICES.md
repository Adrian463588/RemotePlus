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

### Rust Native Workspace
- `jni-sys` (`0.3.1`, locked in `native/Cargo.lock`) — `MIT OR Apache-2.0`

## 2. Protocol Specifications Referenced

Clean-room Rust encoders in `native/ir-core` implement public infrared modulation and frame timing specifications verified against:
- `crankyoldgit/IRremoteESP8266` (`LGPL-3.0`, https://github.com/crankyoldgit/IRremoteESP8266) — timing, bit ordering, and A/C state/checksum formats for NEC, NECext, Samsung32, Sony SIRC (12/15/20), Philips RC5/RC6, JVC, LG AC (28-bit), and Coolix AC (24-bit).

## 3. Bundled Offline IR Profiles (`CC0-1.0`)

Starter `.ir` assets under `app/src/main/assets/ir/` and `core/remote/src/main/assets/ir/` originate from `Lucaslhm/Flipper-IRDB` (https://github.com/Lucaslhm/Flipper-IRDB), dedicated to the public domain under **`CC0-1.0`**. Exact upstream paths, pinned commit SHAs, and SHA-256 digests are enforced at runtime by `BundledTvCatalog` and `UniversalDeviceCatalog`.

See [device-compatibility matrix documentation](output/sprint-03/device-compatibility.md), `BundledTvCatalog.kt`, and `UniversalDeviceCatalog.kt` for per-file commit SHA and SHA-256 verification records.

## 4. Optional User-Supplied AI Model (Not Bundled)

RemotePlus does **not** redistribute AI model weights inside source control or release APKs.

- Recommended local model: `litert-community/gemma-4-E2B-it-litert-lm` (Hugging Face).
- License: **Gemma Terms of Use** (proprietary model weights license; separate from RemotePlus's `GPL-3.0-or-later` source license).
- Distribution: Users manually download compatible `.litertlm` files from an external source and import them into RemotePlus private storage via Android's Storage Access Framework (`OpenDocument`). Users remain responsible for reviewing and complying with Gemma Terms of Use prior to download and offline use.
