# Sprint 07 Performance & Footprint Report

- **Target Device:** POCO X7 Pro (`2412DPC0AG`, Android 16, `arm64-v8a`)
- **Prebuilt IoT Schema Database Footprint:**
  - Packaged asset (`unified_iot_catalog.db.gz`): `3,071,911` bytes (`~2.93 MiB`) gzipped -> `20,377,600` bytes (`~19.43 MiB`) SQLite (`9,097` profiles, `38,454` DP/entity rows, `1,840` manufacturers).
  - Unpacked once into `noBackupFilesDir/catalog/` cleanly separated from `remoteplus.db`, with SHA-256 stamp skipping redundant unpacking on subsequent launches.
- **Query & UI Rendering:**
  - Category counts & manufacturer filtering execute via indexed SQLite queries with `pageSize = 30` pagination (`IotCatalogBrowserCard`), avoiding eagerly loading all `9,097` JSON entity schemas into Compose memory.
  - Individual entity schemas (`IotEntitySchema`) deserialize lazily only when a user opens a specific profile or controller.
- **Binary & Page Alignment Metrics:**
  - Debug APK (`app-debug.apk`): `113,381,376` bytes.
  - R8 Release APK (`app-release-unsigned.apk`): `87,131,805` bytes (`isMinifyEnabled = true`, `isShrinkResources = true`).
  - `zipalign -c -P 16 -v 4`: `Verification successful` (exit `0`).
  - Cold start `MainActivity` (`am start -W`): `TotalTime: 857 ms`, `WaitTime: 859 ms`.
  - Logcat stability after live IoT provisioning & Curtain/Bulb controller runs: `CRASH_OR_ANR_COUNT=0`.
