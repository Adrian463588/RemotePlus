# Hasil Uji Sprint 02

Dijalankan pada 30 November 2026 (Asia/Jakarta). Host Windows dengan JDK 21 untuk Gradle (target JVM 17), Android SDK 36, NDK `28.0.13004108`, Rust `1.100.0`, `cargo-ndk` `4.1.2`. Perangkat uji Android: emulator `codex_psikotes_api33` (`emulator-5556`, API 33 / Android 13, ABI `x86_64`, tanpa `android.hardware.consumerir`, mode pesawat aktif, Wi-Fi dan data seluler nonaktif).

## Ringkasan perintah & exit code

| Pemeriksaan / Perintah | Exit | Hasil |
|---|---:|---|
| `npx --yes @fission-ai/openspec@2.2.0 validate --all --strict` | 0 | `sprint-01-foundation` dan `sprint-02-ir-pairing` valid |
| `cargo fmt --all -- --check` (dari `native`) | 0 | Format Rust bersih |
| `cargo test --workspace --locked` (dari `native`) | 0 | 9 lulus (`ir-core`: 7, `ir-jni`: 2), 0 gagal |
| `cargo clippy --workspace --all-targets --locked -- -D warnings` (dari `native`) | 0 | 0 warning, 0 error |
| `.\gradlew.bat :app:assembleDebug` | 0 | APK terbangun (`12.832.217` byte, ABI `arm64-v8a` dan `x86_64`) |
| `.\gradlew.bat :app:testDebugUnitTest :core:nativebridge:testDebugUnitTest :core:remote:testDebugUnitTest :core:database:testDebugUnitTest :feature:devices:testDebugUnitTest :feature:remote:testDebugUnitTest` | 0 | 41 unit test lulus, 0 gagal, 0 dilewati |
| `.\gradlew.bat :app:lintDebug` | 0 | 0 error, 22 warning (20 saran pembaruan versi dependensi + 2 atribut manifest API 31/33 bawaan) |
| `.\gradlew.bat :app:connectedDebugAndroidTest :core:database:connectedDebugAndroidTest` (`ANDROID_SERIAL=emulator-5556`) | 0 | `:app`: 7 lulus, 1 dilewati (`actualIrDeviceShowsPlatformCarrierRanges` via `assumeTrue`), 0 gagal; `:core:database`: 1 lulus, 0 gagal |
| `llvm-readobj --dyn-syms --program-headers libremoteplus_ir.so` (`arm64-v8a`) | 0 | `PT_LOAD` alignment `16384` (16 KB); simbol `nativeAbiVersion` dan `nativeDecodeIrProfile` diekspor |
| `apksigner verify` & `zipalign -c -P 16 4` pada `app-debug.apk` | 0 | APK valid (v2 signature, alignment lulus) |
| `.\gradlew.bat :app:dependencies --configuration debugRuntimeClasspath` + OSV `querybatch` | 0 | 211 koordinat Maven runtime diperiksa; 0 kerentanan dilaporkan |

## Rincian unit test Kotlin (41/41 lulus)

- `:app`: `DeviceStatusViewModelTest` (5 lulus)
- `:core:nativebridge`: `IrProfileDecodeTest` (3 lulus), `NativeBridgeTest` (5 lulus)
- `:core:remote`: `BundledTvCatalogTest` (4 lulus), `IrCapabilityProbeTest` (7 lulus), `IrDispatcherTest` (4 lulus)
- `:core:database`: `RoomDeviceRepositoryTest` (3 lulus)
- `:feature:devices`: `AddDeviceViewModelTest` (3 lulus), `DevicesHomeViewModelTest` (1 lulus), `PairDeviceViewModelTest` (4 lulus)
- `:feature:remote`: `TvRemoteViewModelTest` (2 lulus)

## Rincian instrumentation test pada `emulator-5556`

- `DeviceStatusAndroidTest.packagedRustLibraryProvidesExpectedAbi`: PASS (ABI 1)
- `DeviceStatusAndroidTest.actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`: PASS (target sentuh tombol Refresh `>= 48 dp`)
- `DeviceStatusAndroidTest.actualIrDeviceShowsPlatformCarrierRanges`: SKIPPED (`FEATURE_CONSUMER_IR == false` pada emulator)
- `DeviceStatusAndroidTest.timeoutRemainsVisibleWhileRetryWaitsForThePreviousCheck`: PASS
- `DeviceStatusAndroidTest.statusScreenShowsCheckingPositiveRangesAndErrorWithRecovery`: PASS
- `TvPairingAndRemoteAndroidTest.packagedRustJniDecodesBothBundledTvProfilesAndRejectsMalformedBytes`: PASS (24 sinyal terdekode untuk kedua profil TV; input cacat ditolak JNI)
- `TvPairingAndRemoteAndroidTest.addAndPairFlowSearchesOfflineAndBlocksSavingWithoutIrConfirmation`: PASS (pencarian `Sanyo` offline, navigasi ke Pair, tombol `Test Power >= 48 dp`, tampil `No built-in IR emitter`, tombol Save tetap terkunci)
- `TvPairingAndRemoteAndroidTest.savedRemoteShowsOnlyProfileSupportedKeysAndSentUnverifiedReceipt`: PASS (mode gelap, tombol `OK` yang tidak ada di profil tidak dirender, `SENT_UNVERIFIED` tampil)
- `PairedDeviceDaoAndroidTest.idempotentSavePersistsSingleRowAndDeletesCleanly`: PASS (Room SQLite nyata, idempoten pada `pairing_id`, hapus berhasil)

## Detail APK & bukti visual

- **Package**: `com.remoteplus` (`versionCode = 1`, `versionName = "0.1.0"`, `minSdk = 26`, `targetSdk = 36`)
- **Ukuran APK**: `12.832.217` byte (`~12,24 MB`)
- **SHA-256 APK**: `658A20E840F5714062793D87A4A0DCDF8D1CD5D4D1BC274B2856C941057FA5B8`
- **Izin Manifest**: `android.permission.TRANSMIT_IR` dan `com.remoteplus.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; `uses-feature android.hardware.consumerir` (`required=false`).
- **Room Schema**: diekspor di `core/database/schemas/com.remoteplus.core.database.RemotePlusDatabase/1.json`.
- **Bukti FigCraft & Emulator**:
  - [FigCraft 6 layar Sprint 02](evidence/figcraft-sprint02-overview.png)
  - [Emulator Devices Light EN](evidence/emulator-devices-light-en.png)
  - [Emulator Add Device Light EN](evidence/emulator-add-light-en.png)
  - [Emulator Pair Pre-Test Light EN](evidence/emulator-pair-pretest-light-en.png)
  - [Emulator Pair Receipt No Emitter Light EN](evidence/emulator-pair-receipt-light-en.png)
  - [Emulator Devices Dark ID 200%](evidence/emulator-devices-dark-id-font200.png)
  - [Emulator Add Device Dark ID 200%](evidence/emulator-add-dark-id-font200.png)
  - [Emulator Add Device Dark ID 130%](evidence/emulator-add-dark-id-font130.png)

## Blocker fisik

- **Ponsel dengan pemancar IR + TV nyata**: `BLOCKED`. Tidak ada perangkat Android fisik dengan `android.hardware.consumerir` dan unit TV target (Continental Edison `CELD55SQLDV24B6` / Sanyo `DS32224`) yang tersambung ke host pengujian.
