## 1. Specs & Design
- [x] 1.1 Create OpenSpec change `sprint-03-smart-home-iot` (`proposal.md`, `design.md`, `specs/*`, `tasks.md`) and validate strict schema.
- [x] 1.2 Design 5 Smart Home screens in FigCraft (`design/sprint-03-smart-home.figcraft`) and visually verify exported PNG.

## 2. Gradle & Rust Native Extensions
- [x] 2.1 Add `androidx-work-runtime-ktx` and `androidx-biometric` to version catalog and register `:core:iot`, `:feature:energy`, `:feature:automation`.
- [x] 2.2 Implement `native/ir-core/src/iot_codec.rs` (`crc32_ieee`, `validate_tuya_55aa_frame`, `integrate_energy_wh_trapezoid`), export via `native/ir-jni` and `NativeBridge`, and run `cargo fmt/test/clippy`.

## 3. Core Model & Room v3 Migration
- [x] 3.1 Extend `:core:model` (`SmartHomeModels.kt`, `RemoteTimeouts.kt`, `DeviceCategory`).
- [x] 3.2 Upgrade `:core:database` to Room v3 (`MIGRATION_2_3`, schema `3.json`, `SmartHomeRepository`, extended `AppPreferencesRepository` & `DatabaseMigrationTest`).

## 4. Core IoT Engine (`:core:iot`)
- [x] 4.1 Implement `AndroidKeystoreCredentialStore` & `SafCredentialImportCodec`.
- [x] 4.2 Implement `LanDiscoveryManager` (Tuya UDP `6666/6667`, NSD/mDNS, SSDP) & `LanAddressValidator`.
- [x] 4.3 Implement `TuyaPacketCodec`, `TuyaDpsProfiles`, `TuyaLanTransport`, `MqttLocalTransport`, `HomeAssistantLocalTransport`, and typed P1 adapters.
- [x] 4.4 Implement `UniversalDeviceDispatcher`, `EnergyEngine` (+ `EnergyCsvExporter`), `AutomationEngine`, and `AlarmManager`/`WorkManager` receivers & scheduler.

## 5. Agentic AI & Compose Features
- [x] 5.1 Upgrade `:core:ai` `RemoteToolExecutor` (11 allowlisted tools + lock/confirmation gates) & `:feature:assistant`.
- [x] 5.2 Extend `:core:designsystem` (`PlugSketch`, `BulbSketch`, `EnergyHomeSketch`, `SceneSketch`, `EnergyBarChart`).
- [x] 5.3 Implement `:feature:devices` Smart Home dashboard/rooms/groups/discovery/pairing, `:feature:energy`, `:feature:remote` bulb/group controls, `:feature:automation`, `:feature:settings` security/tariff, and `:app` (`FragmentActivity` + 5-tab navigation + R8 rules).

## 6. Automated Tests, Physical POCO X7 Pro Verification & Documentation
- [x] 6.1 Write & pass all Rust, JVM unit, Tuya loopback integration, Energy math, Automation, Child Lock, and AI tool security tests.
- [x] 6.2 Run full verification + R8 release smoke + secret scan + screenshot capture on physical POCO X7 Pro (`QSWSEMRKNFZ9LJRC`) — Note: physical Tuya smart plug/bulb hardware & `.litertlm` live model inference marked honestly `BLOCKED` in `revision-01/checklist.md` pending external hardware/weights.
- [x] 6.3 Complete `output/sprint-03/revision-01/` deliverables, update `README.md`, `architecture.md`, `design.md`, `THIRD_PARTY_NOTICES.md`, `ci.yml`, and re-validate OpenSpec.
