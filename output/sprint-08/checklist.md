# Sprint 08 Acceptance & DevSecOps Checklist

| Check Item | Status | Evidence / Rationale |
| :--- | :---: | :--- |
| Canonical OpenSpec contracts (`sprint-01`..`sprint-08`) | PASS | `npx @fission-ai/openspec validate --all --strict` exited `0` (`12 passed, 0 failed`). |
| Rust IR engine & JNI (`LG Eco / Quiet / e-Saver` + `ABI v1`) | PASS | `cargo fmt --check`, `cargo clippy --all-targets --locked -- -D warnings`, `cargo test --workspace --locked` (`22 ir-core + 3 ir-jni = 25 passed, 0 failed`, `exit 0`). |
| Kotlin JVM Unit Tests (`Debug`, `:core:model`) | PASS | `:app:testDebugUnitTest` & `:feature:settings:testDebugUnitTest` (incl. `WidgetActionExecutorTest` covering AC/TV IR, Plug/Bulb LAN, Child Lock, AI IR+LAN routing, multi-instance isolation) passed (`exit 0`), building on prior 14-module green suite. |
| Android Lint & Release R8 APK (`16 KB` Aligned) | PASS | `:app:lintDebug`, `lintVitalRelease`, `:app:assembleRelease` (`87,252,553` B, `versionCode=11` / `0.9.0`), `zipalign -c -P 16 4` (`exit 0`). |
| POCO X7 Pro Install (`v0.9.0`) & Widget Registrations | PASS (Install & PM) | `app-debug.apk` (`113,650,684` B, `versionCode=11`, `versionName=0.9.0`) installed (`Success`) on `QSWSEMRKNFZ9LJRC`; `DeviceRemoteWidgetProvider`, `AiAssistantWidgetProvider`, and `DeviceWidgetConfigureActivity` verified via `pm query-receivers` / `pm query-activities`. Live home-screen launcher pin/interaction requires interactive user home-screen pinning. |
| No committed model weights, keystores, or MCP secrets | PASS | `.gitignore` ignores `.litertlm`, `.jks`, `.keystore`, `keystore.properties`, `.mcp.json`, `.env`, `.p12`, `.pem`; `git ls-files` returned `0` prohibited matches. |
| Windows Credential Manager (`git credential approve`) | PASS | PAT stored via `git` `manager` helper (DPAPI keyring) and verified with non-interactive `git ls-remote origin HEAD` (`exit 0`, zero plaintext files). |
| GitHub Repo Description & `v0.8.1` Release | PASS | `PATCH /repos/Adrian463588/RemotePlus` returned HTTP `200`; `RemotePlus GitHub Release` (`v0.8.1` / `b691329`) completed `success` with `RemotePlus-v0.8.1-release-unsigned.apk` and `SHA256SUMS.txt`; `gh.exe` Windows Go `x509` store note recorded. |
| Live `gemma-4-E2B-it.litertlm` Inference & Physical Appliances | BLOCKED | Physical LG AC / Smart Lamp closed-loop verification & live LLM weights benchmark unavailable on bench. |
