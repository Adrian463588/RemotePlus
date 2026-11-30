# Matriks Cakupan Layar & Navigasi — RemotePlus (Sprint 02)

Mengacu pada daftar layar `design.md` dan backlog `openspec/changes/sprint-02-ir-pairing/`. Layar di luar ruang lingkup Sprint 02 tidak dibuat sebagai menu atau tombol placeholder yang menyesatkan pengguna.

| Screen / Page | Status Sprint 02 | Implementasi Aktual | Navigasi & State yang Diverifikasi |
|---|---|---|---|
| Home / Devices | **IMPLEMENTED** | `DevicesHomeRoute` / `DevicesHomeScreen` (`feature/devices`) | Daftar perangkat Room, filter ruangan, pencarian lokal, konfirmasi hapus (`AlertDialog`), panel status IR & Rust ABI 1, CTA `Add TV device` |
| Device Categories & Brand/Model Selection | **IMPLEMENTED (TV Starter)** | `AddDeviceRoute` / `AddDeviceScreen` (`feature/devices`) | Pencarian offline merek/model, badge kategori `TV · Starter catalog`, loading dekode Rust JNI, empty state, error state (`VALIDATION_FAILED` / `BRIDGE_UNAVAILABLE`) |
| Pairing / Test Remote & Save Device | **IMPLEMENTED** | `PairDeviceRoute` / `PairDeviceScreen` (`feature/devices`) | Uji 1x `Power` via `IrDispatcher`, status `SENT_UNVERIFIED` vs `NO_EMITTER`, hitungan mundur konfirmasi 10 detik, form Nama & Ruangan, simpan idempoten Room dengan timeout 5 detik |
| TV Remote | **IMPLEMENTED** | `TvRemoteRoute` / `TvRemoteScreen` (`feature/remote`) | Layout dinamis murni dari sinyal profil (`Power`, `Input`, `Mute`, `Vol +/-`, `Ch +/-`, D-pad, Keypad 0–9, tombol tambahan), banner receipt `SENT_UNVERIFIED`, mode gelap & 200% font scale |
| Splash | **SYSTEM** | `Theme.RemotePlus` (`windowBackground` sesuai tema terang/gelap) | Menggunakan splash system Android standar tanpa layar tunda buatan |
| First Launch | **MERGED INTO DEVICES** | `DevicesHomeScreen` | Aplikasi langsung mendeteksi IR tanpa login dan menampilkan panduan status IR secara jujur |
| AC Remote | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 03 (`FR04`) |
| Fan Remote | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 03 (`FR03`) |
| Other Device Remotes | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 03 & 06 (`FR03`, `FR12`) |
| Custom Remote | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 06 (`FR13`) |
| Favorites | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 03 (`FR06`) |
| Room Management | **PARTIAL** | Filter & input ruangan di `DevicesHomeScreen` & `PairDeviceScreen` | Layar manajemen ruangan terpisah dijadwalkan Sprint 03 |
| Macro / Routine | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 06 (`FR14`, `FR16`) |
| AI Assistant (Gemma 4 E2B IT) | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 04–05 (`FR09`) |
| Voice Input (ID/EN STT) | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 05 (`FR10`) |
| Model Setup & Model Management (SAF) | **NOT IN SPRINT 02** | — | Dijadwalkan Sprint 04 (`FR08`) |
| Command History (Durable DB) | **PARTIAL (Session only)** | `ReceiptBanner` pada `PairDeviceScreen` & `TvRemoteScreen` | Riwayat persisten lintas sesi dijadwalkan sprint berikutnya (`FR11`) |
| Import / Export (SAF User UI) | **NOT IN SPRINT 02** | — | Parser Rust Flipper v1 sudah aktif di `ir-core`; antarmuka SAF pengguna dijadwalkan Sprint 06 (`FR07`, `FR13`) |
| Settings | **NOT IN SPRINT 02** | — | Bahasa mengikuti pengaturan per-aplikasi Android (`en`/`in`); tema mengikuti sistem (`Light`/`Dark`) |
| Help & Manual Guide | **EXTERNAL DOC** | [MANUAL_GUIDE.md](MANUAL_GUIDE.md) | Layar bantuan dalam aplikasi menyusul setelah navigasi Settings aktif |
| About & Licenses | **NOT IN SPRINT 02** | — | Provenance lisensi profil ditampilkan pada kartu katalog; halaman About lengkap menyusul |
