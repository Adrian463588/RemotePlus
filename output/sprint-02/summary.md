# RemotePlus Sprint 02

## Ringkasan hasil

Sprint 02 mengimplementasikan alur lengkap penemuan profil TV offline, dekode Flipper IR v1 (`NEC`, `NECext`, dan `raw`) di Rust melalui JNI, antrean transmisi serial Android berbatas waktu, konfirmasi respons fisik 10 detik sebelum penyimpanan, persistensi Room yang idempoten, serta layar kontrol remote TV berbasis kapabilitas profil.

| Area / Modul | Implementasi |
|---|---|
| `native/ir-core` & `native/ir-jni` | Encoder golden-vector `NEC` dan `NECext` (67 timing, 38 kHz), parser Flipper IR v1 terikat batas ukuran/durasi, proteksi panic FFI (`catch_unwind` + `jni-sys`), serta simbol JNI `nativeDecodeIrProfile` untuk `arm64-v8a` dan `x86_64`. |
| `core:model` | `IrFrame` dengan defensive copy dan batas `< 2 detik` (`1.999.999 µs`), `RemoteTimeouts` terpusat (`5s` probe/DB, `3s` antrean IR, `10s` konfirmasi pairing), serta model katalog dan perangkat TV. |
| `core:nativebridge` | Validasi ukuran byte sebelum JNI (`1..65.536`), `decodeIrProfile`, dan validasi ulang struktur packed integer output (`1..64` sinyal, nama unik case-insensitive ASCII grafis, durasi positif `< 2s`). |
| `core:remote` | `IrDispatcher` serial (maksimal 1 aktif + 3 antrean, timeout 3 detik, supresi `requestId` duplikat, non-cancellable in-flight Android `ConsumerIrManager.transmit`, tanpa retry otomatis pada `OUTCOME_UNKNOWN`), `AndroidIrTransport`, dan `BundledTvCatalog` dengan verifikasi SHA-256. |
| `core:database` | `RemotePlusDatabase` (Room v1, `exportSchema = true`), `PairedDeviceEntity` dengan indeks unik `pairing_id`, `PairedDeviceDao.saveIdempotent`, serta `RoomDeviceRepository` dengan batas tunggu 5 detik. |
| `core:designsystem` | Token paper/ink/sage/sky/ochre konsisten, `ReceiptBanner` (`liveRegion = Polite`), dan `RemoteKeyButton` minimal sentuh `48dp × 48dp`. |
| `feature:devices` | `DevicesHomeRoute`, `AddDeviceRoute` (pencarian offline merek/model, state kosong/error), dan `PairDeviceRoute` (uji tombol Power, status `SENT_UNVERIFIED`, jendela konfirmasi 10 detik, serta penyimpanan idempoten ke Room). |
| `feature:remote` | `TvRemoteRoute` yang membangun kontrol (Power, Input, Mute, Vol, Ch, D-pad/Nav, Keypad 0–9, tombol tambahan) murni dari sinyal yang tersedia pada profil tersimpan. |
| `app` | Composition root `RemotePlusContainer` dan Compose Navigation (`devices`, `add`, `pair/{profileId}`, `remote/{deviceId}`) tanpa menu placeholder. |
| `design` & `openspec` | Prototipe FigCraft [sprint-02-tv-pairing.figcraft](../../design/sprint-02-tv-pairing.figcraft) serta spesifikasi dan task di [OpenSpec Sprint 02](../../openspec/changes/sprint-02-ir-pairing/proposal.md). |

## Cakupan requirement (FR)

- **FR01**: Dipertahankan pada `DevicesHomeScreen` (deteksi pemancar dan rentang carrier, pemulihan timeout 5 detik, status Rust ABI 1). Verifikasi fisik IR positif tetap `BLOCKED`.
- **FR02**: Pencarian offline berdasarkan merek/model (`Continental Edison CELD55SQLDV24B6`, `Sanyo DS32224`), pengujian tombol `Power`, konfirmasi pengguna 10 detik, dan penyimpanan idempoten terpenuhi di software.
- **FR03 & FR05 (subset TV)**: Kontrol TV sesuai kapabilitas profil terhubung ke `IrDispatcher` dan `ConsumerIrManager`. Transmisi fisik ke TV nyata berstatus `BLOCKED`.
- **FR06 (subset Sprint 02)**: Persistensi Room (nama, ruangan, profil, `pairing_id` unik), filter ruangan/pencarian, dan penghapusan perangkat dengan dialog konfirmasi terverifikasi.
- **FR07 (subset parser)**: Parser Rust Flipper v1 (`NEC`, `NECext`, `raw`) dan penolakan input cacat terverifikasi pada unit test Rust, Kotlin, dan JNI di emulator.
- **FR11 (groundwork sesi)**: `IrSendReceipt` membedakan `SENT_UNVERIFIED` dari `NO_EMITTER`, `UNSUPPORTED_CARRIER`, `QUEUE_TIMEOUT`, `BUSY`, `OUTCOME_UNKNOWN`, `DUPLICATE`, dan `ACCESS_DENIED` tanpa mengklaim status fisik TV.

## Keputusan & audit penting

1. **Provenance dan lisensi aset IR**: Kedua berkas `.ir` di `app/src/main/assets/ir/tv/` diverifikasi cocok byte-for-byte (SHA-256) dengan repositori `Lucaslhm/Flipper-IRDB` (lisensi `CC0-1.0`). Pada `sanyo-ds32224.ir`, upstream mencatat kode perintah yang identik (`06 00 00 00`) untuk tombol `3` dan `6`; berkas dibiarkan asli sesuai upstream dan dicatat di [device-compatibility.md](device-compatibility.md).
2. **Keamanan & privasi**: Manifest aplikasi hanya meminta `android.permission.TRANSMIT_IR` (dengan `android:required="false"` pada fitur `consumerir`). Tidak ada izin internet, mikrofon, atau penyimpanan eksternal. Pemindaian OSV atas 211 koordinat runtime Maven menghasilkan 0 kerentanan.
3. **Status Git**: Seluruh berkas berada di cabang `main` tanpa commit atau push otomatis sesuai aturan `AGENTS.md`.

## Gate & blocker

- **Gate Sprint 02: BLOCKED (Hardware fisik tidak tersedia)**. Emulator `codex_psikotes_api33` (`emulator-5556`) tidak memiliki fitur `android.hardware.consumerir`, dan belum ada ponsel ber-IR + unit TV fisik yang terhubung. Sesuai `AGENTS.md` dan `PRD.md`, Sprint 03 (AC full-state) tidak dimulai sebelum gate transmisi TV fisik terpenuhi atau penundaannya disetujui pengguna.

## Dokumen serah terima

- [Checklist Sprint 02](checklist.md)
- [Hasil Uji](test-results.md)
- [Matriks Kompatibilitas Perangkat](device-compatibility.md)
- [Matriks Cakupan Layar & Navigasi](screen-coverage.md)
- [Panduan Pengguna (Indonesia)](MANUAL_GUIDE.md)
- [APK Debug](../../app/build/outputs/apk/debug/app-debug.apk)
