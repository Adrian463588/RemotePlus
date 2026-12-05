# Sprint 08 Acceptance & DevSecOps Checklist

| Check Item | Status | Evidence / Rationale |
| :--- | :---: | :--- |
| Canonical OpenSpec contracts (`sprint-01`..`sprint-08`) | PASS | `npx @fission-ai/openspec validate --all --strict` exited `0` (`12 passed, 0 failed`). |
| Rust IR engine & JNI (`LG Eco / Quiet / e-Saver` + `ABI v1`) | PASS | `cargo fmt --check`, `cargo clippy --all-targets --locked -- -D warnings`, `cargo test --workspace --locked` (`22 ir-core + 3 ir-jni = 25 passed, 0 failed`). |
| Kotlin JVM Unit Tests (`Debug`, `:core:model`) | PASS | `44` Debug/Core XML suites (`138` tests, `0` failures, `0` skips, incl. `108`-case `BilingualEvaluationSuiteTest`, schedule query & `temp_delta` checks). |
| Android Lint & Release R8 APK (`16 KB` Aligned) | PASS | `:app:lintDebug` (`0` errors), `lintVitalRelease`, `:app:assembleRelease` (`87,185,961` B), `zipalign -c -P 16 4` (`exit 0`), `llvm-objdump -p libremoteplus_ir.so` (`PT_LOAD` `align 2**14`), `:app:compileDebugAndroidTestKotlin` (`exit 0`). |
| POCO X7 Pro Install (`v0.8.0`) + Database/Keystore Connected Tests | PASS | `app-debug.apk` (`versionCode=8`, `versionName=0.8.0`) installed on `2412DPC0AG`; `:core:database:connectedDebugAndroidTest` (`10/10`) & `:core:iot:connectedDebugAndroidTest` (`1/1`) passed. |
| No committed model weights, keystores, or MCP secrets | PASS | `.gitignore` ignores `.litertlm`, `.jks`, `.keystore`, `keystore.properties`, `.mcp.json`, `.env`, `.p12`, `.pem`; zero tracked matches in git. |
| App Compose UI Instrumented Suite (`:app:connectedDebugAndroidTest`) | BLOCKED | Initial run passed `6` checks with `1` expected non-IR skip and failed on `5` UI assertions when keyguard was unlocked (`22` failed earlier on locked screen); all 4 UI tests (`MiRemoteParity`, `Sprint04UiRedesign`, `Sprint04Continuation`, `Sprint08UiAndAssistant`) updated and compiled into `app-debug-androidTest.apk`, re-run blocked by device screen lock/disconnect. |
| Live `gemma-4-E2B-it.litertlm` Inference & `after/` Screenshots on POCO X7 Pro | BLOCKED | Model weights verified on phone during earlier session (`Edge Gallery` + `files/models/`), live device chat benchmark & post-fix `after/` screen captures not run after phone locked/disconnected (`baseline/` captures preserved in `evidence/baseline/`). |
| Physical LG AC & Smart Lamp End-to-End Hardware Confirmation | BLOCKED | Phone IR transmission (`30–56 kHz`) verified by platform capability checks; external physical LG AC & subnet lamp unavailable for closed-loop observation. |
