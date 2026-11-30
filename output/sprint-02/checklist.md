# Checklist Sprint 02

| Pemeriksaan | Status | Bukti atau batasan |
|---|---|---|
| Review `AGENTS.md`, `PRD.md`, `architecture.md`, `design.md` | PASS | Seluruh dokumen sumber dibaca sebelum perubahan dan dirujuk pada implementasi modul |
| OpenSpec & acceptance criteria Given/When/Then | PASS | `openspec validate --all --strict` exit 0 untuk `sprint-01-foundation` dan `sprint-02-ir-pairing` |
| Implementasi requirement Sprint 02 (FR02, subset FR03/FR05/FR06/FR07/FR11) | PASS | Seluruh kode produksi dan unit/instrumented test terhubung penuh tanpa mock sukses |
| Matriks kompatibilitas perangkat diperbarui | PASS | Tercatat di [device-compatibility.md](device-compatibility.md) dengan 2 profil TV CC0-1.0 dan status 15 kategori PRD |
| Database & validitas profil inframerah | PASS | SHA-256 diverifikasi terhadap `Lucaslhm/Flipper-IRDB`, 24 sinyal per profil terdekode lewat Rust JNI |
| Deteksi perangkat keras IR | PASS (Emulator) / BLOCKED (Fisik) | `NoEmitter` terverifikasi di `emulator-5556`; deteksi positif ponsel IR fisik masih `BLOCKED` |
| Manual TV remote sesuai kapabilitas profil | PASS (UI & Dispatch) / BLOCKED (TV Fisik) | Kontrol dinamis hanya menampilkan tombol profil; uji unit & Compose Android lulus |
| Rust JNI & encoder IR (NEC/NECext/raw + golden vectors) | PASS | 9 tes Rust (`ir-core`: 7, `ir-jni`: 2), `fmt`, `clippy -D warnings`, `cargo-ndk` ABI `arm64-v8a` & `x86_64`, plus JNI Android test lulus |
| Timeout, pembatalan, antrean serial & penanganan error | PASS | `IrDispatcherTest` (4 tes), `DeviceStatusViewModelTest` (5 tes), `PairDeviceViewModelTest` (4 tes), `RoomDeviceRepositoryTest` (3 tes) lulus |
| Gemma 4 E2B IT via LiteRT-LM & SAF model manager | N/A | Di luar cakupan Sprint 02 (dijadwalkan Sprint 04–05 per `PRD.md`) |
| Speech-to-text Indonesia & Inggris | N/A | Di luar cakupan Sprint 02 (dijadwalkan Sprint 05 per `PRD.md`) |
| Pencegahan eksekusi duplikat & unintended send | PASS | Supresi `requestId`, lock Save sebelum konfirmasi 10s, serta penolakan retry otomatis saat `OUTCOME_UNKNOWN` teruji |
| Kelengkapan layar & navigasi Sprint 02 | PASS | [screen-coverage.md](screen-coverage.md); tanpa dead button, tanpa tab placeholder |
| Light mode, dark mode, lokalisasi EN/ID, font 200%, 48dp | PASS | Terverifikasi di `emulator-5556`, screenshot di `evidence/`, dan tes `DeviceStatusAndroidTest` / `TvPairingAndRemoteAndroidTest` |
| TalkBack manual, tablet, foldable | NOT RUN | Semantics `heading()`, `liveRegion`, dan `48dp` terpasang; uji TalkBack interaktif dan perangkat tablet/foldable belum dijalankan |
| Uji mode offline (Airplane Mode) | PASS | `emulator-5556` diuji dengan airplane mode aktif, Wi-Fi dan data seluler nonaktif |
| Pengujian fisik pada ponsel ber-IR dan TV nyata | BLOCKED | Tidak ada ponsel ber-IR dan TV target yang terhubung dalam sesi ini |
| Audit izin, dependensi, keamanan, dan memori | PASS | Hanya izin `TRANSMIT_IR`; 211 koordinat Maven runtime diperiksa OSV (0 advisory); tidak ada model/secret di Git |
| Panduan pengguna `MANUAL_GUIDE.md` | PASS | Ditulis jujur dalam Bahasa Indonesia di [MANUAL_GUIDE.md](MANUAL_GUIDE.md) dengan tautan bukti aktual |
| Kebersihan Git & struktur `output/sprint-02/` | PASS | Tidak ada repositori duplikat atau folder tak terkelola; review diff akhir diperiksa |
| **Gate Sprint 02** | **BLOCKED** | Seluruh gerbang software lulus; gerbang akhir transmisi ke TV fisik (`tasks.md` 3.2) menunggu perangkat keras |
