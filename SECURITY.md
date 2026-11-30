# Security Policy

## Scope & Architecture Boundaries

RemotePlus is an **offline-first** universal infrared and local AI controller for Android. By design:

- **No remote backend or telemetry:** The app declares no cloud API endpoints, analytics SDKs, crash-uploaders, or telemetry collectors.
- **No bundled secrets:** No API keys, signing passwords, or OAuth tokens are stored in source control, APK resources, or build scripts.
- **Untrusted IR profile & JNI boundary:** All bundled and user-imported IR profiles are decoded and validated in Rust (`native/ir-core`) with strict bounds (carrier frequency ranges, maximum pulse count, frame duration `< 2,000,000 µs`). FFI calls in `native/ir-jni` are wrapped in `std::panic::catch_unwind`.
- **AI tool execution boundary:** Local LLM inference runs via `litertlm-android` on a user-imported `.litertlm` file. The model has no direct access to `ConsumerIrManager`, JNI, Room, LAN sockets, or filesystem APIs. Tool invocations go through `RemoteToolExecutor`, which enforces allowlisted schema validation, saved-device resolution, toggle-vs-discrete power safeguards, Child Lock rejection (AI cannot disable locks), UI confirmation before persisting automation rules, and action verification before reaching `IrDispatcher` or `UniversalDeviceDispatcher`.
- **Local Smart Home & credential isolation:** IoT `localKey`, MQTT credentials, and bearer tokens are encrypted at rest with **Android Keystore AES-256-GCM** inside `noBackupFilesDir/iot_vault/`; Room SQLite stores only a validated alias (`credential_ref`). LAN discovery and transport adapters enforce strict RFC1918/loopback host allowlisting (`LanAddressValidator`), while `network_security_config.xml` sets `cleartextTrafficPermitted="false"` globally. App Child Lock protection combines BiometricPrompt (`USE_BIOMETRIC`) and salted SHA-256 PIN verification.
- **Permissions & storage:** Permissions (`RECORD_AUDIO`, local Wi-Fi/multicast, exact alarms, biometric) are non-intrusive or requested contextually on user action only (zero startup prompts). Local AI model files, IoT credential imports, energy CSVs, and custom IR backups use Android Storage Access Framework (`OpenDocument` / `CreateDocument`).
- **Release hardening:** Release builds enable R8 code shrinking, obfuscation, and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`) with narrow keep rules limited to JNI entry points, LiteRT-LM runtime bindings, and Room/serialization models.
- **Third-party dependency scanning:** CI/verification audits Maven dependencies against OSV vulnerability feeds and Rust dependencies against workspace lockfiles (`--locked`).

## Supported Versions

Only the latest release tag and `main` branch receive security fixes.

## Reporting a Vulnerability

Do **not** open a public issue with exploit details for security vulnerabilities (such as JNI memory safety bugs, path traversal in SAF model/profile import, or AI tool-validation bypasses).

Report privately via GitHub Security Advisories for the repository maintainer (`Adrian463588`) and include:

1. Affected component (`native/ir-core`, `native/ir-jni`, `core/ai`, `core/remote`, `core/database`, or UI layer).
2. Minimal reproduction steps or malformed input vector.
3. Expected vs. actual behavior and severity assessment.
