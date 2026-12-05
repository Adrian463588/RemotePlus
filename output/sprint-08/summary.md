# Sprint 08 Summary — Clean Crayon AC Remote, LG Energy Control & Reliable Local Assistant (`v0.8.0`)

- **Version:** `0.8.0` (`versionCode = 8`)
- **Branch:** `feat/sprint-08-crayon-ac-eco-ai`
- **Canonical OpenSpec Change:** [openspec/changes/sprint-08-crayon-ac-eco-ai/](../../openspec/changes/sprint-08-crayon-ac-eco-ai/proposal.md)

## Implemented Scope (`BUG-801` – `BUG-810`)
1. **LG AC Energy Control (`80% / 60% / 40% / OFF`), Quiet & `e-Saver` Variant (`BUG-802`):**
   - `native/ir-core/src/ac_protocols.rs`: Updated `encode_lg_request` to emit documented LG special command words when toggled (`0x88C7D00` 80%, `0x88C7E01` 60%, `0x88C8004` 40%, `0x88C7F02` OFF; `0x88CA60C` Quiet ON, `0x88CA70D` Quiet OFF) alongside `LG2_DUAL_28BIT` timing and new `AcProtocol::LG_ESAVER_28BIT` (`0x8810045` toggle on `ac-lg-esaver-28`).
   - Preserved `ABI v1` by packing 2-bit Eco level (`80%`/`60%`/`40%`) into `flags` bits `8..9` inside `NativeBridge.kt`.
   - `UniversalDeviceCatalog`: Expanded dedicated AC protocol registry to `20` profiles (`ac-lg-standard-28`, `ac-lg-dual-28`, `ac-lg-esaver-28`, plus Daikin/Gree/Samsung/Panasonic/Mitsubishi/Sharp/TCL/Haier/Fujitsu/Midea/Toshiba/Kelvinator).
   - `AcRemoteViewModel`: Added `setEcoLevel(pct)`, power-off Eco guard, and in-place compatible profile switcher preserving paired device name and room.
2. **Clean Crayon Remote UX & Settings Diagnostics (`BUG-801`, `BUG-803`, `BUG-804`, `BUG-809`):**
   - `AcRemoteScreen.kt`: Function-first layout (`[ - ] [Power] [ + ]`, `[Mode] [Fan] [Swing]`, `[Eco] [More]`), single non-duplicative state badges, balanced 2-column `More controls` sheet with Energy Control level chips and `"Try another remote profile"` trigger, zero `Protocol & Checksum` or `N/A` clutter on daily screens.
   - `TvRemoteScreen.kt` & `UniversalIotControlScreen.kt`: Removed technical protocol/IP boilerplate from everyday remote surfaces.
   - `ToolsSettingsScreen.kt`: Added localized **Hardware & Native Engine Diagnostics** (`values` & `values-in`), latest signal encoded hex, local AI runtime/token diagnostic summary rows, and one-tap **Copy Diagnostics Summary** (non-secret runtime summary only).
   - Replaced unused `BoxWithConstraints` wrappers across `:feature:automation`, `:feature:devices`, `:feature:energy`, `:feature:remote`, and `:feature:settings` with `Box`, and resolved `NewApi` (`PackageInfoFlags.of(0L)`) and library manifest lint checks (`core/ai`, `feature/devices`).
3. **Local Assistant Token Budget, Hybrid Bilingual Router & Grounded Scheduling (`BUG-805`, `BUG-806`, `BUG-807`, `BUG-808`):**
   - `AssistantContextBudget.kt`: Defines `AssistantIntentBucket`, compact system prompt (~`47` tokens), sliding 6-turn history window bounded to `1536` input tokens (`DEFAULT_ENGINE_MAX_TOKENS = 4096` with `2048` fallback), overflow error classification, and diagnostic serialization (`AppPreferencesRepository.lastAssistantDiagnosticJson`).
   - `RemoteToolExecutor.kt` (`toolSchemasForBucket` / `openApiToolProviders(onToolExecuted, bucket)`): Narrows LiteRT-LM tool schemas per turn (`GENERAL_CHAT = 0`, all 8 buckets `<= 7` tools and `< 650` overhead tokens) vs passing all tools at once (which previously hit `2951 >= 2048` on device); supports relative AC `temp_delta` stepping (`+1°C` / `-1°C`) and `"smart"` route metadata on schedule list results.
   - `LiteRtAiEngine.kt`: Pre-flight conversation reset above `1350` estimated tokens, single pre-dispatch compressed retry on `Status Code: 3` / context overflow (`hasToolExecutionAttempted` guard prevents repeating side-effects), benchmark capture via `lastBenchmarkMetrics()`, and human-readable Indonesian/English chat error mapping.
   - `AssistantIntentRouter.kt` & `AutomationScheduler.kt`: Bilingual (`ID`/`EN`) deterministic parser handles direct AC/Eco/Light/Plug/TV/Energy, schedule inspection (`"daftar jadwal"` / `"list schedules"`), relative temperature adjustment (`"turunkan/naikkan suhu ac"`), and timed schedules (`ONCE:YYYY-MM-DD` stored in `AutomationRule.triggerMetric` with Room `v7` unchanged), while flagging unknown rooms (`DEVICE_NOT_FOUND`), child locks (`LOCKED`), and bare hours (`AM/PM`).
   - `AssistantViewModel.kt` & `AssistantScreen.kt`: Text-only `Regenerate` (`allowTools = false`), AM/PM disambiguation rewrite with word-boundary matching, calm `Asisten` header hiding raw `.litertlm` filenames, `ID | EN` toggle synced to app language, overflow `⋮` menu (`New chat`, `Clear session`, `Select .litertlm`, `Edge Gallery`, `Model & Diagnostics`), grounded `ScheduleProposalCard` (`Simpan jadwal` -> **`Buka Smart`** / **`Open Smart`** routed in `MainActivity.kt`), and `Buka remote` action links.
4. **Pastel Repository Banner & Readable Documentation:**
   - Generated Clean Crayon pastel banner [remoteplus-banner-pastel.jpg](../../design/exports/remoteplus-banner-pastel.jpg) and updated [README.md](../../README.md) with user-friendly onboarding, example voice/chat commands, FAQ, and `v0.8.0` verification status.

## Deviations & Remaining Blockers
- Physical LG AC & Smart Lamp responses remain `BLOCKED` (no live bench appliances available on test site).
- Live `gemma-4-E2B-it.litertlm` inference on POCO X7 Pro and full `:app:connectedDebugAndroidTest` UI suite + post-fix `after/` screenshots are marked `BLOCKED` (device keyguard engaged before automated UI run; updated UI tests compiled cleanly into `app-debug-androidTest.apk`, pending unlocked execution).
