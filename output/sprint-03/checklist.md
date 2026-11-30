# Checklist Sprint 03

| Pemeriksaan (`AGENTS.md` & OpenSpec) | Status | Bukti atau batasan aktual |
|---|---|---|
| Review `AGENTS.md`, `PRD.md`, `PRD_NEXT_SPRINT2.md`, `PROMPT_NEXT_SPRINT2.md`, `architecture.md`, `design.md` | PASS | Seluruh dokumen kanonis dibaca sebelum desain dan implementasi; override lisensi `GPL-3.0-or-later` dicatat eksplisit. |
| OpenSpec `sprint-03-ir-lab-ai-release` (`Given/When/Then`) & FigCraft prototype | PASS | `openspec validate --all --strict` lulus; 5 layar FigCraft diekspor & diverifikasi di `design/exports/sprint-03-overview.png`. |
| Lisensi `GPL-3.0-or-later`, `THIRD_PARTY_NOTICES.md`, `SECURITY.md`, `README.md` | PASS | Berkas `LICENSE` resmi GPLv3 terpasang; atribusi `CC0-1.0` IRDB, `LGPL-3.0` spesifikasi protokol, `Apache-2.0` LiteRT-LM/AndroidX, dan Gemma Terms lengkap. |
| Rust IR engine (`ir-core` + `ir-jni`) & ABI / 16 KB ELF alignment | PASS | 12 tes Rust lulus (`ir-core`: 10, `ir-jni`: 2), `cargo fmt` & `clippy -D warnings` bersih, ELF `arm64-v8a` `PT_LOAD` 16384 byte, 4 simbol JNI terverifikasi `llvm-readobj`. |
| Seluruh unit test Kotlin (`core/*`, `feature/*`, `app`) | PASS | **58/58** unit test JVM lulus across 10 modul ber-test (`0` gagal, `0` dilewati) pasca suntingan kode terakhir. |
| Cakupan 15 kategori PRD & AC full-state (`LG` / `Coolix` checksum) | PASS (Software) / BLOCKED (Fisik) | 16 berkas `.ir` `CC0-1.0` diverifikasi SHA-256 + 2 profil AC stateful teruji golden vector; transmisi ke perangkat fisik `BLOCKED`. |
| Manual IR Lab (`Easy` & `Advanced`, disjoint carrier filter, waveform preview, JSON SAF, USB honest gate) | PASS (UI & Logic) / BLOCKED (Fisik) | Diverifikasi lewat `ManualIrLabViewModelTest`, `CoreRemoteExtendedTest`, `Sprint03EndToEndAndroidTest`, serta screenshot emulator `02` & `03`. |
| Migrasi Room `v1 -> v2` & persistensi nyata SQLite (`paired_devices`, `command_receipts`, dll.) | PASS | `DatabaseMigrationTest` & `PairedDeviceDaoAndroidTest` (`2/2` PASS di `emulator-5556`) memvalidasi preservasi data v1 ke v2. |
| Validasi AI tool calling (`RemoteToolExecutor`) & kontrak STT (`ID/EN`) | PASS (Unit) / BLOCKED (`.litertlm`) | `RemoteAiAndToolExecutorTest` (4/4) & `SpeechRecognizerAdapterTest` (2/2) lulus; inferensi weights `.litertlm` nyata on-device `BLOCKED`. |
| Kebijakan izin kontekstual (`RECORD_AUDIO` saat tap mic, SAF tanpa izin storage) | PASS | `Sprint03EndToEndAndroidTest` memverifikasi `RECORD_AUDIO == PERMISSION_DENIED` saat cold launch lintas 4 tab; tanpa auto-redirect Settings. |
| R8 release shrinking & `mapping.txt` audit | PASS | `:app:assembleRelease` exit 0 (`54,267,660` byte); `NativeBridge` native methods & `OpenApiTool` tetap utuh di `mapping.txt`. |
| Lint, Security scan (`OSV`) & DevSecOps CI | PASS | `:app:lintDebug` `0` error (`28` warning non-blocking); pemindaian OSV menemukan `0` kerentanan pada 244 koordinat runtime; CI memakai pinned commit SHA. |
| Verifikasi emulator & bukti visual (`01`–`06`) | PASS (Emulator No-IR) | `connectedDebugAndroidTest` `:core:database` `2/2` PASS, `:app` `8` PASS / `1` SKIPPED (`actualIrDeviceShowsPlatformCarrierRanges`), 6 screenshot diverifikasi visual. |
| Pengujian fisik pada ponsel ber-IR + TV / AC / Fan nyata | BLOCKED | Tidak ada Android fisik berkemampuan `ConsumerIrManager` dan perangkat elektronik target yang tersambung. |
| Uji TalkBack interaktif, tablet, foldable fisik | NOT RUN | Semantics `heading()`, `liveRegion`, dan sentuh minimum `48dp` terpasang; uji eksplorasi manual TalkBack dan perangkat foldable/tablet fisik belum dilakukan. |
| Publikasi GitHub (`git commit/push`) & Signed GitHub Release APK | BLOCKED | Belum dilakukan sesuai aturan `AGENTS.md` (membutuhkan izin eksplisit pengguna & keystore signing rilis; tidak ada secret/keystore di repo). |
| Kebersihan workspace & `output/sprint-03/` | PASS | Emulator daemon dimatikan bersih (`manage_task` 0 tugas aktif), `.gitignore` mengecualikan APK/weights/keystore/`mapping.txt`, semua laporan aktual lengkap. |
