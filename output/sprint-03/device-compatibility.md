# RemotePlus Device Compatibility & Provenance Matrix (Sprint 03)

> [!IMPORTANT]
> **Hardware Verification Notice:** Software parsing, CRC/checksum calculation, frame timing bounds (`< 2,000,000 µs`), and SHA-256 integrity checks are verified in automated Rust (`ir-core`) and Kotlin tests. **Physical appliance transmission remains UNVERIFIED / BLOCKED** without an IR-blaster Android phone paired to real target hardware. Compatibility claims below apply **only** to the exact pinned protocol or upstream profile listed.

## 1. Native Stateful Infrared Protocols (Rust `ir-core`)

| Category | Profile ID | Brand / Scope | Protocol & Verification | Temperature / Bounds | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| AC / Air Conditioner | `ac-lg-standard-28` | LG Split AC (`GE6711AR2853M` / `LG6711A20083V` class) | `LG 28-bit` MSB-first, 38 kHz, 4-bit nibble sum checksum (`0x88` header) | `16–30 °C`, Cool/Heat/Dry/Auto/Fan, Auto/Low/Med/High fan | Encoded & unit-tested (Physical AC: `BLOCKED`) |
| AC / Air Conditioner | `ac-coolix-midea-24` | Coolix / Midea / Beko / Toshiba (`RG52`/`RG57` class) | `Coolix 24-bit` complementary byte encoding, 38 kHz (`kCoolixDefaultState` `0xB21FC8`) | `17–30 °C`, Cool/Heat/Dry/Auto/Fan | Encoded & unit-tested (Physical AC: `BLOCKED`) |

## 2. Bundled Offline Catalog Assets (`Lucaslhm/Flipper-IRDB`, `CC0-1.0`)

| Category | Profile ID | Brand & Model | Protocol | Pinned Commit SHA | SHA-256 Digest | Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| Television | `tv-continental-edison-celd55sqldv24b6` | Continental Edison `CELD55SQLDV24B6` | `NECext` | `ad169afa` | `9b6d9d2261dac03538c4af87a05bc6242e9f6039c47cc3a05b7d98258475a4e1` | Rust + JVM SHA-256 `PASS` |
| Television | `tv-sanyo-ds32224` | Sanyo `DS32224` | `NEC` | `a5aabbbd` | `41c3d46324c457b7b27a13512e1dcabba95ea01a1b87fd53cc6335b40423c362` | Rust + JVM SHA-256 `PASS` |
| Television | `tv-samsung-standard` | Samsung Universal TV | `Samsung32` | `d126fb1b` | `bc72a3df358a4fa86cb3110420b22ecf134097ead6099ef0089c181357cc1e0b` | Rust + JVM SHA-256 `PASS` |
| Television | `tv-sony-sirc` | Sony Bravia / SIRC | `SIRC` / `SIRC15` | `d126fb1b` | `0a8e066ddb710f52ca99b7917f460321f2453965578b54f217551b1bf234cf71` | Rust + JVM SHA-256 `PASS` |
| Electric Fan | `fan-acoolir-ac018` | Acoolir Tower Fan `AC-018` | `NEC` | `d126fb1b` | `380d4d47e84d494822cbcf7437164c31b278a70ea749e7e06117001629383357` | Rust + JVM SHA-256 `PASS` |
| Projector | `projector-anker-nebula-mars` | Anker Nebula Mars Lite | `NECext` | `d126fb1b` | `5049b4ec4b149de30b534dadeeb8be05c5f35f88136d0308f69cd59bd29c545b` | Rust + JVM SHA-256 `PASS` |
| Set-top Box / Satellite | `stb-arris-vip2952` | ARRIS `VIP 2952 V2` | `Raw` | `d126fb1b` | `a3e9951c328933d6a763683093459669625bd481c57383a664662aeae671fd01` | Rust + JVM SHA-256 `PASS` |
| DVD / Blu-ray | `dvd-brandt-dvdp7r` | Brandt `DVDP-7R` | `NEC` | `d126fb1b` | `60cecf1631c7fab0927b6f614bb6d7eea756e7d316956871b3de8fd2146ce200` | Rust + JVM SHA-256 `PASS` |
| AV Receiver | `avr-asr-emitter1hd` | ASR Emitter 1 HD | `RC5` | `d126fb1b` | `32691e49534286c0185f99a7b05f56b04a0fbd8418a79f2272501b76f749b92b` | Rust + JVM SHA-256 `PASS` |
| Soundbar / Home Theater | `soundbar-amazon-firetv` | Amazon FireTV `EVG487` | `NEC` | `d126fb1b` | `b64173fa4f95965dcd8d0ea4c9f1c4ae98f7dc6500a28c4fecea0ef6a18f08b9` | Rust + JVM SHA-256 `PASS` |
| HDMI Switch / Converter | `hdmi-ossc-converter` | OSSC Scan Converter | `NEC` / `Raw` | `d126fb1b` | `a257e7557c4130244d8508074281b9b2398d989011463123bfd5b1669a07aacc` | Rust + JVM SHA-256 `PASS` |
| Camera | `camera-canon-jjc` | Canon `JJC RM-E6A` | `Raw` | `d126fb1b` | `85228d0a50da4fd5740fb320b1307e7e5cfc4846ae6afc8a1e83208888c06831` | Rust + JVM SHA-256 `PASS` |
| Smart Box | `smartbox-bqeel-r1plus` | Bqeel `R1 Plus` | `NEC` | `d126fb1b` | `63d4d14c129ef0da5ef7ef542a43071a536241b0a05e820a19d52d33784a2afa` | Rust + JVM SHA-256 `PASS` |
| Lighting | `lighting-adj-ucir` | ADJ `UC-IR` LED Controller | `NEC` | `d126fb1b` | `9134bf4d813fffb894ac754c7489b5836294836ff6103d54b7662a6edd5642f7` | Rust + JVM SHA-256 `PASS` |
| Air Purifier | `purifier-blueair-t10i` | Blueair `T10i / T20i` | `NECext` | `d126fb1b` | `6ff106ce0d3f063313a006d5be295b2bdc28ec16f0cbb494cd2b9a7c2af1cbe7` | Rust + JVM SHA-256 `PASS` |
| Heater / Water Heater | `heater-blyss-ze82` | Blyss `ZE-82` Heater | `NEC` | `d126fb1b` | `7f0a4bfe342dfb98c7e756fdc908eab004ec2d4299355c1cdac525785babe552` | Rust + JVM SHA-256 `PASS` |
| Custom IR Remote | User-created / SAF JSON | `NEC`, `NECext`, `Samsung32`, `SIRC` (12/15/20), `RC5`, `RC6`, `JVC`, `Raw` | User-specified | Local Room & SAF JSON | Validated on encode/import (`< 2s`, `> 0 µs`, disjoint carrier interval check) | Unit-tested `PASS` |

## 3. Unsupported Hardware & External Adapters

- **Phones without `ConsumerIrManager.hasIrEmitter()`**: Clear `No built-in IR emitter` state across `Devices`, `Pair Device`, and `Manual IR Lab` — local waveform encoding & SAF export/import remain functional, while physical transmit controls stay cleanly disabled.
- **USB External IR Capture / Receivers**: No third-party USB IR receiver driver is verified in Sprint 03. `ExternalIrReceiverProbe` reports `Unsupported` honestly (even if an unverified USB device is attached) rather than simulating IR capture.
