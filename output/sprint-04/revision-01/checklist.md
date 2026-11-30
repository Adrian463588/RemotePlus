# RemotePlus Sprint 04 Continuation — Verification & Acceptance Checklist

| ID | Mandatory Check (`AGENTS.md`) | Status | Evidence / Rationale |
| :--- | :--- | :---: | :--- |
| `R01-C01` | Requirements & OpenSpec scenarios validated strictly (`openspec validate --all --strict`) | `PASS` | `8 passed, 0 failed` including [openspec/changes/sprint-04-continuation](../../../openspec/changes/sprint-04-continuation/proposal.md) (`FR-401..FR-413`) |
| `R01-C02` | No out-of-scope edits, duplicated modules, sibling trees, or modified `output/sprint-04/` baseline | `PASS` | `git status --short` confirms edits confined to branch `feat/sprint-04-continuation` |
| `R01-C03` | Rust engine (`cargo fmt`, `cargo test --workspace --locked`, `cargo clippy -- -D warnings`) | `PASS` | `18` `ir-core` + `2` `ir-jni` = `20` tests passed, `0` warnings, `exit 0` |
| `R01-C04` | JVM Unit Tests across all 13 modules (`debug` + `release`) | `PASS` | `.\gradlew.bat test testDebugUnitTest`: `64` XML suites, `194` tests (`97` debug + `97` release), `0` failed, `0` skipped, `exit 0` |
| `R01-C05` | Android Lint & R8 Release Build (`:app:lintDebug`, `:app:assembleDebug`, `:app:assembleRelease`) | `PASS` | `exit 0`; `app-debug.apk` = `77,329,090` B; `app-release-unsigned.apk` = `55,712,072` B |
| `R01-C06` | `16 KB` page alignment (`zipalign -c -P 16 4` & ELF `PT_LOAD` `16384`) on final Release APK | `PASS` | `zipalign` exit `0`; `llvm-readobj` verified `Alignment: 16384` across all `6` `lib/arm64-v8a/*.so` libraries |
| `R01-C07` | Physical POCO X7 Pro connected instrumentation tests (`:core:database`, `:core:iot`, `:app`) | `PASS` | `29` executed (`:core:database` `7/7`, `:core:iot` `1/1`, `:app` `20` passed + `1` expected non-IR skip `actualNoEmitterDeviceShowsLocalStatusAndCanCheckAgain`, `0` failed) |
| `R01-C08` | Cold launch & interactive `gfxinfo` benchmarks + UI screenshots inspected on POCO X7 Pro | `PASS` | Cold launches `1184/1057/1057 ms`; `gfxinfo` `2.12%`/`1.14%` jank; `9` evidence PNGs visually verified via `read_file` |
| `R01-C09` | AI tool range/dedup/disambiguation/offline & privacy boundaries verified | `PASS` | Verified in `RemoteToolExecutorContinuationTest` & `AssistantViewModelSessionTest` (`26` allowlisted tools, zero cloud telemetry) |
| `R01-C10` | UI states, `font_scale=2.0`, Light/Dark mode, and IME composer verified | `PASS` | `01`–`09` PNGs inspected; `09-ir-lab-font200.png` notes minor `SegmentedToggle` top-label ellipsis at `2.0x` |
| `R01-C11` | External physical IR appliance feedback, USB IR capture & live Tuya LAN plug actuation | `BLOCKED` | External hardware/weights not present on test bench; UI/domain/mocked paths tested without faking hardware ACK |
| `R01-C12` | On-device `.litertlm` Gemma 4 E2B IT inference & runtime voice STT | `BLOCKED` | Model weights not bundled in repo/APK per size & Gemma Terms of Use boundary |
| `R01-C13` | License (`GPL-3.0-or-later`), Keystore boundary & clean git tree (`no secrets/caches/weights`) | `PASS` | Audited via `git status --short`, `GitGuardian Security Checks` in CI, zero `.jks`/`.litertlm`/audio committed |
| `R01-C14` | Release keystore signing / Google Play Store deployment | `N/A` / `NOT RUN` | Play Store excluded by PRD; keystore credentials remain private to maintainer |
