# RemotePlus Sprint 01

## Hasil

Fondasi Android offline berjalan dari `ConsumerIrManager` dan Rust JNI melalui ViewModel ke layar Perangkat di Jetpack Compose. Deteksi FR01 membedakan pemancar yang absen, rentang carrier yang valid, dan kegagalan layanan. Status Rust ABI dilaporkan terpisah. Tombol Periksa lagi menjalankan ulang pemeriksaan dan menahan klik berulang selama proses berlangsung.

| Area | Perubahan |
|---|---|
| `app` | Compose Material 3, bahasa Inggris dan Indonesia, tema terang/gelap, dan ViewModel dengan `StateFlow` |
| `core:model` dan `core:remote` | Kontrak serta pemeriksaan kemampuan IR Android |
| `core:nativebridge` dan `native` | Bridge Kotlin–Rust ABI 1 dan paket `arm64-v8a` serta `x86_64` |
| `core:designsystem` dan `design` | Token tema, ilustrasi remote orisinal, dan sumber FigCraft yang dapat diedit |
| `openspec` | [Perubahan Sprint 01](../../openspec/changes/sprint-01-foundation/proposal.md) dan [skenario FR01](../../openspec/changes/sprint-01-foundation/specs/ir-foundation/spec.md) |

Layar memiliki satu tujuan aktif. Navigasi ke penambahan perangkat, remote, AI dan pengaturan mengikuti sprint yang menyediakan alurnya. Untuk jendela lebar dengan tinggi kurang dari 480 dp, ilustrasi berpindah ke samping agar status IR muncul lebih awal. Panel pemuatan memakai indikator nyata dan tombol dinonaktifkan.

Gradle 8.13, AGP 8.13.2, Kotlin 2.3.0, SDK 36, minSdk 26, NDK 28.0.13004108, Rust 1.100.0, dan cargo-ndk 4.1.2 dipilih untuk build ini. APK menggunakan SDK 36 sebagai target debug. [Kompatibilitas AGP](https://developer.android.com/build/releases/agp-8-13-0-release-notes)

## Serah terima

- [APK debug](../../app/build/outputs/apk/debug/app-debug.apk)
- [Desain FigCraft](../../design/sprint-01-devices.figcraft)
- [Checklist](checklist.md) dan [hasil uji](test-results.md)

Gate Sprint 01 berstatus **BLOCKED** karena ponsel dengan pemancar IR belum tersambung. Sprint 02 menunggu verifikasi deteksi positif dan pembacaan carrier pada ponsel tersebut.

Git diinisialisasi di `main` tanpa commit. Status akhir berisi berkas lokal yang belum di-stage. Empat dokumen sumber cocok dengan SHA-256 awal. Review independen memeriksa sumber baru dan APK. Pemeriksaan whitespace membandingkan berkas teks baru dengan `/dev/null`.
