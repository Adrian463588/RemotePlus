# Sprint 06 Performance & Binary Metrics Report

- **Target Device:** POCO X7 Pro (`2412DPC0AG`, Android 16, `arm64-v8a`)
- **Prebuilt IR Database Footprint:**
  - Packaged asset (`unified_ir_catalog.db.gz`): `27,289,761` bytes (`~26.03 MiB`) gzipped -> `103,784,448` bytes (`~98.98 MiB`) SQLite (`12,124` profiles, `458,118` signals, `183,652` unique frame blobs).
  - Unpacked once into `noBackupFilesDir/catalog/` via version/checksum stamp (`asset_sha256` match skips re-extraction on warm startups).
- **UI & Query Latency:**
  - Cold start launch (`am start -W`): `TotalTime: 791 ms` (initial onboarding), `857 ms` (post-fix verified Home launch).
  - Lazy indexed pagination (`pageSize = 40`) avoids loading `458,118` waveforms into JVM heap; signal waveforms are materialized strictly when selecting an individual profile for pairing/control.
- **APK Size & 16 KB Memory Page Compliance:**
  - Debug APK (`app-debug.apk`): `113,381,376` bytes.
  - Release R8 APK (`app-release-unsigned.apk`, minified + shrunk): `87,131,805` bytes.
  - `zipalign -c -P 16 -v 4` exited `0`; all 6 `arm64-v8a` `.so` (`libLiteRt.so`, `libLiteRtClGlAccelerator.so`, `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so`, `liblitertlm_jni.so`, `libremoteplus_ir.so`) verified `PT_LOAD Alignment: 16384`.
- **Stability:** Live interactive walkthrough recorded `CRASH_OR_ANR_COUNT=0`.
