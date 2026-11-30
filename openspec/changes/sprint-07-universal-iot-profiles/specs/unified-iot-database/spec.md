## ADDED Requirements

### Requirement: FR-701 License-Audited Unified IoT Catalog Pipeline
`tools/build_unified_iot_db.py` SHALL recursively scan audited open-source Smart Home repositories, enforce strict `GPL-3.0-or-later` compatibility (explicitly excluding unlicensed or incompatible repositories in `EXCLUDED_PROFILES.csv`), normalize categories, manufacturers, protocols, DP/capability schemas, Matter device types, and Zigbee clusters, and compile `core/iot/src/main/assets/unified_iot_catalog.db.gz`.

#### Scenario: TC-701 Pipeline excludes non-licensed datasets and preserves attribution
- **WHEN** `tools/build_unified_iot_db.py` runs across cloned IoT source directories
- **THEN** only license-compatible profiles enter `unified_iot_catalog.db.gz`, commit SHA and SPDX attribution records are stored in SQLite `sources`, and excluded repositories are documented in `output/sprint-07/EXCLUDED_PROFILES.csv`

### Requirement: FR-702 Dynamic Schema Model Beyond Static Enums
RemotePlus SHALL NOT confine Smart Home IoT devices to a fixed enum of 10 profiles; `SmartDevice` and `UnifiedIotCatalogRepository` SHALL represent arbitrary Tuya DP IDs, data types, scale factors, value ranges, enums, read-only vs read-write flags, and Matter/MIoT/ESPHome/HA entity mappings loaded lazily by profile key.

#### Scenario: TC-702 Custom multi-gang or multi-DP device profile loads complete entity schema
- **WHEN** querying a 4-gang power strip or humidifier profile with arbitrary non-contiguous DP IDs (`1, 9, 17, 18, 19, 20`)
- **THEN** `UnifiedIotCatalogRepository` returns all entity descriptors including scale factors, bounds, units, and read-only telemetry flags without hardcoded code edits

### Requirement: FR-703 Indexed Offline IoT Search & Catalog Isolation
`UnifiedIotCatalogDatabase` SHALL decompress atomically to `noBackupFilesDir/catalog/unified_iot_catalog.db`, stay isolated from Room `remoteplus.db` and `AndroidKeystoreCredentialStore`, and serve category filters, manufacturer lists, pagination, and search queries with lazy schema loading.

#### Scenario: TC-703 Catalog reload preserves user paired devices and credentials
- **WHEN** `unified_iot_catalog.db.gz` updates to a newer version
- **THEN** cached catalog SQLite re-unpacks atomically without altering paired devices in Room or secrets in `iot_vault`

### Requirement: FR-704 Multi-Format Custom IoT Profile Import & Export
Users SHALL be able to import custom IoT device profiles via YAML (`tuya-local` format), JSON (`LocalTuya` / `TinyTuya` / `ESPHome` / RemotePlus schema), ZIP archives (with ZIP-bomb & path-traversal guards), or SAF folders, and export active custom IoT schemas back to SAF without exporting device secrets.

#### Scenario: TC-704 ZIP traversal or secret leakage is blocked during import/export
- **WHEN** importing an archive containing `../` entries or exporting a configured IoT device profile
- **THEN** unsafe archive paths are rejected cleanly and exported JSON contains only DP/capability schema metadata, never `localKey` or credentials
