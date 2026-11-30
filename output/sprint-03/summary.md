# RemotePlus Sprint 03 — Ringkasan Implementasi

> **Revision 01 Available (Smart Home IoT, Energy Monitoring & POCO X7 Pro Verification):** See [output/sprint-03/revision-01/summary.md](revision-01/summary.md), [checklist.md](revision-01/checklist.md), [test-results.md](revision-01/test-results.md), [device-compatibility.md](revision-01/device-compatibility.md), [screen-coverage.md](revision-01/screen-coverage.md), and [MANUAL_GUIDE.md](revision-01/MANUAL_GUIDE.md).

## Ringkasan hasil

Sprint 03 menyelesaikan fitur **Manual IR Lab & Calibration**, cakupan seluruh **15 kategori perangkat PRD** beserta kontrol **AC full-state dengan checksum** (`LG AC 28-bit` & `Coolix AC 24-bit`), **Local AI Assistant (`Gemma 4 E2B IT` via LiteRT-LM)** dengan function calling tervalidasi, **Speech-to-Text push-to-talk dwibahasa (Indonesia/Inggris)** dengan izin kontekstual, migrasi **Room `v1 -> v2`**, penguatan rilis **R8**, kebijakan keamanan & CI DevSecOps (**pinned-SHA GitHub Actions**), dokumentasi lengkap, serta peralihan lisensi kode ke **`GPL-3.0-or-later`** sesuai instruksi eksplisit pengguna.

| Area / Modul | Implementasi Sprint 03 |
|---|---|
| `native/ir-core` & `native/ir-jni` | Penambahan encoder `Samsung32`, `Sony SIRC` (12/15/20-bit), `Philips RC5`, `Philips RC6`, `JVC`, `LG AC` (28-bit nibble sum checksum), dan `Coolix AC` (24-bit complementary byte), perluasan parser Flipper `.ir` v1, validasi nama sinyal ber-spasi internal, serta ekspor simbol JNI baru `nativeEncodeManualSignal` dan `nativeEncodeAcState` berlapis `catch_unwind` (ABI tetap `1`, target `arm64-v8a` & `x86_64`). |
| `core:model` | Model `AcAndManualModels` (`AcProtocol`, `AcMode`, `AcFanSpeed`, `DesiredAcState`, `ManualProtocol`, `CustomProfile`, `CommandReceipt`, `ImportedModelMetadata`, `LocalModelStatus`, `AppLanguage`, `AppThemePreference`), enum 15 `DeviceCategory`, dan pemusatan batas waktu pada `RemoteTimeouts`. |
| `core:nativebridge` | Penambahan `encodeManualSignal` dan `encodeAcState` disertai validasi boundary sebelum dan sesudah JNI serta aturan R8 `consumer-rules.pro` agar nama simbol JNI tetap utuh. |
| `core:remote` | `UniversalDeviceCatalog` (katalog AC full-state + 16 aset `CC0-1.0` `Lucaslhm/Flipper-IRDB` terverifikasi SHA-256), `CarrierRangeFilter` (validasi interval carrier terpisah/disjoint Android tanpa interpolasi celah), `ExternalIrReceiverProbe` (`UsbManager` honest gate), `SafProfileCodec` (JSON v1 schema untuk custom remote/backup), serta perluasan metadata receipt pada `IrDispatcher`. |
| `core:database` | Upgrade `RemotePlusDatabase` ke **Room v2** dengan `MIGRATION_1_2` dan skema terekspor `schemas/.../2.json`, entitas & DAO untuk `custom_profiles`, `desired_states`, `command_receipts`, dan `model_metadata`, favorites/rename/room edit pada `paired_devices`, serta `AppPreferencesRepository` (DataStore). |
| `core:ai` & `core:speech` | `SafModelManager` (SAF `OpenDocument`, cek ruang disk, salin atomik, progres + batal, verifikasi SHA-256 tanpa bundel weight), `LiteRtAiEngine` (`com.google.ai.edge.litertlm:litertlm-android:0.13.1`, timeout inisialisasi 120s / respons awal 30s / total 90s), `RemoteToolExecutor` (`OpenApiTool` allowlist `list_devices`, `get_device_capabilities`, `control_device` melalui `IrDispatcher`), serta `AndroidSpeechRecognizerAdapter` dwibahasa (`id-ID` / `en-US`, timeout 15s / 30s, supresi callback basi). |
| `core:designsystem` | Penambahan ilustrasi vektor hand-drawn `AcSketch`, `RobotSketch`, dan `WaveformPreviewCanvas` (`µs` scale) pada palet Paper (`#FAF7EF`), Ink (`#252A28`), Sage, dan Sky. |
| `feature:devices` & `feature:remote` | `ManualIrLabRoute/Screen/ViewModel` (tab `Easy Mode` berbatas 20 tes & cooldown 1 detik; tab `Advanced Mode` dengan slider & preset carrier disjoint-validated, selector 8 protokol/Raw, `WaveformPreviewCanvas`, simpan custom profile, SAF export/import, disclosure `Optical wavelength: Not measured`, dan gate USB eksternal `Unsupported`); fitur Favorit/Rename/Room pada `DevicesHome`; pemilih 15 kategori + CTA Manual IR Lab pada `AddDevice`; dukungan multi-kategori pada `PairDevice`; `AcRemoteRoute/Screen/ViewModel` (state lokal terpisah dari receipt fisik + tampilan paket heksadesimal & checksum); dan `TvRemoteViewModel` untuk profil custom/universal + `command_receipts` persisten. |
| `feature:assistant` & `feature:settings` | `AssistantRoute/Screen/ViewModel` (dialog SAF `.litertlm`, disclosure Hugging Face + Gemma Terms of Use, tombol PTT mic kontekstual `RECORD_AUDIO` tanpa prompt saat startup dan tanpa auto-redirect Settings, quick prompt ID/EN, kartu receipt); serta `ToolsSettingsRoute/Screen/ViewModel` (pintas Manual IR Lab, Model Manager, SAF Backup/Restore JSON, Riwayat `command_receipts`, pemilih bahasa `EN`/`ID` & tema `System`/`Paper Light`/`Slate Dark`, dialog `Third-Party Notices`, lisensi `GPL-3.0-or-later`). |
| `app`, R8, CI & Docs | `NavigationBar` 4 tab (`Devices`, `IR Lab`, `AI`, `Settings`), switching bahasa/tema langsung di `MainActivity`, R8 minifikasi & shrinker pada rilis (`app/proguard-rules.pro`), [LICENSE](../../LICENSE) `GPL-3.0-or-later`, [THIRD_PARTY_NOTICES.md](../../THIRD_PARTY_NOTICES.md), [SECURITY.md](../../SECURITY.md), [README.md](../../README.md), workflow CI pinned-SHA [.github/workflows/ci.yml](../../.github/workflows/ci.yml), serta prototipe FigCraft [sprint-03-ir-lab-ai.figcraft](../../design/sprint-03-ir-lab-ai.figcraft). |

## Cakupan requirement (`OpenSpec` & `PRD`)

- **IR-01 – IR-06 (`ir-lab`)**: Diagnostik hardware & batas panjang gelombang jujur, discovery Easy Mode (maksimal 20 tes, jeda 1s, tanpa brute-force loop), Advanced carrier (interval disjoint), pratinjau waveform nyata dari Rust encoder, JSON SAF export/import, dan status `Unsupported` jujur pada receiver USB yang belum terverifikasi terimplementasi dan teruji unit + Compose UI.
- **FR03 – FR07, FR11 – FR13 (`universal-ac-and-remotes`)**: Encoder stateful AC (`LG 28-bit`, `Coolix 24-bit`), seluruh 15 kategori perangkat PRD, aset starter tervalidasi SHA-256, Favorit/Rename/Room, migrasi Room v1 -> v2, dan riwayat persisten `command_receipts` terpenuhi di level software & emulator database.
- **FR08 – FR10 (`local-ai-and-speech`)**: Manajemen model `.litertlm` SAF + `RemoteToolExecutor` + `LiteRtAiEngine` + STT `id-ID` / `en-US` terimplementasi. Pengujian inferensi on-device dengan berkas `.litertlm` nyata berstatus `BLOCKED` karena berkas model (`~1.5–2.5 GB`) tidak tersedia di lingkungan host/emulator.
- **UX-01, SEC-01, SEC-02, REL-01, DOC-01 (`permissions-security-release`)**: Izin mikrofon dipicu hanya saat tombol mic diketuk (diverifikasi melalui `Sprint03EndToEndAndroidTest`), build rilis R8 menghasilkan `app-release-unsigned.apk` sambil mempertahankan simbol JNI dan `OpenApiTool`, dan repository bebas dari rahasia maupun bobot model.

## Gate & blocker tersisa

1. **Transmisi IR fisik ke perangkat nyata (`TV`, `AC`, `Fan`, `Manual IR Lab`)**: `BLOCKED` — emulator `x86_64` tidak memiliki hardware `android.hardware.consumerir` dan tidak ada ponsel Android ber-IR + unit elektronik fisik yang terhubung.
2. **Inferensi lokal `.litertlm` (`Gemma 4 E2B IT`) end-to-end di perangkat ARM64**: `BLOCKED` — tidak ada file `.litertlm` berkapasitas ~1.5–2.5 GB terpasang pada emulator saat sesi ini.
3. **Publikasi GitHub (`git push`, rilis APK bertanda tangan GitHub Releases)**: `BLOCKED (Gated by Policy)` — seluruh konfigurasi CI, R8, lisensi, dan dokumentasi siap secara lokal; belum dilakukan commit/push maupun pembuatan tag/release publik karena menunggu otorisasi eksplisit pengguna dan kredensial keystore rilis (`AGENTS.md`).

## Dokumen serah terima

- [Checklist Sprint 03](checklist.md)
- [Hasil Uji Sprint 03](test-results.md)
- [Matriks Kompatibilitas Perangkat](device-compatibility.md)
- [Matriks Cakupan Layar & Navigasi](screen-coverage.md)
- [Panduan Pengguna (Indonesia)](MANUAL_GUIDE.md)
- [OpenSpec Sprint 03](../../openspec/changes/sprint-03-ir-lab-ai-release/proposal.md)
