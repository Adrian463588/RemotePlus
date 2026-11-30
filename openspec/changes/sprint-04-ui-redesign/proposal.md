## Why

RemotePlus already provides full offline Infrared (18 device categories, 48 profiles, 9 Rust AC full-state codecs, Manual IR Lab), offline Smart Home IoT (Tuya LAN, MQTT, Home Assistant, QR provisioning, 4-tab plug detail, 6 timers, local Energy monitor, Automation rules/templates), local Gemma 4 E2B IT assistant + bilingual STT, Child Lock, and GPL-3.0-or-later compliance. However, visual inspection on POCO X7 Pro and comparison against Mi Remote and Tuya Smart Life show urgent UI/UX regressions that violate Anti-AI-Slop mobile standards:

1. **Double Window Insets & Dead Top Space (P0):** `MainActivity`'s root `Scaffold` applies padding without `consumeWindowInsets(scaffoldPadding)`, while inner screens apply `Scaffold(contentWindowInsets = WindowInsets.safeDrawing)` and `24.dp` padding, creating a ~100dp empty band above secondary titles and excess spacing on tabs.
2. **Oversized Controls, Raw Text Back Buttons & Cluttered Cards (P0):** Secondary screens stack `TextButton("Back")` above a large 32sp headline; Home Smart IoT cards place inline `Remove` buttons next to every item and still say `"Add TV device"`; `AddDeviceScreen` displays 5 equal-weight chips instead of primary Infrared vs Wi-Fi/LAN segmentation.
3. **Viewport Clipping & Cramped Tabs (P0):** `AcRemoteScreen` hero/keypad rows push `Sleep / More / Ask AI` too far down on compact portrait screens; `SmartPlugDetailScreen` 4-tab chips clip `Settings` on the right edge; `AssistantScreen` places language chips/composer inside a plain `Column` scroll without pinning the composer above the keyboard and bottom bar.
4. **Inconsistent Crayon Identity & Debug-Style Settings (P1):** Illustrations mix thin wireframe strokes without unified Crayon Sketch craftsmanship, interactive buttons lack purposeful reduced-motion-aware tactile feedback, and `ToolsSettingsScreen` stacks 8 uniform bordered boxes like a debug panel rather than native Android Settings groups.

## What Changes

- Reconcile `PRD.md` Section 6 numbering explicitly: Sprint 03 already delivered SAF model lifecycle, local Gemma 4 E2B IT chat, bilingual STT, 18-category Mi Remote parity, and Tuya Smart Life parity; therefore OpenSpec `sprint-04-ui-redesign` governs **Sprint 04: UI/UX Redesign & Anti-AI Slop** (`S04-01`..`S04-16`) without modifying historical sprint outputs.
- Upgrade `:core:designsystem` (`RemotePlusTheme`, `RemotePlusTypography`, `RemotePlusShapes`, `RemotePlusLayout`, `RemotePlusMotion`, `RemoteComponents`, `RemoteSketch`, `design/tokens.json`) with compact typography, `16.dp` layout spacing, single unified deterministic Crayon Sketch style on illustrations, tactile `140–200ms` micro-interactions honoring reduced motion, `RemoteTopBar`, `SectionHeader`, `SegmentedToggle`, and grouped `SettingsSectionCard` / `SettingsRow`.
- Fix single-inset ownership in `:app` (`MainActivity` `consumeWindowInsets` + calm crossfade `NavHost` transitions).
- Redesign UI across `:feature:devices` (Home, Add Device, Guided Pairing, Manual IR Lab), `:feature:remote` (AC ergonomic keypad, TV & category remotes, Smart Bulb, Device Group), `:feature:energy` (Smart Plug 4-tab fit + Energy Monitor), `:feature:automation` (Smart Hub, Automation Editor, Scene Editor), `:feature:assistant` (pinned bottom IME-aware composer), and `:feature:settings` (native grouped settings) while preserving 100% of existing business logic, Rust JNI, Room v5, accessibility semantics, and privacy/security guarantees.

## Capabilities

### New Capabilities
- `ui-redesign`: Ergonomic Material 3 + Modern Minimalist Hand-Drawn & Crayon Sketch redesign, single-inset shell, Mi Remote / Tuya Smart Life interaction polish, tactile micro-interactions, and visual/accessibility regression verification (`S04-01`..`S04-16`).

## Impact

- Pure UI/UX layer, design tokens, theme, string copy (`devices_add_tv` -> `"Add device"` / `"Tambah perangkat"`), Compose previews, UI tests, and documentation updates (`design.md`, `README.md`, `output/sprint-04/`).
- Zero changes to Room v5 schema, Rust IR codecs/JNI ABI, IoT network encryption/protocols, or permission timing (`RECORD_AUDIO` / `CAMERA` never requested on cold startup).
