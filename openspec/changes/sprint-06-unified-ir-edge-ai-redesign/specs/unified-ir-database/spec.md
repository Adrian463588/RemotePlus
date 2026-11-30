## ADDED Requirements

### Requirement: FR-601 License-Audited Reproducible Dataset Pipeline
RemotePlus SHALL build its offline IR database via a reproducible, commit-SHA-pinned build-time pipeline that recursively discovers `.ir`, SmartIR `.json`, `.girr` XML, Pronto Hex, and compatible Android IR payloads across audited public sources, excludes non-commercial, incompatible, or unlicensed sources with explicit audit logs, separates IR payloads from RF/BLE/Wi-Fi/NFC, and deduplicates normalized profiles without hardcoded limits.

#### Scenario: TC-01 Build pipeline audits licenses, filters incompatible repos, and deduplicates deterministically
- **WHEN** `tools/build_unified_ir_db.py` processes audited repositories (`Flipper-IRDB`, `UberGuidoZ/Flipper-IRDB`, `flipperdevices/IRDB`, `Natrinicle/remote_codes`, `smartHomeHub/SmartIR`, etc.)
- **THEN** incompatible/unlicensed sources (`probonopd/irdb`, `0xMartin/IRShark` PolyForm NC, GPLv2-only / ToS-restricted sources) are excluded and recorded in `EXCLUDED_PROFILES.csv`, valid files produce exact checksums and attribution rows, and running the pipeline twice yields deterministic counts without duplicate identical profiles

### Requirement: FR-602 Indexed Prebuilt Offline Catalog Isolated From User Data
RemotePlus SHALL package the compiled offline IR database as a compressed indexed SQLite asset unpacked atomically on a background thread into app storage without reading the entire dataset into RAM at startup, and SHALL keep built-in catalog data strictly isolated from user saved devices, custom remotes, and SAF workspaces.

#### Scenario: TC-02 Updating catalog never removes user saved devices or blocks cold startup
- **GIVEN** a user has paired custom and IR devices in Room / SAF workspace
- **WHEN** the unified SQLite catalog decompresses or upgrades cleanly
- **THEN** all user devices remain intact, startup does not parse all `.ir` files into memory, and profile signal timings load lazily on demand by `profileId`

### Requirement: FR-603 Complete Brand, Model, Alias & Paginated Discovery Without Loss
RemotePlus SHALL expose dynamic categories, accurate brand counts, regional variants, aliases, and fast paginated search across all ingested profiles, and pairing candidates for a brand/category SHALL never jump across brands or hide valid profiles behind arbitrary caps.

#### Scenario: TC-03 LG Air Conditioner pairing displays all valid LG AC variants strictly scoped to LG
- **WHEN** the user selects `Air Conditioner` -> `LG`
- **THEN** all native LG/LG2 stateful encoders and Flipper/SmartIR LG AC profiles are listed and steppable in `< Profile 1 of N >` without truncating valid LG presets or crossing into Daikin/Samsung/TV profiles

### Requirement: FR-604 Secure Multi-Format IR Import & Export
RemotePlus SHALL allow users to import single `.ir` files, multiple `.ir` files, SAF folders, and ZIP dataset archives with ZIP-bomb and path-traversal guards, preview and test imported buttons, and export user/custom remotes back to valid Flipper `.ir` format.

#### Scenario: TC-04 Path-traversal or oversized ZIP archive import is rejected safely without crash
- **GIVEN** a malformed `.zip` containing `../` entries or exceeding entry/uncompressed byte bounds
- **WHEN** imported via the SAF importer
- **THEN** the importer aborts cleanly with an actionable error message and zero files are written outside the app sandbox
