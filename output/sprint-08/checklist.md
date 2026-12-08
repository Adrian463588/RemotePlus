# Sprint 08 Acceptance & DevSecOps Checklist

| Check Item | Status | Evidence / Rationale |
| :--- | :---: | :--- |
| Canonical OpenSpec contracts (`sprint-01`..`sprint-08`) | PASS | `npx @fission-ai/openspec validate --all --strict` exited `0` (`12 passed, 0 failed`). |
| Rust IR engine & JNI (`LG Eco / Quiet / e-Saver` + `ABI v1`) | PASS | `cargo fmt --check`, `cargo clippy --all-targets --locked -- -D warnings`, `cargo test --workspace --locked` (`22 ir-core + 3 ir-jni = 25 passed, 0 failed`, `exit 0`). |
| Kotlin JVM Unit Tests (`Debug`, `:core:model`) | PASS | All 14 modules (`:core:*`, `:feature:*`, `:app`) `testDebugUnitTest` & `:core:model:test` passed (`exit 0`), including `SpeechRecognizerAdapterTest` (offline `LANGUAGE_UNAVAILABLE` -> default service fallback & partial preservation), `AssistantRouterAndBudgetTest`, and `AssistantSprint08Test` (voice locale sync, repeat phrases, system voice callback). |
| Android Lint & Release R8 APK (`16 KB` Aligned) | PASS | `:app:lintDebug`, `lintVitalRelease`, `:app:assembleRelease` (`87,208,273` B, `versionCode=10` / `0.8.2`), `zipalign -c -P 16 4` (`exit 0`), `:app:compileDebugAndroidTestKotlin` (`exit 0`). |
| POCO X7 Pro Install (`v0.8.2`) & Live Mic Verification | BLOCKED (Install PASS) | `app-debug.apk` (`113,523,348` B, `versionCode=10`, `versionName=0.8.2`) installed cleanly (`Success`) on `2412DPC0AG - 16`; `connectedDebugAndroidTest` & live UI mic screenshot capture blocked at verification time because `isKeyguardShowing=true` (`mDreamingLockscreen=true`). |
| No committed model weights, keystores, or MCP secrets | PASS | `.gitignore` ignores `.litertlm`, `.jks`, `.keystore`, `keystore.properties`, `.mcp.json`, `.env`, `.p12`, `.pem`; `git ls-files` returned `0` prohibited matches. |
| Windows Credential Manager (`git credential approve`) | PASS | PAT stored via `git` `manager` helper (DPAPI keyring) and verified with non-interactive `git ls-remote origin HEAD` (`exit 0`, zero plaintext files). |
| GitHub Repo Description & `v0.8.1` Release | PASS | `PATCH /repos/Adrian463588/RemotePlus` returned HTTP `200`; `RemotePlus GitHub Release` (`v0.8.1` / `b691329`) completed `success` with `RemotePlus-v0.8.1-release-unsigned.apk` and `SHA256SUMS.txt`; `gh.exe` Windows Go `x509` store note recorded. |
| Live `gemma-4-E2B-it.litertlm` Inference & Physical Appliances | BLOCKED | Physical LG AC / Smart Lamp closed-loop verification & live LLM weights benchmark unavailable on bench. |
