# Panduan Pengguna RemotePlus (Sprint 02)

Dokumen ini menjelaskan cara memasang, memeriksa perangkat keras inframerah (IR), menambahkan TV, melakukan pairing, dan memakai RemotePlus sesuai fitur yang **benar-benar tersedia pada build Sprint 02**. Fitur lanjutan (AC full-state, AI lokal Gemma 4 E2B IT, perintah suara STT, impor SAF, dan makro/widget) masih dalam rencana sprint berikutnya dan ditandai secara jelas di bagian terkait.

---

## 1. Pendahuluan dan Tujuan Aplikasi

**RemotePlus** adalah aplikasi remote inframerah (IR) universal Android yang bekerja **100% offline-first**, tanpa akun, tanpa langganan, dan tanpa server cloud. Pada Sprint 02, aplikasi berfokus pada fondasi deteksi IR, mesin codec Rust lokal (`NEC`, `NECext`, dan format Flipper `.ir`), pencarian katalog TV offline, proses pairing dengan konfirmasi nyata, serta remote TV berbasis kapabilitas profil.

---

## 2. Kebutuhan Sistem Minimum

- **Sistem Operasi**: Android 8.0 (API 26) atau lebih baru (target kompilasi SDK 36).
- **Arsitektur CPU**: `arm64-v8a` (ponsel modern) atau `x86_64` (emulator uji).
- **Perangkat Keras IR**: Ponsel dengan pemancar IR bawaan (`ConsumerIrManager`) untuk mengirim sinyal ke TV fisik. Ponsel tanpa pemancar IR tetap dapat membuka aplikasi, melihat status perangkat keras secara jujur, dan menelusuri katalog, tetapi tidak dapat memancarkan sinyal IR fisik.
- **Ruang Penyimpanan**: Sekitar 15 MB untuk APK dasar Sprint 02.

---

## 3. Instalasi APK dan Izin Aplikasi

1. Pasang APK debug hasil build (`app/build/outputs/apk/debug/app-debug.apk`), misalnya via Android Debug Bridge:
   ```powershell
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```
2. **Izin yang diminta**: RemotePlus Sprint 02 **hanya** mendeklarasikan `android.permission.TRANSMIT_IR` untuk membaca kemampuan pemancar dan mengirimkan sinyal inframerah. Aplikasi **tidak** meminta izin internet, mikrofon, lokasi, atau penyimpanan eksternal pada tahap ini.

---

## 4. Cara Memeriksa Dukungan IR Blaster

Saat aplikasi dibuka, layar utama **Perangkat (Devices)** otomatis memeriksa:

1. **Perangkat keras IR (`Infrared hardware`)**:
   - **Pemancar IR terdeteksi (`IR emitter detected`)**: menampilkan rentang frekuensi pembawa (carrier frequency) dalam Hz yang dilaporkan Android (misalnya `30,000–56,000 Hz`).
   - **Tidak ada pemancar IR bawaan (`No built-in IR emitter`)**: ponsel tidak memiliki hardware IR bawaan (`ConsumerIrManager`). Aplikasi tidak menampilkan keberhasilan palsu.
   - **Gagal / Habis waktu (`Could not check infrared` / `IR check timed out`)**: sistem Android terlambat merespons dalam batas 5 detik; ketuk **Periksa lagi (`Check again`)** setelah pemeriksaan sebelumnya selesai.
2. **Mesin lokal (`Local engine`)**: menampilkan status pustaka native Rust (`Rust bridge ready · ABI 1`).

![Layar Perangkat dalam Mode Terang](evidence/emulator-devices-light-en.png)

---

## 5. Penjelasan Menu dan Layar (Sprint 02)

Aplikasi hanya menampilkan alur yang sudah aktif berfungsi:

| Layar | Fungsi Utama |
|---|---|
| **Perangkat (`Devices`)** | Menampilkan perangkat TV tersimpan, pencarian dan filter ruangan, hapus perangkat, status pemancar IR, serta tombol **Tambah perangkat TV (`Add TV device`)**. |
| **Tambah perangkat (`Add a device`)** | Pencarian offline berdasarkan merek, model, atau protokol pada katalog starter tervalidasi. |
| **Pasangkan TV (`Pair TV`)** | Mengirim 1x uji tombol `Power`, menampilkan hasil transmisi (`SENT_UNVERIFIED` atau gagal), jendela konfirmasi 10 detik, serta form Nama & Ruangan. |
| **Remote TV (`TV Remote`)** | Menampilkan hanya tombol yang tersedia pada profil TV yang dipilih beserta banner status pengiriman terakhir. |

*(Menu AI Assistant, Voice Input, Pengaturan Model SAF, AC/Fan Remote, dan Macro belum diaktifkan pada Sprint 02.)*

---

## 6. Cara Menambahkan Perangkat Berdasarkan Kategori, Merek, dan Model

1. Pada layar **Perangkat**, ketuk tombol **Tambah perangkat TV (`Add TV device`)**.
2. Pada layar **Tambah perangkat**, gunakan kolom pencarian **Cari merek atau model (offline)** untuk memfilter daftar TV:
   - `Continental Edison · CELD55SQLDV24B6` (`NECext` · 24 tombol)
   - `Sanyo · DS32224` (`NEC` · 24 tombol)
3. Jika model yang dicari tidak ada, aplikasi menampilkan status kosong tanpa menebak sinyal IR sembarangan.
4. Ketuk salah satu profil TV. Aplikasi memverifikasi integritas SHA-256 berkas profil dan mendekodenya lewat mesin Rust JNI sebelum masuk ke layar pemasangan.

![Layar Tambah Perangkat](evidence/emulator-add-light-en.png)

---

## 7. Cara Pairing dan Menguji Remote

RemotePlus mewajibkan uji daya nyata sebelum mengizinkan penyimpanan perangkat:

1. Arahkan pemancar IR ponsel ke TV fisik yang sesuai dengan model terpilih.
2. Pada layar **Pasangkan TV (`Pair TV`)**, ketuk **Uji Daya (`Test Power`)**.
3. Perhatikan kartu hasil transmisi:
   - Jika ponsel tidak memiliki pemancar IR, muncul pesan **Tidak ada pemancar IR bawaan (`No built-in IR emitter`)** dan tombol simpan tetap terkunci.
   - Jika Android berhasil mengirim sinyal, muncul status **Sinyal terkirim (belum terverifikasi) (`SENT_UNVERIFIED`)** bersama pertanyaan **"Apakah TV Anda merespons?"** dan hitung mundur **10 detik**.
4. Jika TV benar-benar bereaksi dalam 10 detik, ketuk **Ya, berfungsi (`Yes, it worked`)**.
   - Jika Anda mengetuk **Tidak (`No`)** atau waktu 10 detik habis, penyimpanan tetap terkunci dan Anda dapat mengulangi **Uji Daya** secara manual.
5. Setelah dikonfirmasi, masukkan **Nama perangkat** (misalnya `TV Ruang Tamu`) dan **Ruangan** (`Ruang Tamu`, `Kamar Tidur`, atau nama lain), lalu ketuk **Simpan perangkat (`Save device`)**.
   - Operasi simpan dibatasi 5 detik. Jika terjadi timeout, mengetuk ulang **Simpan perangkat** menggunakan ID pemasangan (`pairingId`) yang sama sehingga tidak membuat baris ganda di database.

| Sebelum Uji Daya | Setelah Uji Daya di Ponsel Tanpa IR |
|---|---|
| ![Pair Pre-Test](evidence/emulator-pair-pretest-light-en.png) | ![Pair Receipt](evidence/emulator-pair-receipt-light-en.png) |

---

## 8. Cara Menggunakan Remote TV dan Perangkat Lainnya

1. Ketuk **Buka remote (`Open remote`)** pada kartu perangkat tersimpan di layar **Perangkat**.
2. Susunan tombol dibuat otomatis berdasarkan sinyal yang benar-benar ada di profil:
   - **Continental Edison `CELD55SQLDV24B6`**: memiliki tombol `Daya`, `Sumber`, `Bisukan`, `Vol +`/`Vol -`, `Ch +`, D-pad (`Atas`/`Bawah`/`Kiri`/`Kanan`/`OK`), navigasi (`Beranda`, `Keluar`, `Pengaturan`, `Menu Aplikasi`), serta tombol layanan (`Netflix`, `YouTube`, `Prime Video`, `Disney+`, dll.). Tidak menampilkan keypad angka yang tidak ada di profil.
   - **Sanyo `DS32224`**: memiliki tombol `Daya`, `Sumber`, `Bisukan`, `Vol +`/`Vol -`, `Ch +`/`Ch -`, keypad angka `0–9`, serta tombol tambahan (`Menu`, `Tidur`, `Teks`, `Tampilan`, `Kembali`, `Reset`, `Panduan`). Tidak menampilkan D-pad yang tidak ada di profil.
3. Setiap ketukan tombol mengirimkan tepat satu frame IR melalui antrean serial `IrDispatcher` dan memperbarui banner status:
   - **Sinyal terkirim (belum terverifikasi)**: frame berhasil diserahkan ke pemancar Android. Karena IR bersifat satu arah, RemotePlus **tidak pernah mengasumsikan** apakah TV sedang menyala atau mati.
4. **Perangkat selain TV (AC, Kipas, STB, Proyektor, dll.)**: dijadwalkan mulai Sprint 03 dan Sprint 06.

---

## 9. Mengelola Perangkat Tersimpan, Ruangan, dan Favorit

- **Pencarian & Filter Ruangan**: Bila sudah ada perangkat tersimpan, layar **Perangkat** menampilkan kolom pencarian dan chip filter ruangan (**Semua**, **Ruang Tamu**, **Kamar Tidur**, dst.).
- **Menghapus Perangkat**: Ketuk tombol **Hapus (`Remove`)** pada kartu perangkat, lalu konfirmasi pada dialog **"Hapus ...?"** agar perangkat tidak terhapus akibat sentuhan tidak sengaja.
- **Favorit**: Penanda favorit dan pengubahan nama langsung dijadwalkan pada Sprint 03.

---

## 10–14. AI Assistant Lokal (Gemma 4 E2B IT), SAF Model, & Speech-to-Text (Sprint 04–05)

*Status pada Sprint 02: **Belum tersedia di build ini**.*

Sesuai peta jalan `PRD.md`:
- **Sprint 04** akan menambahkan unduhan/impor model **Gemma 4 E2B IT** (`.litertlm`) melalui Storage Access Framework (SAF), manajemen memori/sesi LiteRT-LM, dan obrolan lokal offline.
- **Sprint 05** akan menghubungkan pemanggilan fungsi (tool calling) AI ke `IrDispatcher` yang sama serta input suara push-to-talk Bahasa Indonesia (`id-ID`) dan Inggris (`en-US`).

---

## 15–16. Custom Remote, Macro, Widget, dan Impor/Ekspor SAF (Sprint 06)

*Status pada Sprint 02: **Belum tersedia pada antarmuka pengguna**.*

Fondasi parser Rust untuk berkas Flipper `.ir` v1 (`parsed` NEC/NECext dan `raw` timings) sudah aktif dan teruji di modul `ir-core`, sedangkan antarmuka impor/ekspor SAF, tombol kustom, makro multi-perangkat, dan widget akan ditambahkan pada Sprint 06.

---

## 17. Mode Offline, Tema Gelap, Bahasa Indonesia, & Aksesibilitas

- **Mode Offline**: Semua profil starter, dekode Rust JNI, dan database Room berjalan penuh tanpa koneksi internet (teruji dalam *Airplane Mode*).
- **Bahasa**: Mendukung **English (`en`)** dan **Bahasa Indonesia (`in`)** melalui pengaturan bahasa per-aplikasi Android.
- **Tema & Skalabilitas**: Mendukung Light Mode, Dark Mode, target sentuh minimal `48dp × 48dp`, label TalkBack, dan pembesaran teks hingga `200%` tanpa teks terpotong.

![Dark Mode Indonesia 200%](evidence/emulator-devices-dark-id-font200.png) ![Add Device Dark Mode Indonesia 200%](evidence/emulator-add-dark-id-font200.png)

---

## 18. Kompatibilitas Perangkat & Keterbatasan IR

- Inframerah bersifat **satu arah (*line-of-sight*)** tanpa umpan balik status daya dari TV ke ponsel.
- Ketersediaan perangkat pada Sprint 02 terbatas pada **2 profil TV terverifikasi di aset offline**. Merek yang sama belum tentu kompatibel jika menggunakan kode IR berbeda.
- Pada profil upstream `Sanyo DS32224` dari `Lucaslhm/Flipper-IRDB`, kode perintah untuk tombol `3` dan `6` sama-sama tercatat `06 00 00 00`; hal ini dapat memengaruhi tombol `3` pada unit fisik Sanyo DS32224.

---

## 19. Troubleshooting, Timeout, Error, dan Pemulihan

| Pesan / Masalah | Penyebab | Langkah Pemulihan |
|---|---|---|
| **Tidak ada pemancar IR bawaan** | Ponsel tidak memiliki hardware `ConsumerIrManager` | Gunakan ponsel dengan IR blaster bawaan. Fitur AI/katalog di sprint lanjutan tetap dapat dibuka tanpa memblokir seluruh aplikasi. |
| **Frekuensi pembawa tidak didukung** | Emitter ponsel tidak mendukung frekuensi profil (mis. 38 kHz) | Pilih profil lain yang sesuai atau periksa spesifikasi emitter ponsel pada layar Perangkat. |
| **Waktu tunggu antrean IR habis (3 detik)** | Antrean transmisi serial penuh (`> 3` tunggu atau panggilan hardware sebelumnya lambat) | Tunggu hingga pengiriman sebelumnya selesai, lalu ketuk tombol kembali. |
| **Hasil transmisi tidak diketahui (`OUTCOME_UNKNOWN`)** | Panggilan native/Binder Android terganggu saat transmisi | Aplikasi **tidak** mengirim ulang otomatis agar TV tidak menerima perintah ganda. Periksa TV secara langsung sebelum mengetuk ulang. |
| **Batas waktu konfirmasi habis (10 detik)** | Pengguna belum memilih Ya/Tidak dalam 10 detik setelah Uji Daya | Ketuk **Uji Daya** lagi saat siap mengamati respons TV. |
| **Penyimpanan habis waktu setelah 5 detik** | Operasi Room/disk melebihi batas 5 detik | Ketuk **Simpan perangkat** lagi; sistem menggunakan `pairingId` yang sama agar tidak terjadi duplikasi data. |

---

## 20. FAQ & Informasi Lisensi

- **Apakah RemotePlus memerlukan internet atau login?** Tidak. Aplikasi bekerja lokal dan offline tanpa akun.
- **Mengapa status tertulis "belum terverifikasi" (`SENT_UNVERIFIED`)?** Karena sinyal inframerah konvensional hanya mengirim dari ponsel ke TV tanpa konfirmasi balik dari TV.
- **Lisensi Profil IR Starter**: Berkas profil TV starter berasal dari [Lucaslhm/Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) di bawah lisensi **CC0-1.0 (Creative Commons Zero v1.0 Universal)** dengan hash SHA-256 yang diverifikasi otomatis sebelum dekode.
