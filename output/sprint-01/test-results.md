# Hasil uji Sprint 01

Dijalankan pada 30 November 2026 waktu Asia/Jakarta. Host Windows dengan JDK 21 untuk Gradle dan target bytecode 17. SDK Android 36, NDK 28.0.13004108, Rust 1.100.0, cargo-ndk 4.1.2, dan RTK 0.37.2. Emulator Android 13 API 33, ABI `x86_64`, tanpa fitur `android.hardware.consumerir`. Mode pesawat aktif. Status Wi-Fi dan data seluler masing-masing 0.

| Pemeriksaan atau perintah | Exit | Hasil |
|---|---:|---|
| `npm exec --yes --package @fission-ai/openspec@2.2.0 -- openspec validate sprint-01-foundation --strict` | 0 | Skenario OpenSpec valid |
| `cargo fmt --all -- --check` dari `native` | 0 | Format lulus |
| `cargo test --workspace --locked` dari `native` | 0 | 1 uji ABI lulus |
| `cargo clippy --workspace --all-targets --locked -- -D warnings` dari `native` | 0 | Lulus |
| `gradlew.bat :app:assembleDebug` | 0 | APK terbangun dan kedua ABI terkemas |
| `gradlew.bat :app:testDebugUnitTest :core:remote:testDebugUnitTest :core:nativebridge:testDebugUnitTest` | 0 | 14 uji lulus. 2 ViewModel, 7 deteksi perangkat keras, 5 bridge |
| `gradlew.bat :app:lintDebug` | 0 | 0 error, 15 warning versi dependensi, atribut Android 13 dan aturan backup Android 12+ |
| `gradlew.bat :app:connectedDebugAndroidTest` | 0 | 3 lulus, 0 gagal, 0 terlewat |
| `aapt dump badging`, `apksigner verify`, `zipalign -c -P 16 4` | 0 | APK valid, IR opsional, ABI lengkap, alignment APK lulus |
| `adb devices -l` dan `adb shell pm has-feature android.hardware.consumerir` | 0 | Hanya emulator. Fitur IR dilaporkan `false` |
| `gradlew.bat :app:dependencies --configuration debugRuntimeClasspath` dan OSV `querybatch` | 0 | 93 koordinat Maven runtime diperiksa. OSV mengembalikan 0 advisori untuk input tersebut |

Pada emulator, uji instrumentasi memanggil JNI dari APK dan menerima ABI 1. Alur perangkat nyata pada emulator menampilkan ketiadaan pemancar, menerima tombol Periksa lagi, dan menguji target sentuh minimal 48 dp di kedua dimensi. Skenario Compose yang terkontrol memeriksa loading (tombol nonaktif), satu rentang dan satu frekuensi diskret, error izin, error library, dan pemulihan melalui tombol. Skenario positif terkontrol memakai fixture.

**Bukti visual.** Tampilan diperiksa pada emulator portrait Inggris tema terang 100%, portrait Indonesia tema gelap 200%, serta landscape Indonesia tema gelap 130%. Status IR tampil lebih awal pada landscape setelah ilustrasi dipindahkan ke samping. Scroll mencapai status mesin lokal pada 200% dan landscape. Review token independen mengukur rasio kontras minimum 6,63:1 untuk tema terang dan 7,83:1 untuk tema gelap pada 10 pasangan teks yang diperiksa per tema. TalkBack manual, tablet, foldable, dan ponsel Android 26 belum diuji.

- [FigCraft semua status](evidence/figcraft-states.png) dan [FigCraft landscape](evidence/figcraft-landscape.png)
- [Portrait Inggris](evidence/emulator-light-en.png)
- [Indonesia gelap 200%](evidence/emulator-dark-id-font200.png) dan [bagian bawah](evidence/emulator-dark-id-font200-scrolled.png)
- [Landscape 130%](evidence/emulator-landscape-id-font130.png) dan [bagian bawah](evidence/emulator-landscape-id-font130-scrolled.png)

**APK.** `com.remoteplus` versi `0.1.0`, 12.317.824 byte. SHA-256 `E4D77A1FB0B79735E46A6643DED47F3F6192AB4D96D478EEBF32C62FFE51BA85`. Kedua file `libremoteplus_ir.so` mengekspor simbol JNI yang sesuai dan memiliki alignment segmen ELF 16 KB. Manifest debug mendeklarasikan `TRANSMIT_IR` untuk pembacaan carrier dan izin signature internal dari AndroidX. Inventaris manifest menunjukkan tidak ada izin internet, mikrofon, atau penyimpanan. [ConsumerIrManager](https://developer.android.com/reference/android/hardware/ConsumerIrManager) · [Enforcement layanan AOSP](https://github.com/aosp-mirror/platform_frameworks_base/blob/master/services/core/java/com/android/server/ConsumerIrService.java)

**Uji awal dan koreksi.** Uji Rust merah saat ABI masih 0. Uji ViewModel merah sebelum kelas produksi ditambahkan. Uji mapping IR merah saat kontradiksi flag perangkat keras masih diperlakukan sebagai pemancar absen. Build native pertama gagal karena opsi API cargo-ndk menggunakan `-p` dan telah dikoreksi menjadi `--platform`. Saat kegagalan itu, cargo-ndk mencetak variabel lingkungan ke log eksekusi. Proses build sekarang menerima daftar variabel toolchain terbatas. Log mentah tidak disalin ke repositori. Uji tinggi target sentuh awal gagal pada perbandingan dp pecahan dan kemudian memeriksa dimensi dalam piksel sesuai density.

**Dependensi dan provenance.** Crate aplikasi hanya memiliki dependensi lokal. APK belum memuat data profil IR, model, atau audio. Ilustrasi RemotePlus dibuat untuk proyek ini. Metadata POM yang tersedia mengidentifikasi 41 entri berlisensi Apache 2.0. Untuk 52 koordinat lainnya, metadata lisensi tidak ditemukan dari cache yang diaudit. Inventaris lisensi penuh dan SBOM masih merupakan pekerjaan rilis. [OSV Query API](https://google.github.io/osv.dev/post-v1-querybatch/)

**Ponsel fisik.** BLOCKED. Hubungkan ponsel dengan pemancar IR melalui ADB, pasang APK, lalu catat tampilan status dan rentang dalam Hz serta hasil pemeriksaan ABI. Sinyal IR fisik dan respons perangkat tidak termasuk gate Sprint 01.
