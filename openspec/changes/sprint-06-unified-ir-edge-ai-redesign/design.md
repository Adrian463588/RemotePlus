# Sprint 06 Technical Design (`sprint-06-unified-ir-edge-ai-redesign`)

## 1. Architecture & Isolation Principles
- Maintain Clean MVVM (`Compose UI -> ViewModel -> Repository/Dispatcher -> Rust JNI / SQLite / Keystore / SAF`) without cross-feature module dependencies or duplicate protocol codecs.
- **Catalog vs User Data Isolation:** Read-only offline IR database lives in prebuilt gzipped SQLite asset `unified_ir_catalog.db.gz` decompressed atomically by checksum into `context.noBackupFilesDir/catalog/unified_ir_catalog.db`. User paired devices, custom remotes, schedules, and SAF backups remain exclusively in Room (`remoteplus.db`) + SAF `RemotePlus/`. Dataset updates never overwrite user remotes.
- **License & Security Gate:** Build pipeline checks repository license compatibility with `GPL-3.0-or-later`. Repositories with non-commercial licenses (`IRShark` PolyForm NC), conditional no-further-restriction conflicts (`probonopd/irdb`), GPLv2-only clauses, missing licenses, or restrictive third-party ToS are excluded with CSV/Markdown audit trails.
- **No Unsolicited Network / Cleartext:** Local AI uses offline `LiteRT-LM` by default; optional Edge Gallery / `litert-lm serve` HTTP mode validates loopback (`127.0.0.1` / `localhost`) or RFC1918 LAN targets via `LanAddressValidator`, while `network_security_config.xml` keeps `cleartextTrafficPermitted="false"` globally and exempts only `127.0.0.1` / `localhost`.

## 2. Unified Prebuilt SQLite Schema (`unified_ir_catalog.db`)
- `sources(id TEXT PRIMARY KEY, repo_name TEXT, repo_url TEXT, commit_sha TEXT, license_spdx TEXT, attribution TEXT, imported_count INTEGER)`
- `categories(slug TEXT PRIMARY KEY, label_en TEXT, label_id TEXT, brand_count INTEGER, profile_count INTEGER)`
- `brands(id INTEGER PRIMARY KEY, category_slug TEXT, brand TEXT, normalized_brand TEXT, profile_count INTEGER)`
- `profiles(id TEXT PRIMARY KEY, category_slug TEXT, brand TEXT, model TEXT, variant TEXT, display_name TEXT, primary_protocol TEXT, carrier_hz INTEGER, button_count INTEGER, is_stateful_ac INTEGER, stateful_protocol TEXT, source_id TEXT, original_path TEXT, validation_status TEXT, buttons_preview TEXT)` + indices on `(category_slug, brand)`, `display_name`, and `normalized_brand` + `profiles_fts` (`FTS4` / tokenized LIKE fallback for sub-10ms search).
- `signals(id INTEGER PRIMARY KEY, profile_id TEXT, sort_order INTEGER, raw_name TEXT, normalized_action TEXT, signal_type TEXT, protocol TEXT, address_hex TEXT, command_hex TEXT, carrier_hz INTEGER, timings_blob BLOB)` — loaded lazily ONLY when `loadProfile(profileId)` or `pairProfile(profileId)` is requested!
- `aliases(alias TEXT, profile_id TEXT)`

## 3. Clean Crayon UI/UX (FigCraft Prototyped)
- Prototyped in `design/sprint-06-clean-crayon.figcraft` (`design/exports/`).
- **Home (`DevicesHomeScreen`):** Header (`Home ▾`, search toggle/bar, `+ Add`), **one** compact filter bar (`All | Favorites | <Rooms> | Unassigned`), compact `Energy & Scenes` quick strip, 2-column scannable device grid. Developer hardware/ABI status panels move to **Settings -> Hardware & Diagnostics** (and reachable via top status pill or Settings so UX stays calm and clutter-free).
- **Add Device (`AddDeviceScreen`):** Clear Mi Remote 3-step progressive flow (`Category Grid -> Single Searchable Brand List -> Model / Profile List -> PairDeviceScreen`). Zero duplicate brand chip groups.
- **Dynamic Remotes (`TvRemoteScreen`, `AcRemoteScreen`):** Capability-driven layout from profile buttons (Power, Source/Input, D-Pad + OK/Back/Home/Menu, Vol/Ch rockers, Playback, progressive-disclosed More/Numeric drawer for every remaining button; stateful AC controls strictly matching `AcProtocol.capabilities`).

## 4. Google AI Edge Gallery & SAF Multi-Model Reuse
- `SafModelManager` discovers ALL valid `.litertlm` files in:
  1. App-private `files/models/`,
  2. Linked `SAF RemotePlus/models/` workspace,
  3. Optional user-granted external **SAF Models Folder** (`Download/` or Edge Gallery export dir).
- Manifest adds `<queries><package android:name="com.google.ai.edge.gallery"/></queries>` so Settings/AI displays Edge Gallery availability cleanly and provides one-tap import & optional OpenAI-compatible HTTP endpoint settings (`http://127.0.0.1:8080/v1` / `11434`).
