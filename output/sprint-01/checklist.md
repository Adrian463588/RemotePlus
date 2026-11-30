# Checklist Sprint 01

| Pemeriksaan | Status | Bukti atau batasan |
|---|---|---|
| FR01, skenario positif dan negatif, dan OpenSpec | PASS | Validasi OpenSpec strict dan tes capability mapping |
| Scope, modularitas, desain dan struktur folder | PASS | Empat modul core dan dua crate dipakai dari entry point nyata |
| Rust fmt, unit test dan Clippy | PASS | 1 uji Rust lulus dan Clippy menolak warning |
| Kotlin unit test, lint dan build | PASS | 14 uji lulus, build debug berhasil, lint 0 error dan 15 warning |
| JNI pada Android | PASS | Library x86_64 dari APK mengembalikan ABI 1 pada Android 13 |
| Deteksi pemancar dan carrier di ponsel fisik | BLOCKED | ADB hanya melihat emulator x86_64 tanpa pemancar. ABI arm64 terkemas |
| Pengiriman IR dan respons perangkat | N/A | Gate transmisi termasuk Sprint 02 |
| Offline dan privasi aplikasi | PASS | Mode pesawat, Wi-Fi dan data seluler nonaktif. Manifest diperiksa |
| UI, status, lokalisasi dan mode gelap | PASS | Emulator dan tiga uji instrumentasi. Bukti visual di `evidence/` |
| Aksesibilitas dasar | PASS | Target sentuh, scroll dan kontras token diperiksa |
| TalkBack manual, tablet dan foldable | NOT RUN | Konfigurasi tersebut belum tersedia dalam sesi uji |
| AI, SAF, STT, dan hasil perangkat dari perintah | N/A | Belum masuk ruang lingkup Sprint 01 |
| Audit izin, dependensi dan sumber aset | PASS | Izin manifest, runtime OSV, POM yang tersedia, Rust lockfile, serta aset gambar orisinal diperiksa. SBOM dan audit lisensi lengkap masuk rilis |
| Review independen dan kebersihan Git | PASS | Review berikutnya juga memeriksa varian layar lebar dan konfigurasi lokal. Berkas build dikecualikan |
| Gate Sprint 01 | BLOCKED | Masih memerlukan deteksi positif pada ponsel ber-IR |
