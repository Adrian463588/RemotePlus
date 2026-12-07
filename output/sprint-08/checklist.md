# Sprint 08 Acceptance & DevSecOps Checklist

| Check Item | Status | Evidence / Rationale |
| :--- | :---: | :--- |
| Canonical OpenSpec contracts (`sprint-01`..`sprint-08`) | PASS | `npx @fission-ai/openspec validate --all --strict` exited `0` (`12 passed, 0 failed`). |
| Rust IR engine & JNI (`LG Eco / Quiet / e-Saver` + `ABI v1`) | PASS | `cargo fmt --check`, `cargo clippy --all-targets --locked -- -D warnings`, `cargo test --workspace --locked` (`22 ir-core + 3 ir-jni = 25 passed, 0 failed`, `exit 0`). |
| Kotlin JVM Unit Tests (`Debug`, `:core:model`) | PASS | All 14 modules (`:core:*`, `:feature:*`, `:app`) `testDebugUnitTest` & `:core:model:test` passed (`exit 0`), including `AssistantRouterAndBudgetTest` (`matikan ac lg` -> `LG AC`) and `AssistantSprint08Test` (missing-model offline IR + Regenerate guard + fallback dedup). |
| Android Lint & Release R8 APK (`16 KB` Aligned) | PASS | `:app:lintDebug`, `lintVitalRelease`, `:app:assembleRelease` (`87,203,237` B, `versionCode=9` / `0.8.1`), `zipalign -c -P 16 4` (`exit 0`), `:app:compileDebugAndroidTestKotlin` (`exit 0`). |
| POCO X7 Pro Install (`v0.8.1`) & Live UI Verification | PASS | `app-debug.apk` (`113,501,940` B, `versionCode=9`, `0.8.1`) installed on unlocked `2412DPC0AG - 16`; `Sprint04UiRedesignAndroidTest` (`3/3` passed, `exit 0`); live post-fix screenshots captured and inspected (`evidence/after/01-ac-remote-refined.png`, `02-ai-direct-command.png`). |
| No committed model weights, keystores, or MCP secrets | PASS | `.gitignore` ignores `.litertlm`, `.jks`, `.keystore`, `keystore.properties`, `.mcp.json`, `.env`, `.p12`, `.pem`; `git ls-files` returned `0` prohibited matches. |
| GitHub CLI Repo Metadata Edit (`gh repo edit`) | BLOCKED | `gh auth status` reports invalid keyring token for `Adrian463588`; requires `gh auth login -h github.com` before running `gh repo edit`. |
| Live `gemma-4-E2B-it.litertlm` Inference & Physical Appliances | BLOCKED | Physical LG AC / Smart Lamp closed-loop verification & live LLM weights benchmark unavailable on bench. |
