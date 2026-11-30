# Matriks Kompatibilitas Perangkat — RemotePlus (Sprint 02)

RemotePlus tidak mengklaim kompatibilitas seluruh merek atau model secara menyeluruh. Dukungan setiap kategori dan model hanya berlaku jika tersedia profil IR yang valid dan teraudit di repositori.

## 1. Profil TV yang dibundel di Sprint 02

| Kategori | Merek | Model | Protokol | Frekuensi | Jumlah Tombol | Daftar Perintah yang Didukung | Sumber & Lisensi | Commit & SHA-256 Lokal | Status Verifikasi |
|---|---|---|---|---:|---|---|---|---|---|
| TV | Continental Edison | `CELD55SQLDV24B6` | `NECext` | 38.000 Hz | 24 | `Power`, `Vol_up`, `Vol_dn`, `Mute`, `Ch_next`, `Up`, `Down`, `Left`, `Right`, `OK`, `Input`, `Satellite`, `USB`, `Settings`, `App_Menu`, `Account`, `Home`, `Exit`, `Record`, `Netflix`, `YouTube`, `Prime_Video`, `Disney_Plus`, `Pair_Remote` | [Lucaslhm/Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) · `TVs/ContinentalEdison/ContinentalEdison_CELD55SQLDV24B6.ir` (`CC0-1.0`) | Commit `ad169afae8e3b5d5524a983efa073f2a351931a2` · SHA-256 `9b6d9d2261dac03538c4af87a05bc6242e9f6039c47cc3a05b7d98258475a4e1` | **Software & JNI PASS** (24 frame 67-timing valid); **TV Fisik BLOCKED** |
| TV | Sanyo | `DS32224` | `NEC` | 38.000 Hz | 24 | `Power`, `Input`, `Reset`, `Vol_down`, `Vol_up`, `Ch_up`, `Ch_down`, `0`–`9`, `Caption`, `Sleep`, `Menu`, `Recall`, `Mute`, `Display`, `V_guide` | [Lucaslhm/Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) · `TVs/Sanyo/Sanyo_ds32224.ir` (`CC0-1.0`) | Commit `a5aabbbd3c6344a18137760be100954dbe3fb6ea` · SHA-256 `41c3d46324c457b7b27a13512e1dcabba95ea01a1b87fd53cc6335b40423c362` | **Software & JNI PASS** (24 frame 67-timing valid); **TV Fisik BLOCKED**. Catatan upstream: tombol `3` dan `6` sama-sama memakai kode `06 00 00 00` pada berkas Flipper-IRDB asli |

## 2. Dukungan format parser & protokol IR saat ini (`native/ir-core`)

| Protokol / Format | Status di Sprint 02 | Batasan Teknis |
|---|---|---|
| `NEC` (8-bit address, 8-bit command) | **IMPLEMENTED** | 38.000 Hz, 67 timing per frame (`67.980 µs`), diverifikasi terhadap vektor `infrared_encoder_nec.c` Flipper Zero |
| `NECext` (16-bit address, 16-bit command) | **IMPLEMENTED** | 38.000 Hz, 67 timing per frame (`<= 86.060 µs`), LSB-first per byte |
| Flipper `.ir` `type: raw` | **IMPLEMENTED (Parser)** | `frequency` `10.000–1.000.000 Hz`, `0.0 < duty_cycle <= 1.0`, `1..1024` timing positif, total durasi `< 2.000.000 µs` (impor SAF pengguna menyusul di Sprint 06) |
| Protokol lain (`NEC42`, `Samsung32`, `RC5`, `RC6`, `SIRC`, AC stateful) | **REJECTED / FUTURE SPRINT** | Parser menolak protokol tidak dikenal secara deterministik agar tidak mengirim sinyal tebakan |

## 3. Cakupan kategori perangkat PRD (FR01–FR16)

| Kategori PRD | Status Saat Ini | Sprint Rencana | Catatan |
|---|---|---|---|
| Television / Smart TV | **PARTIAL (2 profil TV starter)** | Sprint 02–03 | Parser, katalog offline, pairing, dan remote kapabilitas berfungsi; butuh verifikasi TV fisik |
| AC / Air Conditioner | **MISSING** | Sprint 03 | Memerlukan full-state encoding + checksum per protokol |
| Electric Fan | **MISSING** | Sprint 03 | Memerlukan profil & kontrol speed/swing/timer |
| Set-top Box / Satellite Receiver | **MISSING** | Sprint 03 / 06 | Belum ada profil teraudit di aset |
| Projector | **MISSING** | Sprint 03 | Belum ada profil teraudit di aset |
| DVD / Blu-ray Player | **MISSING** | Sprint 06 | Kategori ekstensi |
| AV Receiver | **MISSING** | Sprint 06 | Kategori ekstensi |
| Soundbar / Home Theater | **MISSING** | Sprint 06 | Kategori ekstensi |
| HDMI Switch | **MISSING** | Sprint 06 | Kategori ekstensi |
| Camera | **MISSING** | Sprint 06 | Kategori ekstensi |
| Smart Box | **MISSING** | Sprint 06 | Kategori ekstensi |
| Lighting | **MISSING** | Sprint 06 | Kategori ekstensi |
| Air Purifier | **MISSING** | Sprint 06 | Kategori ekstensi |
| Water Heater | **MISSING** | Sprint 06 | Kategori ekstensi; aktivasi butuh konfirmasi eksplisit (FR12) |
| Custom IR Remote | **MISSING** | Sprint 06 | Impor SAF Pronto Hex / LIRC / IRPlus / Flipper IR |
| USB IR Dongle / Receiver | **MISSING** | Sprint 07 | Hanya diaktifkan setelah verifikasi kompatibilitas adapter nyata (FR15) |
