## Tasks

- [x] Audit repository, Mi Remote reference screenshots, IRremoteESP8266 protocol checksums, and Flipper-IRDB CC0-1.0 tree
- [x] Phase 1: Update `DeviceCategory` (18 IR categories), `TvAction` aliases, `AcProtocol` (9 protocols + capabilities), `DesiredAcState`, `RemoteTimeouts`, and Room v4 migration + `duplicateDevice`
- [x] Phase 2: Implement `native/ir-core/src/ac_protocols.rs`, `Kaseikyo` + SIRC/JVC repeats in `lib.rs`, `nativeEncodeAcStateV2` in `ir-jni` + `NativeBridge`, and cooldown/debounce in `IrDispatcher`
- [x] Phase 3: Bundle verified CC0-1.0 Flipper-IRDB profiles across 18 categories and priority brands with exact SHA-256 checksums and Rust test validation
- [x] Phase 4: Implement `CategorySketch`, 2-col Saved Remotes grid + Duplicate, 18-category Search/Brand Add flow, Multi-Profile Pairing Wizard + Additional Command Check, Full Mi Remote AC UI + More sheet, Category Remote Layouts + Water Heater confirmation, and AI/Dispatcher parity
- [x] Phase 5: Run Rust checks, JVM tests, Lint, R8 APK build & alignment, POCO X7 Pro ADB instrumentation tests & live screenshots, write `output/sprint-03/revision-02/` deliverables, update `README.md`/`THIRD_PARTY_NOTICES.md`, commit/PR/merge via GitHub DevSecOps
