# RemotePlus Sprint 04 — Verification & Acceptance Checklist

| ID | Check Item | Status | Evidence / Rationale |
| :--- | :--- | :---: | :--- |
| `S04-C01` | OpenSpec strict schema validation (`openspec validate --all --strict`) | `PASS` | `7 passed, 0 failed` (after checking off `sprint-04-ui-redesign/tasks.md`) |
| `S04-C02` | Before & After POCO X7 Pro screenshot capture & visual audit via `read_file` | `PASS` | `7` Before PNGs + `19` After PNGs (Dark, Paper Light, `2.0x` font, `Bahasa Indonesia`, Landscape, AI IME, 4-tab Plug) inspected |
| `S04-C03` | Normalized `:core:designsystem` tokens, Crayon Sketch, `RemoteTopBar`, reduced-motion `140–200ms` transitions | `PASS` | Verified in `:app:lintDebug`, `RemotePlusTheme.kt`, `RemoteComponents.kt`, `RemoteSketch.kt`, `tokens.json` |
| `S04-C04` | Single window-inset shell (`consumeWindowInsets` + `adjustResize` + `WindowInsets.systemBars` + `.imePadding()`) | `PASS` | `Sprint04UiRedesignAndroidTest#homeEliminatesDoubleInsetVoidAndUsesAddDeviceCta` + visually confirmed [12-ai-ime-dark.png](evidence/after/12-ai-ime-dark.png) |
| `S04-C05` | Single-viewport ergonomic AC remote (Mi Remote parity + capability gating) | `PASS` | `Sprint04UiRedesignAndroidTest#acRemotePrimaryControlsFitWithinPortraitViewportWithoutScrolling` + `MiRemoteParityAndroidTest` + [06-ac-remote-dark.png](evidence/after/06-ac-remote-dark.png) |
| `S04-C06` | Unclipped 4-tab Smart Plug bar & responsive Energy/Automation/Settings screens | `PASS` | `Sprint04UiRedesignAndroidTest#smartPlugTabsFitWidthAndAssistantComposerStaysPinnedUnclipped` + `TuyaParityAndroidTest` + [08-smart-plug-4tabs-dark.png](evidence/after/08-smart-plug-4tabs-dark.png) |
| `S04-C07` | Rust `fmt`, `test` (`20` tests), and `clippy -- -D warnings` on final workspace | `PASS` | `18` `ir-core` + `2` `ir-jni` passed, `0` warnings, `exit 0` |
| `S04-C08` | JVM Unit Tests (`58` XML suites / `182` tests: `91` debug + `91` release) | `PASS` | `.\gradlew.bat test testDebugUnitTest` exited `0`, `0` failures, `0` skipped |
| `S04-C09` | Android Lint (`:app:lintDebug`) & R8 Minified Release (`:app:assembleRelease`) | `PASS` | `.\gradlew.bat :app:lintDebug :app:assembleRelease` exited `0`; `app-release-unsigned.apk` = `55,659,700` bytes |
| `S04-C10` | `16 KB` page alignment (`zipalign -c -P 16 4` & ELF `PT_LOAD` `16384`) | `PASS` | `ZIPALIGN_EXIT=0` on final APK; `llvm-readobj` verified `Alignment: 16384` on all `6` `arm64-v8a` `.so` libraries |
| `S04-C11` | Physical POCO X7 Pro connected instrumentation tests (`:core:database`, `:core:iot`, `:app`) | `PASS` | `:core:database` `7/7`, `:core:iot` `1/1`, `:app` `16` passed + `1` expected skip on IR phone (`actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`), `0` failed |
| `S04-C12` | Localization (`en` / `in`), Font Scaling (`2.0x`), Light (`Paper`) & Dark (`Slate`) UI verified | `PASS` | Screenshots `14`–`19` captured & inspected on `QSWSEMRKNFZ9LJRC`; device restored to `font_scale 1.0`, `en`, portrait auto-rotate |
| `S04-C13` | External physical AC/TV optical reception & live physical Tuya port-6668 LAN plug actuation | `BLOCKED` | No physical external AC/TV/Tuya LAN endpoints attached/on subnet; honest `SENT_UNVERIFIED` / `Offline` UI preserved |
| `S04-C14` | On-device `.litertlm` Gemma 4 E2B IT inference & runtime voice STT | `BLOCKED` | External `.litertlm` weights not bundled per repo size/license boundary |
| `S04-C15` | Release APK signing keystore / Play Store deployment | `N/A` / `NOT RUN` | Play Store out of scope; repo `ANDROID_KEYSTORE_*` secrets absent, so CI publishes honest Unsigned Pre-Release (`v0.4.0`) |
| `S04-C16` | Zero secrets, `.jks`, audio, model weights, or build junk committed | `PASS` | Audited via `git status --short` & `git diff --cached --stat` before PR |
