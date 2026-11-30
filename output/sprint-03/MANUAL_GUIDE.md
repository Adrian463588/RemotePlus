# Panduan Pengguna RemotePlus (Sprint 03)

RemotePlus adalah aplikasi remote inframerah (IR) universal, **Manual IR Lab & Kalibrasi**, serta **Asisten AI & Perintah Suara Lokal** untuk Android yang berjalan **100% offline-first** tanpa akun pengguna, tanpa server cloud, dan tanpa pelacakan telemetri.

---

## 1. Lisensi & Transparansi Data

- **Lisensi Kode Sumber**: **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, Copyright (c) 2026 Adrian Syah Abidin. Lihat berkas [LICENSE](../../LICENSE) dan [THIRD_PARTY_NOTICES.md](../../THIRD_PARTY_NOTICES.md).
- **Database IR Terpaket**: Berasal dari `Lucaslhm/Flipper-IRDB` (`CC0-1.0`) yang diverifikasi integritas SHA-256 secara otomatis oleh aplikasi.
- **Model AI Opsional (`Gemma 4 E2B IT`)**: Bobot model **tidak** disatukan ke dalam kode maupun APK. Pengguna mengunduh berkas `.litertlm` secara terpisah dan tetap tunduk pada **Gemma Terms of Use**.

---

## 2. Kebutuhan Sistem Minimum & Batasan Hardware

- **Sistem Operasi**: Android 8.0 (API 26) atau lebih baru (`targetSdk 36`).
- **Arsitektur CPU**: `arm64-v8a` (ponsel fisik) atau `x86_64` (emulator uji).
- **Pemancar IR Fisik (`ConsumerIrManager`)**: Diperlukan untuk mengendalikan TV, AC, kipas, dan elektronik fisik secara langsung. Pada ponsel/emulator tanpa pemancar IR bawaan, RemotePlus tetap dapat dibuka untuk menjelajahi katalog 15 kategori, menguji encoding protokol/waveform secara lokal, ekspor/impor JSON custom, dan meninjau pengaturan—namun tombol pancar fisik dinonaktifkan dengan status jujur **No built-in IR emitter**.
- **Panjang Gelombang Optik vs Carrier Frequency**:
  - Android hanya menyediakan pembacaan & pengaturan **carrier frequency** (dalam Hz) serta **durasi pulsa mark/space** (dalam mikrodetik / `µs`).
  - Aplikasi **tidak** dapat mengukur atau mengubah panjang gelombang fisik LED (misalnya `940 nm`), dan selalu mencantumkan penjelasan eksplisit `Optical wavelength: Not measured or configurable via Android APIs`.
- **Penerima IR USB Eksternal**: Jika tidak ada adaptor USB IR capture terverifikasi yang terpasang, bagian **External Learning** akan menampilkan status **Unsupported** tanpa simulasi palsu.

---

## 3. Memulai & Izin Kontekstual

RemotePlus **tidak** memunculkan popup izin apa pun saat pertama kali dibuka dan **tidak** pernah mengalihkan pengguna secara paksa ke Pengaturan Sistem:

1. **Tab `Devices`**: Menampilkan perangkat tersimpan (TV, AC, custom profile, dan kategori lain), filter ruangan/pencarian/favorit, kontrol **Rename / Edit Room**, serta status pemancar IR dan mesin native Rust.
2. **Menambah Perangkat (15 Kategori PRD)**:
   - Ketuk **Add TV device** pada `Devices` untuk masuk ke layar **Add a device**.
   - Pilih salah satu dari **15 kategori PRD** (`Air Conditioner`, `Television`, `Electric Fan`, `Set-top Box`, `Projector`, `DVD / Blu-ray`, `AV Receiver`, `Soundbar`, `HDMI Switch`, `Camera`, `Smart Box`, `Lighting`, `Air Purifier`, `Heater / Water Heater`, `Custom IR Remote`), atau ketik merek/model secara offline.
   - Uji tombol `Power` dan konfirmasi respons dalam **10 detik** sebelum menyimpan perangkat.
   - Jika perangkat tidak ditemukan, ketuk **Open Manual IR Lab**.

![Layar Utama Devices](evidence/01-devices-home.png)
![Pemilihan 15 Kategori Perangkat](evidence/06-add-device-15categories.png)

---

## 4. Menggunakan AC Full-State & Remote Universal

- **AC Remote (`LG AC 28-bit` & `Coolix AC 24-bit`)**:
  - Mengirimkan seluruh state sekaligus (**Power**, **Suhu 16–30 °C**, **Mode** Cool/Heat/Dry/Auto/Fan, **Kecepatan Kipas**, dan **Swing**) dengan kalkulasi checksum otomatis di mesin Rust.
  - Aplikasi menampilkan **Desired state** terpisah dari konfirmasi fisik, karena sinyal IR satu arah tidak dapat membaca balik suhu aktual unit AC (`SENT_UNVERIFIED`).
- **Riwayat Perintah Persisten (`command_receipts`)**: Setiap sinyal yang dikirim atau gagal (dari Remote manual, Manual IR Lab, maupun Asisten AI) dicatat persisten di database lokal Room v2 dan dapat ditinjau melalui tab **Settings**.

---

## 5. Manual IR Lab & Calibration (`Tab IR Lab`)

Manual IR Lab membantu pengujian perangkat lama atau belum terdaftar melalui dua mode:

1. **Easy Mode (`Discovery Terpandu`)**:
   - Pilih kategori elektronik target, lalu kirim pengujian satu per satu secara manual dengan jeda keamanan (`cooldown` `1,0 detik`) dan batas sesi **maksimal 20 uji** (untuk mencegah banjir transmisi IR).
   - Ketuk **It worked!** bila perangkat merespons untuk langsung memberi nama, ruangan, dan menyimpannya sebagai custom remote.
2. **Advanced Mode (`Carrier, Multi-Protokol, Waveform & JSON`)**:
   - Pilih **Carrier Frequency** (slider & preset `30 / 33 / 36 / 38 / 40 / 56 kHz`) yang difilter ketat terhadap **interval frekuensi disjoint** yang dilaporkan Android.
   - Pilih protokol (`NEC`, `NECext`, `Samsung32`, `Sony SIRC 12/15/20-bit`, `Philips RC5`, `Philips RC6`, `JVC`, atau `Raw Pulse (us)`), isi `Address (Hex)` / `Command (Hex)` atau daftar durasi `mark/space µs`.
   - Tinjau grafik **Encoded Waveform Preview** (`µs` scale, diberi label sebagai pratinjau hasil encoding, bukan pengukuran optik fisik).
   - Gunakan **Export JSON** dan **Import JSON** (melalui pemilih file standar Android SAF tanpa izin storage luas) untuk mencadangkan atau membagikan profil IR kustom.

![Manual IR Lab Easy Mode](evidence/02-ir-lab-easy.png)
![Manual IR Lab Advanced & Waveform Preview](evidence/03-ir-lab-advanced.png)

---

## 6. Asisten AI Lokal (`Gemma 4 E2B IT`) & Suara ID/EN (`Tab AI`)

- **Penggunaan Tanpa Bobot Model**: Aplikasi tetap berjalan normal tanpa mengunduh model AI; layar **Local Assistant** menjelaskan ukuran perkiraan (`~1.5–2.5 GB`) dan tautan ke Hugging Face (`litert-community/gemma-4-E2B-it-litert-lm`) beserta ketentuan **Gemma Terms of Use**.
- **Impor Model Offline via SAF**: Ketuk **Select `.litertlm` file** -> aplikasi memeriksa ruang penyimpanan internal, menyalin model secara atomik dengan indikator progres & tombol batal, lalu memverifikasi digest SHA-256 di Room.
- **Perintah Suara Dwibahasa (`ID / EN`)**:
  - Ketuk ikon mikrofon untuk push-to-talk (Bahasa Indonesia `id-ID` atau English `en-US`).
  - Izin `RECORD_AUDIO` **baru diminta saat tombol mic diketuk pertama kali**. Jika ditolak, pengguna tetap dapat mengetik perintah teks secara langsung atau menekan tombol **Open App Settings** secara manual bila Android memblokir permanen.
- **Pengaman Eksekusi Tool (`RemoteToolExecutor`)**: AI hanya dapat memanggil perintah tervalidasi atas perangkat tersimpan, akan meminta klarifikasi bila nama perangkat ambigu atau toggle daya tidak jelas, dan mencatat semua hasil ke `command_receipts` melalui antrean tunggal `IrDispatcher`.

![Local AI Assistant Gemma 4 E2B IT](evidence/04-local-ai-assistant.png)

---

## 7. Tools, Cadangan & Pengaturan (`Tab Settings`)

Melalui tab **Settings**, pengguna dapat:
- Membuka **Manual IR Lab & Calibration** secara cepat.
- Mengelola file `.litertlm` (Impor / Ganti / Hapus dari penyimpanan privat aplikasi).
- Melakukan **Export JSON** & **Import JSON** untuk seluruh custom IR remote melalui SAF.
- Melihat atau membersihkan **Command History** (`command_receipts`).
- Mengganti **Bahasa** (`English` / `Bahasa Indonesia`) serta **Tema Tampilan** (`System`, `Paper Light`, `Slate Dark`) secara langsung tanpa restart paksa.
- Membuka dialog **Third-Party Notices** dan verifikasi lisensi `GPL-3.0-or-later`.

![Tools & Settings](evidence/05-tools-settings.png)
