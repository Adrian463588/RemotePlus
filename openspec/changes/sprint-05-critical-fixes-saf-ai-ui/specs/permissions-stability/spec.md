## ADDED Requirements

### Requirement: FR-513 Native Android Permission Lifecycle & Crash-Free System Pickers
RemotePlus SHALL handle all native Android runtime permissions and Activity Result pickers (`OpenDocumentTree`, `OpenDocument`, `CreateDocument`, `RequestPermission`, `RequestMultiplePermissions`) without forcing custom replacement dialogs, without requesting permissions on cold startup, and without crashing across localized `ContextWrapper`, configuration changes, rapid taps, permanently denied states, revoked permissions, or unavailable hardware/system picker providers.

#### Scenario: TC-21 Native permission flow handles allow, deny, permanently denied, and resume revocation
- **GIVEN** the user taps an action requiring a native permission (`Enable Camera Scanner`, voice mic, Wi-Fi/BLE discovery, or background model download notification)
- **WHEN** the native OS permission dialog is presented and the user grants, denies, or permanently denies permission (or later revokes it in Android Settings)
- **THEN** RemotePlus reflects live permission status on resume, offers a clean native retry for one-time denial or a safe `Open App Settings` deep link for permanent denial, prevents duplicate launcher calls on rapid taps, and never throws `IllegalArgumentException`, `SecurityException`, or `ActivityNotFoundException`

#### Scenario: TC-22 Camera QR scanner handles hardware lifecycle, YUV frame padding, and manual fallback safely
- **GIVEN** the user navigates `Home -> Add Device -> Wi-Fi / LAN -> Scan QR` and taps `Enable Camera Scanner`
- **WHEN** camera permission is granted, preview runs, the app pauses/backgrounds, a QR payload is decoded, or camera hardware is unavailable/in use
- **THEN** Camera preview starts cleanly, always closes `ImageReader` buffers inside safe frame decoding (`PlanarYUVLuminanceSource` bounds guarded), prevents duplicate QR callbacks, releases `CameraDevice` on pause/dispose, and keeps manual QR/IP entry usable at all times

#### Scenario: TC-23 File, SAF folder, and document pickers handle MIME edge cases and unavailable providers cleanly
- **WHEN** the user taps `Select .litertlm file`, `Select Storage Folder`, `Select JSON Credential File`, or CSV/JSON export
- **THEN** `.litertlm` picker uses `*/*` with header/extension validation, SAF folder selection persists URI read/write permissions safely, and missing `DocumentsUI`/chooser intents or canceled results return recoverable feedback without force closing
