# Hasil Uji Sprint 03

Dijalankan pada 30 November 2026 (Asia/Jakarta). Lingkungan host: Windows 11, JDK 21 (target bytecode JVM 17), Android SDK 36 (`build-tools` `36.0.0`), NDK `28.0.13004108`, Rust toolchain stabil (`cargo-ndk`). Perangkat uji Android: emulator `codex_psikotes_api33` (`emulator-5556` / `127.0.0.1:5557`, Android 13 / API 33, ABI `x86_64`, **tanpa** fitur `android.hardware.consumerir`, mode pesawat aktif).

## Ringkasan eksekusi terverifikasi (Pasca suntingan kode terakhir)

| Pemeriksaan / Perintah | Exit | Ringkasan hasil teramati |
|---|---:|---|
| `npx @fission-ai/openspec validate --all --strict` | 0 | `sprint-01-foundation`, `sprint-02-ir-pairing`, `sprint-03-ir-lab-ai-release` valid (`3 passed, 0 failed`). |
| `cargo fmt --all -- --check` (di `native`) | 0 | Formatting Rust workspace bersih. |
| `cargo test --workspace --locked` (di `native`) | 0 | **12/12 lulus** (`ir-core`: 10, `ir-jni`: 2), 0 gagal. |
| `cargo clippy --workspace --all-targets --locked -- -D warnings` (di `native`) | 0 | 0 warning, 0 error. |
| `.\gradlew.bat :core:model:test :core:nativebridge:testDebugUnitTest :core:remote:testDebugUnitTest :core:database:testDebugUnitTest :core:ai:testDebugUnitTest :core:speech:testDebugUnitTest :feature:devices:testDebugUnitTest :feature:remote:testDebugUnitTest :feature:assistant:testDebugUnitTest :feature:settings:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:lintDebug :core:database:connectedDebugAndroidTest :app:connectedDebugAndroidTest` | 0 | `BUILD SUCCESSFUL` (`964 actionable tasks`). Detail seluruh suite tercantum di bawah. |
| `apksigner.bat verify --verbose app-debug.apk` | 0 | Valid (`Verified using v2 scheme: true`). |
| `zipalign.exe -c -P 16 4` (`app-debug.apk` & `app-release-unsigned.apk`) | 0 | Keduanya lulus alignment 16 KB page boundary. |
| `llvm-readobj.exe` (`libremoteplus_ir.so` `arm64-v8a`) | 0 | Seluruh `PT_LOAD` segment memiliki `Alignment: 16384`; 4 simbol `NativeBridge` (`nativeAbiVersion`, `nativeDecodeIrProfile`, `nativeEncodeAcState`, `nativeEncodeManualSignal`) diekspor. |
| Audit kerentanan OSV (`releaseRuntimeClasspath` + `jni-sys:0.3.1`) | 0 | 244 koordinat paket diperiksa; **0 paket rentan** ditemukan (tidak ada penambahan dependensi setelah pemindaian). |

## Rincian Unit Test Rust (12/12 lulus)

- `ir-core` (10 lulus): `nec_zero_frame_matches_flipper_golden_vector`, `necext_lsb_first_encoding_matches_continental_edison_power`, `encodes_samsung32_sirc_rc5_rc6_jvc_golden_vectors`, `encodes_lg_ac_28bit_and_coolix_ac_24bit_with_checksums_and_bounds`, `parses_valid_flipper_raw_record`, `parses_both_bundled_tv_profiles_end_to_end`, `parses_all_sprint03_multi_category_flipper_ir_assets`, `enforces_max_signals_and_max_timings_bounds`, `rejects_malformed_and_out_of_bounds_profiles`, `deterministic_fuzz_never_panics_on_arbitrary_bytes`.
- `ir-jni` (2 lulus): `exports_version_one_to_the_android_bridge`, `null_jni_pointers_return_null_without_panicking`.

## Rincian Unit Test Kotlin JVM (58/58 lulus, 0 gagal, 0 dilewati)

| Modul | Berkas Uji | Lulus |
|---|---|---:|
| `:core:model` | *Kompilasi model Kotlin murni tervalidasi saat `:core:model:test` & diuji lintas consumer* | — |
| `:core:nativebridge` | `IrProfileDecodeTest` (3), `ManualAndAcBridgeTest` (3), `NativeBridgeTest` (5) | 11 |
| `:core:remote` | `BundledTvCatalogTest` (4), `CoreRemoteExtendedTest` (3), `IrCapabilityProbeTest` (7), `IrDispatcherTest` (4) | 18 |
| `:core:database` | `RoomDeviceRepositoryTest` (3) | 3 |
| `:core:ai` | `RemoteAiAndToolExecutorTest` (4) | 4 |
| `:core:speech` | `SpeechRecognizerAdapterTest` (2) | 2 |
| `:feature:devices` | `AddDeviceViewModelTest` (3), `DevicesHomeViewModelTest` (1), `ManualIrLabViewModelTest` (2), `PairDeviceViewModelTest` (4) | 10 |
| `:feature:remote` | `AcRemoteViewModelTest` (1), `TvRemoteViewModelTest` (2) | 3 |
| `:feature:assistant` | `AssistantViewModelContractTest` (1) | 1 |
| `:feature:settings` | `ToolsSettingsContractTest` (1) | 1 |
| `:app` | `DeviceStatusViewModelTest` (5) | 5 |

## Rincian Android Instrumentation Tests (`codex_psikotes_api33`, API 33 `x86_64`)

1. **`:core:database:connectedDebugAndroidTest`** (`2/2` PASS, 0 gagal, 0 dilewati):
   - `DatabaseMigrationTest.migrate1To2PreservesExistingPairedDevicesAndCreatesV2Tables`: PASS (memastikan data `paired_devices` Room v1 tetap utuh pasca `MIGRATION_1_2` dan tabel v2 valid).
   - `PairedDeviceDaoAndroidTest.idempotentSavePersistsSingleRowAndDeletesCleanly`: PASS.
2. **`:app:connectedDebugAndroidTest`** (`9` total: **8 PASS, 1 SKIPPED**, 0 gagal):
   - `DeviceStatusAndroidTest.packagedRustLibraryProvidesExpectedAbi`: PASS
   - `DeviceStatusAndroidTest.actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`: PASS
   - `DeviceStatusAndroidTest.actualIrDeviceShowsPlatformCarrierRanges`: **SKIPPED** (melewati `assumeTrue` secara jujur karena emulator tidak memiliki `android.hardware.consumerir`)
   - `DeviceStatusAndroidTest.timeoutRemainsVisibleWhileRetryWaitsForThePreviousCheck`: PASS
   - `DeviceStatusAndroidTest.statusScreenShowsCheckingPositiveRangesAndErrorWithRecovery`: PASS
   - `TvPairingAndRemoteAndroidTest.packagedRustJniDecodesBothBundledTvProfilesAndRejectsMalformedBytes`: PASS
   - `TvPairingAndRemoteAndroidTest.addAndPairFlowSearchesOfflineAndBlocksSavingWithoutIrConfirmation`: PASS
   - `TvPairingAndRemoteAndroidTest.savedRemoteShowsOnlyProfileSupportedKeysAndSentUnverifiedReceipt`: PASS
   - `Sprint03EndToEndAndroidTest.noStartupMicrophonePermissionAndFourTabNavigationEndToEnd`: PASS (verifikasi `RECORD_AUDIO` tetap `PERMISSION_DENIED` saat cold start, alur 4 tab `Devices -> IR Lab -> AI -> Settings -> Devices -> Add a device -> Open Manual IR Lab`, dialog `Third-Party Notices`, dan status jujur tanpa emitter/USB/model).

## Lint & Detail Artefak APK + R8 Mapping

- **`lintDebug` (`app/build/reports/lint-results-debug.xml`)**: **0 Error**, **28 Warning** (`GradleDependency`: 14, `NewerVersionAvailable`: 8, `AndroidGradlePluginVersion`: 3, `DataExtractionRules`: 1, `AppBundleLocaleChanges`: 1, `UnusedAttribute`: 1).
- **APK Debug (`app/build/outputs/apk/debug/app-debug.apk`)**: `73,542,233` byte (~70.1 MB), SHA-256 `0DD196E6C9FAB7903C4519AEC4C665EBF0731975FBE2AA2F064713A144462CA4`.
- **APK Release Unsigned R8 (`app/build/outputs/apk/release/app-release-unsigned.apk`)**: `54,267,660` byte (~51.8 MB, reduksi R8 ~19.3 MB dari debug; mayoritas bobot adalah runtime `liblitertlm` native), SHA-256 `353AD2CC5F9189F48F8827CD28C601A2580FEBB9791764F5C0866235497CB5B3`.
- **R8 Mapping Verification (`app/build/outputs/mapping/release/mapping.txt`, `50,163,421` byte, ter-gitignore)**: Memverifikasi bahwa metode native `NativeBridge` (`nativeAbiVersion`, `nativeDecodeIrProfile`, `nativeEncodeAcState`, `nativeEncodeManualSignal`) dan `com.google.ai.edge.litertlm.OpenApiTool` dipertahankan.

## Bukti Visual

- Desain FigCraft: [Prototipe 5 layar Sprint 03](../../design/exports/sprint-03-overview.png)
- Emulator API 33:
  - [Devices Home](evidence/01-devices-home.png)
  - [Manual IR Lab — Easy Mode](evidence/02-ir-lab-easy.png)
  - [Manual IR Lab — Advanced & Encoded Waveform Preview](evidence/03-ir-lab-advanced.png)
  - [Local AI Assistant (`Gemma 4 E2B IT`)](evidence/04-local-ai-assistant.png)
  - [Tools & Settings](evidence/05-tools-settings.png)
  - [Add Device (15 Kategori PRD)](evidence/06-add-device-15categories.png)

## Cakupan yang Belum / Terblokir

- **Perangkat Keras IR Fisik (`TV`, `AC`, `Fan`)**: `BLOCKED` (tidak ada ponsel ber-IR dan unit elektronik target).
- **Inferensi `.litertlm` Nyata on-device**: `BLOCKED` (memerlukan file `.litertlm` eksternal pada ponsel/emulator ARM64 ber-RAM memadai).
- **Signed Release & Public GitHub Publish**: `BLOCKED` (menunggu izin publikasi pengguna & keystore rilis).
