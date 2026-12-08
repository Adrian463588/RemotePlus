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
- **Physical LG AC & Smart Lamp responses remain `BLOCKED` (no live bench appliances available on test site).**

## Patch Release (`v0.8.1`, `versionCode = 9`, Branch `fix/ai-ir-ux-readme-v081`)
1. **Direct Offline IR Routing & Missing-Model Guard (`core/ai`, `feature/assistant`):**
   - `AssistantIntentRouter.kt`: Added token-bag device name matching (`"matikan ac lg"` resolves saved `LG AC`), space-normalized room resolution (`"bedroom"` <-> `"bed room"`), colloquial ID/EN power verbs (`matiin`, `nyalain`, `idupin`, bare `on`/`off` guarded against feature toggles), bare AC temperature parsing (`16..30`), and natural action+room IR confirmation replies (`"Turning off LG AC in Bedroom — infrared signal sent."`).
   - `AssistantViewModel.kt`: Guarded `regenerateLast()` when neither local `.litertlm` nor loopback server is active (eliminating repeated `"Local AI model is not imported yet..."` spam), collapsed identical consecutive fallback guidance bubbles cleanly, and provided dynamic saved-device examples.
   - `AssistantScreen.kt` & `strings.xml`: Hid `Regenerate` button unless `modelReady`, fixed `LaunchedEffect` auto-scroll clipping on finalized replies, and shortened offline header badge to `Direct mode · Offline` / `Mode langsung · Offline`.
2. **AC Remote Clean Crayon Refinement (`feature/remote`, `app`):**
   - `AcRemoteScreen.kt`: Removed duplicate `"Off"` in the hero display (`Last: 24°C · Cool` when off), updated the Eco icon from `Bolt` to `EnergySavingsLeaf`, and replaced the mid-screen `FilledTonalButton` with a docked Clean Crayon `Ask Assistant` footer card (`Surface` + sparkle badge + contextual device hint + chevron) anchored cleanly above system insets.
   - `MainActivity.kt`: Updated AC `onOpenAssistant` navigation to use `launchSingleTop = true`.
3. **Documentation & Release Overhaul (`README.md`, `CHANGELOG.md`, `app/build.gradle.kts`):**
   - Restructured `README.md` into 8 clear sections (Banner/Header, Installation, APK Download, Project Overview, Tech Stack, Architecture with User Flow & Room `v7` ERD Mermaid diagrams, Screenshots across all 6 surfaces, Author & License).
   - Bumped `versionCode = 9`, `versionName = "0.8.1"`, added `CHANGELOG.md`, and captured post-fix device screenshots in `evidence/after/01-ac-remote-refined.png` and `evidence/after/02-ai-direct-command.png`.

## Patch Release (`v0.8.2`, `versionCode = 10`, Branch `fix/voice-to-text-v082`)
1. **Live Logcat Diagnosis on POCO X7 Pro (`QSWSEMRKNFZ9LJRC`):**
   - Identified root cause of non-responsive Assistant mic: `DefaultAndroidSpeechDriver` forced `SpeechRecognizer.createOnDeviceSpeechRecognizer` + `EXTRA_PREFER_OFFLINE = true` (routing to `com.google.android.as` `SodaSpeechRecognizer`, which failed immediately with `ERROR_LANGUAGE_UNAVAILABLE (code 13)` because no offline language pack was installed), while `com.google.android.tts/...GoogleTTSRecognitionService` is the configured `voice_recognition_service` and `SpeechState.Error` had no UI surface.
2. **Voice-to-Text Fixes (`core/speech`, `feature/assistant`):**
   - `AndroidSpeechRecognizerAdapter.kt`: Added automatic one-shot fallback from failed on-device offline capture (`LANGUAGE_UNAVAILABLE`, `RECOGNIZER_ERROR`, `NETWORK`) to `SpeechRecognizer.createSpeechRecognizer(context)` with `preferOffline = false`; marshaled all `SpeechRecognizer` calls onto `Looper.getMainLooper()`; tuned silence endpointing (`2,000 ms` complete silence, `1,500 ms` minimum speech); and preserved partial transcripts when `NO_MATCH`, `TIMEOUT`, or empty `onResults` occur.
   - `core/speech/src/main/AndroidManifest.xml`: Added `<action android:name="android.speech.action.RECOGNIZE_SPEECH" />` to `<queries>`.
   - `AssistantViewModel.kt` & `AssistantScreen.kt`: Synced `onStartVoiceCapture()` with active `uiState.value.speechLanguage` (`ID | EN`), allowed identical voice phrases across repeated captures, highlighted the active listening mic/Stop control + localized listening strip, surfaced localized `SpeechState.Error` messages with a **System Voice** (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`) launcher button, and bumped version metadata to `v0.8.2` (`versionCode = 10`) in `app/build.gradle.kts`, `ToolsSettingsScreen.kt`, `CHANGELOG.md`, and `README.md`.

## Minor Release (`v0.9.0`, `versionCode = 11`, Branch `feat/home-screen-widgets-v090`)
1. **Shared Container & Widget Coordinator (`app/src/main/kotlin/com/remoteplus/`):**
   - `RemotePlusContainer.kt` & `MainActivity.kt`: Exposed thread-safe singleton `RemotePlusContainer.getInstance(context)` and shared `intentRouter` so Home Screen widgets execute IR, LAN/Tuya, and AI routing cleanly in the background even when the main activity is closed.
   - `WidgetActionExecutor.kt` & `WidgetPreferencesStore.kt`: Implemented `WidgetActionExecutor` delegating to `UniversalDeviceDispatcher` (`CommandSource.WIDGET`) and `AssistantIntentRouter` -> `RemoteToolExecutor`, plus isolated per-`appWidgetId` storage and cross-widget sync.
2. **Multi-Instance Device Remote Widget (`DeviceRemoteWidgetProvider`, `DeviceWidgetConfigureActivity`):**
   - Built searchable Compose device configurator linking any saved IR or LAN/Tuya device (`widgetFeatures="reconfigurable"`) and category-tailored `RemoteViews` (`AC`, `TV`, `SMART_PLUG`, `SMART_BULB`) styled in Clean Crayon light/dark tokens (`values/colors.xml`, `values-night/colors.xml`).
3. **AI Assistant Widget (`AiAssistantWidgetProvider`, `AiWidgetPromptActivity`):**
   - Built compact launcher widget with 2 dynamic saved-device quick commands + translucent Compose voice/text overlay (`Theme.RemotePlus.WidgetOverlay`) returning live `"<Device>: <State> (IR/LAN)"` status and refreshing matching Remote Widgets.
4. **Release & Docs Overhaul:**
   - Bumped `versionCode = 11`, `versionName = "0.9.0"`, updated `CHANGELOG.md` and `README.md`, and installed `v0.9.0` onto physical POCO X7 Pro (`QSWSEMRKNFZ9LJRC`).
