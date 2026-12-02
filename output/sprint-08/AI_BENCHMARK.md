# Sprint 08 Local AI & Bilingual Router Benchmark (`AI_BENCHMARK.md`)

- **Target Model Profile:** `gemma-4-E2B-it.litertlm` (on-device LiteRT-LM)
- **Root Defect Fixed (`BUG-805`):** Passing all unconstrained tool declarations + verbose prompt pushed LiteRT-LM input length to `2951 >= 2048`. Sprint 08 introduces `AssistantIntentBucket` (`8` scoped buckets), compact instructions (`COMPACT_SYSTEM_INSTRUCTION`), sliding `6`-turn history trimming (`SAFE_INPUT_TOKEN_CEILING = 1536`), `DEFAULT_ENGINE_MAX_TOKENS = 4096` (with `2048` fallback), and `CONVERSATION_RESET_TOKEN_THRESHOLD = 1350`.

## 1. Deterministic Router & Budget Suite (`core/ai` + `feature/assistant`)

| Metric | Verified Scope | Result |
| :--- | :--- | :--- |
| Scoped Tool Bucket Count | `8` buckets (`GENERAL_CHAT=0` tools; `AC_CONTROL`, `DEVICE_CONTROL`, `SCHEDULE_AUTOMATION`, `ENERGY_MONITOR`, `SAFETY_SETTINGS`, `PAIRING_CATALOG`, `DEVICE_QUERY` each `<= 7` tools) | **PASS** (`AssistantRouterAndBudgetTest`) |
| Estimated System + Tools Overhead | Worst-case bucket overhead (`estimatePromptOverheadTokens`) | `< 650` tokens (`< 50%` of legacy all-tools char footprint) |
| Bounded History Window | `24` verbose turns compressed under `maxInputTokens = 1024` | `<= 1024` tokens, preserves user turn (`AssistantRouterAndBudgetTest`) |
| Token Overflow Recovery (`Status Code: 3`) | Automatic compressed retry & `AiDiagnosticSnapshot` capture without side-effect replay | **PASS** (`AssistantRouterAndBudgetTest`) |
| Bilingual Deterministic Evaluation | `108` cases (`ID`/`EN`: LG Eco/Quiet/Temp/Mode/Fan/Swing, Smart Lamp %, Plug W/kWh, Schedule AM/PM ambiguity, `LOCKED` child lock, `INVALID_PARAMETERS` range, unknown rooms `DEVICE_NOT_FOUND`, `12` analytical questions falling through to LLM) | **PASS** (`108/108` deterministic routing assertions in `BilingualEvaluationSuiteTest`) |
| Assistant ViewModel E2E Contract | `"nyalakan ac lg"` (`0` LLM calls, `1` IR frame), text-only `Regenerate` (`allowTools = false`, zero extra IR transmit), `"nyalakan lampu jam 7"` AM/PM -> `"19.00 (Malam)"` (`hour=19`, `ONCE:*`) only saved after `approveProposal` | **PASS** (`AssistantSprint08Test`) |

## 2. Live On-Device `gemma-4-E2B-it.litertlm` Inference (`POCO X7 Pro`)

| Metric | Status | Notes |
| :--- | :---: | :--- |
| Time-to-First-Token (`TTFT` ms) | **BLOCKED** | Weights (`2,588,147,712` B internal copy / Edge Gallery `.litertlm`) present on POCO X7 Pro; live chat inference run blocked when device locked/disconnected before interactive capture. |
| Prefill / Decode Speed (`tok/s`) | **BLOCKED** | Same cause; runtime `lastBenchmarkMetrics()` capture is wired into `LiteRtAiEngine.kt` and surfaced cleanly in **Settings → Hardware & Native Engine Diagnostics** (`lastAssistantDiagnosticJson`). |
