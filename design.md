# RemotePlus — Design system & UX v1

## Direction
Modern minimalist Hand-Drawn & Crayon Sketch UI: calm paper canvas, subtle imperfect illustrated outlines, restrained color, generous whitespace. References provided by user show category grids, AC state display, speed/mode/swing controls, and saved remotes; retain these interaction patterns, not their dated visuals. Sketch is decorative, controls retain crisp geometry and predictable hitboxes. No stock gradients, faux glass, excessive rounded cards or textured text.

## Tokens
Light: paper #FAF7EF, surface #FFFFFF, ink #252A28, secondary #505A53, sage #DCE9DA, action #285C46, blue #D9E9F5, accent ochre #F3D79D, error #9C352C, outline #777B71. Dark: canvas #1C211F, surface #272E29, ink #F4F0E7, accent #A9D4B7. Validate contrast in implemented combinations; never rely on color alone. Typography: system sans (Roboto) body, optional locally bundled licensed hand-drawn font for small decorative heading only. 4dp baseline, 8/12/16/24/32 spacing, 16dp card corners, 24dp primary panels; 48dp minimum touch. Sketch icons use deterministic vector paths with mild wobble, one low-opacity texture asset if performance allows, no per-frame random jitter. Haptics optional, animations 120–220ms, respect reduced motion.

## Navigation
Bottom bar: Devices, Add, Assistant, Settings. Remote is contextual screen opened from Devices; back restores list. Search, room filter and favorites at top. No login. Empty state shows Add device. Hardware status visible without blocking model/chat management.

## Screen wireframes (illustrative)
```text
HOME                      ADD DEVICE
RemotePlus     IR ready   Add a device         ×
Good morning              Search type or brand
[ Search devices      ]   [TV] [AC] [Fan]
All | Bedroom | Living    [STB] [Projector] [Audio]
[ AC   Bedroom     (⏻)]   [More categories...]
[ TV   Living      (⏻)]   Choose brand → model
[ + Add device        ]   Test signal → Did it work?
Devices Add AI Settings   Save room and nickname

AC REMOTE                 ASSISTANT
‹ Bedroom AC   ···       Local assistant   ● Ready
   [sketch AC]            You: Nyalakan AC kamar
 Desired: 24°C            AI: [Bedroom AC • Power ON]
 [ − ]   24°   [ + ]      Signal sent · not verified
 [ Power ] [ Cool ]       You: Set to 22 degrees
 [ Fan ] [ Swing ]        AI: [22°C · Signal sent]
 [ Timer ] [ Sleep ]      [ Type command ... ] [Mic]
 Last signal: sent        ID / EN · Offline
```
TV remote: top power/source, central D-pad/OK, back/home/menu, volume/channel rockers, mute, optional number pad. Fan speed steps, swing and timer only when supported. AC display always labelled desired/last commanded, not sensor temperature. Power toggle icon does not imply state. Show disabled capability explanation, not inaccessible dead buttons.

## AI UI states
Model absent: explain offline setup with Download model (opens verified HF URL) and Select folder/file. Import: bytes/progress, cancel. Ready: prompt chips in ID/EN; mic push-to-talk shows recording indicator, transcript and cancel; final unambiguous low-risk command can auto-send after final recognition, optional preview setting. Ambiguous commands show device choices; high-risk explicit confirmation; receipt card shows exact target/action and sent-unverified. Errors offer retry only as explicit new user action. No fake assistant typing or simulated success. Model settings show model version, size, storage path label, remove/reimport, runtime capability and STT language. Chat works as typed fallback when STT unavailable; manual remote remains available when model absent.

## Accessibility and localization
TalkBack labels for icons and temperature controls, focus order, state descriptions, font scale 200%, landscape/compact width, no color-only statuses, contrast checks. Indonesian and English string resources, locale-independent storage of Celsius with optional display conversion. No hardcoded UI strings. Compose previews for light/dark, loading, empty, unsupported, error and large font. Screenshot tests for key screens and actual device usability. Sketch illustration assets original or licensed, not copied from reference app screenshots.

## Design acceptance
- [ ] Consistent tokens and reusable buttons/cards
- [ ] All actions reachable with TalkBack and large font
- [ ] Clear signal sent vs physical state distinction
- [ ] Unsupported hardware/model and permission errors visible
- [ ] No clipped text, false affordances or decorative overload
- [ ] Preview and real-device screenshots saved in current sprint output

---

## Sprint 03 Revision 01 — 5-Tab Smart Home Navigation & FigCraft Wireframes
- Extended bottom `NavigationBar` cleanly to **5 primary tabs**: `Home` (Homes, Today's Energy card, Rooms & Device Groups, Quick Scenes, unified IoT + IR grid, IR Hardware status), `Energy` (`EnergyDashboard` Day/Week/Month/Year chart + IDR tariff + CSV), `Smart` (Tap-to-Run Scenes + Repeat/Countdown/Overcharge/Overload Automation Rules + Execution Logs), `AI` (Local Gemma 4 E2B IT + 11 tools + proposal approval), and `Settings` (Manual IR Lab shortcut, IDR Tariff, Child Lock PIN/Biometric, Model Manager, Backup, Language/Theme, `GPL-3.0-or-later` Notices).
- Added hand-drawn vector components in `:core:designsystem`: `PlugSketch`, `BulbSketch`, `EnergyHomeSketch`, `SceneSketch`, and `EnergyBarChart`.
- Prototyped in `design/sprint-03-smart-home.figcraft` (`design/exports/sprint-03-smart-home-overview.png`) and verified with live physical **POCO X7 Pro** captures under `output/sprint-03/revision-01/evidence/`.

---

## Sprint 03 Revision 03 — Tuya Smart Life Dashboard, 4-Tab Plug & Flow Automation Parity
- **Smart Home Dashboard (`:feature:devices`):** Added `Favorites | All | Unassigned` view tabs, a 5-item `+ Add` menu (`Add Device`, `Create Automation`, `Create Tap-to-Run`, `Add Card`, `Scan QR Code`), a customizable `Add Card` modal, an honest offline `Indoor Environment` card (`"No local sensor paired"` when absent), an `Ask Local AI` quick bar, IoT availability/fault/child-lock/high-risk badges, favorite toggles, and a high-risk pump confirmation modal.
- **4-Tab Smart Plug Detail (`:feature:energy`):** Reorganized plug controls into `Power`, `Timer` (6 modes: `Countdown`, `Schedule`, `Circulate`, `Random`, `Inching`, `Astronomical` with local lat/lon solar preview), `Electricity` (`Statistics` with `< Prev / Next >` + interactive bar tap tooltip, and `Operation Monitoring` with `TelemetryTrendChart`, PF, and DP 26 fault state), and 5-section `Settings` (Locks with hardware reset notice, Relay Restore, LED Mode, Overcharge/Overload, and confirmed `Clear Power Data`).
- **Automation Templates & Structured Builder (`:feature:automation`):** Added 4 Recommended Local Templates on `SmartHubScreen` and upgraded `AutomationEditorScreen` into a 3-step `1. IF Trigger -> 2. Conditions (ALL AND / ANY OR) -> 3. THEN Actions` builder with live schedule conflict advisories.

---

## Sprint 04 — UI/UX Redesign & Anti-AI Slop
- **Normalized Design Tokens (`:core:designsystem`, `design/tokens.json`):** Added `outlineVariant` soft hairlines (`#DAD5C8` light / `#39433D` dark), `RemotePlusTypography`, `TabularNumeralStyle` (`tnum` for temperatures, timestamps, kWh, and Watts), `RemotePlusShapes`, `RemotePlusLayout` (`screenPadding = 16.dp`, `topBarHeight = 52.dp`), and `RemotePlusMotion` (`140 ms` / `200 ms`, reading Android `ANIMATOR_DURATION_SCALE == 0f` for reduced motion).
- **Reusable Native Primitives & Single-Inset Shell:** Added `RemoteTopBar` (pinned outside `verticalScroll` across secondary screens), `SectionHeader`, selectable `SegmentedToggle` (`Surface(selected, onClick)`), `SettingsSectionCard` / `SettingsRow`, `tactilePressScale`, and deterministic dual-stroke `drawCrayonStroke` in `RemoteSketch.kt`. `MainActivity` consumes outer `Scaffold` padding via `.consumeWindowInsets(scaffoldPadding)`, sets `android:windowSoftInputMode="adjustResize"`, and pairs `WindowInsets.systemBars` + `.imePadding()` on input screens so IME overlays never overlap the status bar or double-pad composers.
- **Ergonomic Screen Refinements (Feature Parity Preserved):**
  - **Home (`DevicesHomeScreen`):** Compact energy/environment/AI bars, `Add device` / `Tambah perangkat` CTA copy, inline `Remove` clutter moved to card `⋮` overflow, and unified `Surface(onClick)` interaction.
  - **Add & Pair (`AddDeviceScreen`, `PairDeviceScreen`, `ManualIrLabScreen`):** `Infrared | Wi-Fi / LAN` primary toggle, Popular Brands strip, circular `108.dp` `Test Power` trigger with `< / >` profile steppers, Easy/Advanced IR toggle, and keyboard `ImeAction.Done` dismissal on QR payload entry.
  - **AC & Smart Plug (`AcRemoteScreen`, `SmartPlugDetailScreen`):** Single-viewport portrait AC hero + symmetrical capability-gated keypad; equal-width 4-tab bar (`Power | Timer | Electricity | Settings`) with instant synchronous tab state (`SmartPlugDetailViewModel` `PlugEnergySnapshot` separation) and `108.dp` circular Power hero trigger.
  - **AI & Settings (`AssistantScreen`, `ToolsSettingsScreen`):** Scrollable transcript above a flush bottom IME composer (`EN / IN` + Mic + Input + Send) and native grouped `SettingsSectionCard` / `SettingsRow` layout with collapsible Command History.

---

## Sprint 04 Continuation — Functional & Ergonomic Refinements (`revision-01`)
- **Manual IR Lab (`ManualIrLabScreen`) & Custom Remote (`TvRemoteScreen`):** Expanded into a 3-tab `SegmentedToggle` (`Easy Mode | Advanced | Sequence`) above `GlobalIrSearchCard` (`ImeAction.Search`), adding a 4-step Guided Discovery progression (`Step 1..4 of 4`) with a live `kHz` `WaveformPreviewCanvas`, `Prev`/`Retry`/`Skip`/`Pause`/`Stop` transport buttons, secondary-command verification, session history list, bounded `50..10000 ms` Sequence Builder, and custom-profile layout editing + SAF JSON export (`Add`, `Rename`, `Move`, `Remove`, `Reset`).
- **Smart Plug Compact Dashboard & Pairing Guides (`SmartPlugDetailScreen`, `AddDeviceScreen`):** Added side-by-side `Live power` (`W`) and `Today` (`kWh`) cards and a 2×2 `Quick controls` grid (`Schedule`, `Countdown`, `Child lock`, `Smart Off`) on the Power tab, configurable `Threshold (W)` / `Obs (min)` / `Grace (min)` inputs with amber high-risk pump warning on `PlugSettingsTab`, and transport-specific `PairingGuideCard(transportType)` inside `AddDeviceScreen`.
- **Agentic AI (`AssistantScreen`):** Added Crayon `ActionFeedbackCard` components (`State confirmed` vs `Sent (unverified)`, zero raw JSON), clickable `"Name (Room)"` disambiguation chips, direct `IR Lab` / `Add Device` navigation actions, Room-backed `Suggested actions`, active-turn `Cancel`, and top-bar `Clear session`.
- **Accessibility Polish (`MainActivity`):** Applied `maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis` on bottom `NavigationBarItem` labels so `font_scale = 2.0` renders cleanly without mid-word character wrapping.

---

## Sprint 05 — SAF Persistence, Verified Local AI Download, Native Permission Stability & Clean Crayon Refinement
- **Native Permission & ActivityResult Stability (`FR-501`, `FR-513`):** Pinned `androidx.fragment:fragment-ktx:1.8.6` across dependencies so `BiometricPrompt` retains `FragmentActivity` without 16-bit `requestCode` overflows; introduced shared `:core:designsystem` `PermissionAndPickerHelper` (`findActivity()`, `ON_RESUME`-refreshed permission state, 450 ms launcher cooldown, `ActivityNotFoundException` / `SecurityException` guards, and `Open App Settings` recovery); fixed `OfflineQrCameraView` lifecycle pause/stop release and padded MediaTek YUV luminance stride decoding; added version-gated BLE & Nearby Wi-Fi manifest compatibility.
- **First-Launch SAF Workspace & Room v6 (`FR-502..FR-503`):** Added `StorageOnboardingScreen` (`Select Storage Folder` via `OpenDocumentTree` + `Use App-Private Storage` fallback) initializing `RemotePlus/{models,devices,profiles,automation,energy,ai,settings,backups}` with non-destructive versioned JSON restore/auto-sync while keeping credentials encrypted exclusively in Android Keystore.
- **Resumable Local AI Onboarding & Streaming Chat (`FR-504..FR-506`):** Moved manual `.litertlm` SAF import and technical model telemetry to **Settings → Local AI**; replaced AI empty state with a focused one-click **`Download AI Model`** card backed by WorkManager (`DATA_SYNC` foreground, HTTP `Range` resume, exact SHA-256 verification), `Pause`/`Resume`/`Cancel`/`Retry`, SAF `models/` auto-discovery, `Conversation.sendMessageAsync` streaming (`Stop`/`Regenerate`/`New chat`/`Clear`), collapsible action cards, and `31` deterministic offline tools.
- **Strict Brand IR Pairing & Clean Crayon Top-Viewport UX (`FR-507..FR-512`):** Restricted `UniversalDeviceCatalog.candidateProfileIdsFor` strictly to `(category + brand)`, simplified `PairDeviceScreen` to a single `< [Test Power] >` stepper, normalized TV `*_arrow` keys, promoted full-featured LG/Sony profiles inside `172` Rust-validated `CC0-1.0` `.ir` assets (`2` starter + `170` expanded), reset stale Home filters + returned directly to `Home` on Save, promoted **My Devices** immediately to Home's top 2-column viewport, and moved `AcRemoteScreen` / `TvRemoteScreen` dispatch receipts to non-blocking Snackbars / compact footers.

---

## Sprint 06 & Sprint 07 — Clean Crayon Redesign, Unified IR/IoT SQLite Browsers & Dynamic Smart Controllers

- **Prototyped Design System (`design/sprint-06-clean-crayon.figcraft` -> `design/exports/sprint-06-clean-crayon.png`):**
  - **Uncluttered Home (`DevicesHomeScreen`):** Promoted user-added Smart Home & IR grids directly to the top viewport; moved sprawling `InfraredHardwarePanel` / `LocalBridgePanel` out of Home into a single compact `HardwareStatusCompactBanner` footer linking directly to **Settings → Hardware & Native Engine Diagnostics**; replaced chip walls with clean `Favorites | All | Unassigned` tabs and grouped Quick Scenes.
  - **3-Step Mi Remote Funnel (`AddDeviceScreen`):** Pinned `Infrared | Wi-Fi / LAN` + Smart setup mode chips cleanly below `RemoteTopBar` outside the scrollable pane so tab navigation never disappears off-screen; eliminated duplicate `Popular brands` vs `All brands` walls in favor of a 26-category Crayon `CategorySketch` grid -> single searchable brand selector (`Filter brands (209 shown)`) -> paginated offline SQLite results (`12,124` IR profiles).
  - **Edge Gallery, Multi-Model & Attribution Transparency (`AssistantScreen`, `ToolsSettingsScreen`):** Added multi-model `.litertlm` switcher chips (`RemotePlus/models/` + user-granted external SAF folders), **Open Edge Gallery** package handoff (`com.google.ai.edge.gallery`), optional loopback `127.0.0.1:8080/v1` Edge AI Server toggle, live Hardware & Native Engine Diagnostics card, and dynamic **Open-Source Dataset Attributions** modal reading live SQLite `sources` commits and SPDX licenses.
- **Capability-Driven Crayon Smart Home Controllers (`feature:remote`, `feature:devices`):**
  - **9,097-Profile IoT Catalog Browser (`IotCatalogBrowserCard`):** Category tabs + searchable manufacturer selector + lazy schema loading (`38,454` DP/entity schemas) alongside protocol chips across 10+ local protocols (`Tuya LAN 3.1–3.5`, `Shelly HTTP / RPC`, `Tasmota / OpenBeken HTTP`, `ESPHome REST / SSE`, `TP-Link Kasa TCP`, `Sonoff DIY LAN`, `Xiaomi MiIO LAN`, `Local MQTT / Zigbee2MQTT`, `Home Assistant Local`, `Matter Local`).
  - **Smart Bulb & RGBCW (`SmartBulbRemoteScreen`):** Custom Jetpack Compose Canvas HSV `CrayonColorWheelPicker` (`hsvWheel` gradient + live hex readout + `Warm Amber` / `Soft Coral` / `Sage` presets), linear brightness bar, and color-temperature `2700 K .. 6500 K` gradient slider (`2500 K` -> cool blue).
  - **Curtain, Lock, Thermostat, Vacuum & Dynamic Schema Cards (`UniversalIotControlScreen`, `CurtainPreviewSketch`):** Hand-drawn `CurtainPreviewSketch(openPct)` animated drape graphic with single-line non-wrapping `Open | Stop | Close` (`PaddingValues(horizontal = 8.dp, vertical = 10.dp)`) + slider, Robot Vacuum mode/suction/dock controls, Thermostat target/mode cards, interactive generic DP controls rendered dynamically from JSON entity schemas, and mandatory red confirmation interlocks for high-risk appliances (`SMART_DOOR_LOCK`, `SMART_GARAGE_DOOR`, `SMART_OVEN`, `WATER_HEATER`, `SMART_CIRCUIT_BREAKER`, `SMART_GAS_VALVE`, `EV_CHARGER`, `SMART_PUMP`).

---

## Sprint 08 — Functional Recovery, Clean Crayon Remote/Assistant UX & Local AI Reliability

- **Prototyped Wireframes (`design/sprint-08-clean-crayon.figcraft` -> `design/exports/sprint-08-overview.png`):**
  - **Function-First AC & Device Remotes (`AcRemoteScreen`, `TvRemoteScreen`, `UniversalIotControlScreen`):**
    - Removed technical/protocol jargon (`LG AC (28-bit Checksum)`, `Desired · IR state unverified`, `Protocol & Checksum` box, raw IP subtitles) from routine remote screens and relocated latest signal/AI/IR diagnostics cleanly into **Settings → Hardware & Native Engine Diagnostics** (`ToolsSettingsScreen`).
    - Streamlined the AC remote above the fold to mirror Mi Remote ergonomics inside the Clean Crayon aesthetic: `Last setting` + `AcSketch` + `54.sp` tabular temperature + localized `Mode · Fan`, `[ - ]  (Power)  [ + ]`, `[Mode] [Fan] [Swing]`, `[Eco] [More]`, calm inline `Signal sent`, and compact `Ask Assistant`.
    - Redesigned **`More controls`** into a proportionate sheet with LG Energy Control levels (`Off | 80% | 60% | 40%`), balanced 2-column chunked grid of supported controls (omitting `(N/A)` dead buttons), quick Mode/Fan selector chips, Turn On / Turn Off, and contextual *"No response? Try another remote profile"* variant switcher (`LG_28BIT` / `LG2_DUAL_28BIT` / `LG_ESAVER_28BIT`) preserving user-saved device name and room.
  - **Hybrid Bilingual Assistant & Clean `Asisten` Redesign (`AssistantScreen`, `AssistantViewModel`, `AssistantIntentRouter`, `AssistantContextBudget`):**
    - **Root Overflow Fix:** Resolved `LiteRT-LM` `2951 >= 2048` input token exhaustion via compact `COMPACT_SYSTEM_INSTRUCTION`, intent-scoped dynamic tool registration (`AssistantIntentBucket` registering 0–4 targeted schemas per turn instead of all 31), bounded sliding conversation history (`AssistantContextBudget`), `4096`-token engine initialization (with safe `2048` fallback), and automatic compressed-context retry + diagnostic persistence (`AiDiagnosticSnapshot`).
    - **Hybrid Routing & Idempotency:** Added bilingual (`ID` / `EN`) `AssistantIntentRouter` for deterministic <10 ms execution of explicit AC, Eco, Smart Lamp, Plug, TV, Energy, and Schedule commands while reserving local Gemma inference for analytical/open-ended reasoning; enforced Child Lock, ambiguity clarification, temperature range bounds, and text-only `Regenerate` (`allowTools = false` so hardware commands never re-fire).
    - **Clean Wireframe UX:** Renamed screen header cleanly to **`Asisten` / `Assistant`** with calm status (`● Siap · Lokal` without raw `.litertlm` filenames), moved `"ID | EN"` segmented toggle (`"ID"`, not `"IN"`) and `⋮` menu (`New chat`, `Clear session`, `Select .litertlm`, `Model & Diagnostics -> Settings`) into the header, added grounded device suggestions and dedicated **`Buat jadwal` / `Create schedule`** confirmation cards (`19.00 WIB` + `Hari ini · Sekali` + `Simpan jadwal`) with AM/PM clarification on ambiguous hours (`"jam 7"`), and anchored a clutter-free IME-safe bottom composer bar.
