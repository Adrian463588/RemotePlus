# Sprint 09 Checklist (`S09-01`..`S09-07`)

| ID | Description | Status | Evidence |
| :--- | :--- | :--- | :--- |
| `S09-01` | Deep root-cause diagnosis proven with golden-vector diff vs `IRremoteESP8266` & bundled Flipper assets | PASS | `output/sprint-09/evidence/golden-vector-diff.md`, `waveform-dump.txt` |
| `S09-02` | Canonical OpenSpec change `sprint-09-samsung-ac-ir-recovery` validated strictly | PASS | `npx @fission-ai/openspec validate --all --strict` (`13/13 passed`) |
| `S09-03` | TDD RED -> GREEN Rust `ir-core` Samsung AC 21B extended Power ON/OFF/Sleep & 14B state encoder | PASS | `cargo test --workspace --locked` (`25 ir-core + 3 ir-jni`), `cargo fmt`, `cargo clippy -- -D warnings` |
| `S09-04` | Kotlin trigger propagation (`PairDeviceViewModel`, `AcRemoteViewModel`, `UniversalDeviceDispatcher`, `RemoteToolExecutor`, `WidgetActionExecutor`), catalog metadata, and Manual IR Lab candidate | PASS | `148/148` JUnit unit tests passing (including stale-trigger regression fix) |
| `S09-05` | Full Gradle automated harness (`testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleRelease`, `:app:compileDebugAndroidTestKotlin`, 16 KB `zipalign`) | PASS | `BUILD SUCCESSFUL in 9m 5s`, `zipalign -c -P 16 4` exit `0` |
| `S09-06` | Physical POCO X7 Pro → bedroom Samsung split AC response (Power ON/temp/mode/fan/OFF) | **BLOCKED** | `adb devices -l` empty; see `output/sprint-09/device-compatibility.md` for manual test steps |
| `S09-07` | Evidence bundle, `v0.9.1` (`versionCode = 12`) bump, `CHANGELOG.md` & `README.md` update, commit, merge, tag, and push | PASS | `output/sprint-09/`, `app/build.gradle.kts`, `CHANGELOG.md`, `README.md`, git merge/tag `v0.9.1` |

## Mandatory Engineering Checks
- [x] Requirements and acceptance scenarios reviewed (`openspec/changes/sprint-09-samsung-ac-ir-recovery/`)
- [x] No out-of-scope changes, duplicated modules, or Kotlin protocol duplication
- [x] Rust & Kotlin unit tests, lint, debug, and R8 release builds executed with actual exit codes
- [ ] Physical IR hardware transmission & bedroom Samsung AC response (**BLOCKED** — device not attached)
- [x] Bilingual AI routing (`"nyalakan ac samsung"`, `"turn on Samsung AC"`, `"matikan ac samsung"`) verified offline
- [x] LG AC (including Eco/Quiet), TV, IoT, Widgets, AI/STT regressions checked via automated suite
- [x] Zero secrets committed; `Agentic-Development-Prompts/` untouched and untracked
