# RemotePlus Sprint 03 (Revision 01) — Smart Home IoT, Energy Monitoring & Agentic AI

> **Parent baseline:** [Sprint 03 Baseline Summary](../summary.md) (Manual IR Lab, 15 IR Categories, Gemma 4 E2B IT, Bilingual STT, GPL-3.0-or-later)
> **Canonical OpenSpec Change:** [sprint-03-smart-home-iot](../../../openspec/changes/sprint-03-smart-home-iot/proposal.md) | [Design](../../../openspec/changes/sprint-03-smart-home-iot/design.md) | [Tasks](../../../openspec/changes/sprint-03-smart-home-iot/tasks.md)

## 1. Executive Summary

Revision 01 extends RemotePlus from a Universal IR + Local AI controller into an offline-first **All-in-One Smart Home & Universal Remote Controller** (`versionCode = 4`, `versionName = "0.4.0"`, licensed under **`GPL-3.0-or-later`**), preserving all 15 IR device categories, stateful AC encoders, Manual IR Lab, Gemma 4 E2B IT via LiteRT-LM, bilingual STT (`id-ID` / `en-US`), contextual permissions, and R8 release hardening.

## 2. Requirements Coverage (`S03-01` .. `S03-14`)

| ID | Scope | Implementation Status | Primary Modules / Artifacts |
|---|---|---|---|
| **S03-01** | OpenSpec & FigCraft wireframes | `PASS` | `openspec/changes/sprint-03-smart-home-iot/*`, `design/sprint-03-smart-home.figcraft` |
| **S03-02** | Modular Gradle & Rust `iot_codec` + JNI | `PASS` | `native/ir-core/src/iot_codec.rs`, `native/ir-jni/src/lib.rs`, `core/nativebridge` (`nativeTuyaCrc32`, `nativeValidateTuya55aaFrame`) |
| **S03-03** | `:core:model` & Room v3 schema migration | `PASS` | `SmartHomeModels.kt`, `TvModels.kt`, `RemotePlusDatabase.kt` (`version = 3`, `MIGRATION_2_3`, `schemas/.../3.json`), `SmartHomeRepository.kt`, `AppPreferencesRepository.kt` |
| **S03-04** | Keystore AES-GCM Vault & SAF credential import | `PASS` | `AndroidKeystoreCredentialStore`, `SafCredentialImportCodec` (tested on physical POCO X7 Pro Keystore hardware) |
| **S03-05** | Bounded LAN discovery & RFC1918 guard | `PASS` (unit/UI) / `BLOCKED` (live physical LAN plug beacons) | `LanDiscoveryManager` (Tuya UDP `6666/6667`, NSD/mDNS, SSDP), `LanAddressValidator` |
| **S03-06** | Tuya Local LAN (`3.1`–`3.5`) & DPS mapping | `PASS` (codec + V3.4 loopback) / `BLOCKED` (physical plug) | `TuyaPacketCodec.kt`, `TuyaDpsMapper.kt`, `TuyaLanTransport.kt` |
| **S03-07** | Multi-protocol adapters & honest boundaries | `PASS` | `MqttLocalTransport`, `HomeAssistantLocalTransport`, `HonestUnsupportedAdapterTransport`, `UniversalDeviceDispatcher` |
| **S03-08** | Smart Plug & Home Energy Monitoring + CSV | `PASS` | `EnergyEngine.kt`, `EnergyCsvExporter`, `EnergyDashboardScreen.kt`, `SmartPlugDetailScreen.kt`, `EnergyBarChart` |
| **S03-09** | Smart Automation, Scenes, AlarmManager & WorkManager | `PASS` | `AutomationEngine.kt`, `AutomationScheduler.kt` (`AutomationAlarmReceiver`, `BootReconcileReceiver`, `AutomationReconcileWorker`), `feature:automation` |
| **S03-10** | Distinct App Child Lock, Physical Child Lock & Anti Rapid-Tap | `PASS` | `UniversalDeviceDispatcher.kt`, `AppLockAuthenticator.kt`, `SmartPlugDetailViewModel.kt`, `ToolsSettingsScreen.kt` (salted SHA-256 PIN + BiometricPrompt) |
| **S03-11** | Room Groups & Multi-Bulb/Multi-Device Control | `PASS` | `DevicesHomeScreen.kt` (multi-device group creation), `DeviceGroupDetailScreen.kt`, `UniversalDeviceDispatcher` |
| **S03-12** | 11-Tool Agentic AI & Proposal Approval Flow | `PASS` | `RemoteToolExecutor.kt`, `LiteRtAiEngine.kt`, `AssistantViewModel.kt`, `AssistantScreen.kt` |
| **S03-13** | 5-Tab Jetpack Compose UI (`Home`, `Energy`, `Smart`, `AI`, `Settings`) | `PASS` | `MainActivity.kt`, `:feature:devices`, `:feature:energy`, `:feature:automation`, `:feature:remote`, `:feature:assistant`, `:feature:settings` |
| **S03-14** | R8 Release, Security Config, Physical POCO X7 Pro Verification & Docs | `PASS` (on POCO X7 Pro) | Verified `2412DPC0AG` (`QSWSEMRKNFZ9LJRC`), R8 `485 ms` launch (`0` crashes), `16384` ELF alignment |

## 3. Architecture & Engineering Decisions

1. **Key Material Separation (`CredentialStore`):** All Tuya `localKey` strings, MQTT secrets, and Home Assistant bearer tokens are encrypted at rest via Android Keystore (`AES-256-GCM`) in app `noBackupFilesDir/iot_vault/`. Room SQLite stores only a validated alias (`credential_ref`) so database dumps or backups never expose plaintext credentials.
2. **Protocol Frame Validation (`TuyaPacketCodec`):** Tuya `0x55AA` return-code vs request offset detection uses mathematical AES block-size (`% 16`) and signature-prefix heuristics, verified end-to-end across `3.1`, `3.3`, `3.4`, and `3.5` frames plus V3.4 session-key negotiation on localhost sockets.
3. **Energy Integrity Without Gap Fabrication (`EnergyEngine`):** Cumulative hardware registers handle counter resets without negative deltas; trapezoidal watt integration (`W -> kWh`) assigns inter-sample energy continuously across hourly/daily bucket boundaries while skipping intervals > `ENERGY_MAX_GAP_SEC` cleanly without inventing zero-watt gaps. Submeters are excluded from whole-home totals when a primary meter exists.
4. **Defense-in-Depth Child Lock:** Physical button lock (Tuya DP 41), App Child Lock (enforced in UI + `UniversalDeviceDispatcher` + `AutomationEngine` + `RemoteToolExecutor`), and per-device Anti Rapid-Tap cooldown are cleanly separated. AI tool calls run with `authenticatedUnlock = false` and return `AUTHORIZATION_REQUIRED` / `LOCKED` cleanly when attempting to unlock or actuate locked devices.
5. **Android Background Limits & Honest Disclosure:** `AutomationScheduler` pairs `AlarmManager.setExactAndAllowWhileIdle` (falling back to `setAndAllowWhileIdle` when `canScheduleExactAlarms()` is false) with a 15-minute `WorkManager` reconciler and `BOOT_COMPLETED` receiver, while surfacing honest OS disclosures (`SKIP_STALE_ON` lag policy, phone-off limitation, and software overload guard disclaimer).

## 4. Modified & Created Files Summary

- **Rust Native:** `native/ir-core/src/iot_codec.rs`, `native/ir-core/src/lib.rs`, `native/ir-jni/src/lib.rs`
- **Core Modules:** `core/nativebridge/*`, `core/model/*`, `core/database/*` (+ `schemas/.../3.json`), `core/iot/*`, `core/ai/*`, `core/designsystem/*`
- **Feature Modules:** `feature/energy/*`, `feature/automation/*`, `feature/remote/*`, `feature/devices/*`, `feature/assistant/*`, `feature/settings/*`
- **Application & Hardening:** `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/network_security_config.xml`, `app/proguard-rules.pro`, `app/src/main/kotlin/com/remoteplus/{MainActivity.kt,RemotePlusContainer.kt,AppLockAuthenticator.kt}`, `app/src/androidTest/kotlin/com/remoteplus/{Sprint03EndToEndAndroidTest.kt,TvPairingAndRemoteAndroidTest.kt}`
- **Specs, Design & CI:** `openspec/changes/sprint-03-smart-home-iot/*`, `design/sprint-03-smart-home.figcraft`, `design/exports/sprint-03-smart-home-overview.png`, `.github/workflows/ci.yml`, `THIRD_PARTY_NOTICES.md`
