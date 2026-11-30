## Context & Architectural Constraints

Sprint 04 is strictly a UI/UX & Design System refinement sprint built on top of the verified Clean MVVM multi-module architecture (`app`, `core/model`, `core/designsystem`, `core/nativebridge`, `core/remote`, `core/database`, `core/iot`, `core/speech`, `core/ai`, and `feature/*`). No business logic, Room schema (`v5`), Rust FFI ABI, or local network protocol may be replaced or stripped.

## Key Design Decisions

### 1. Single Window-Inset Ownership (`S04-02`, `S04-16`)
- **Problem:** `MainActivity` wrapped `NavHost` in a root `Scaffold` passing `scaffoldPadding` without `Modifier.consumeWindowInsets(scaffoldPadding)`, causing every child screen's `Scaffold(contentWindowInsets = WindowInsets.safeDrawing)` to apply top status bar and bottom navigation bar insets a second time.
- **Solution:** Apply `Modifier.fillMaxSize().padding(scaffoldPadding).consumeWindowInsets(scaffoldPadding)` on the `NavHost` host container inside `MainActivity`, and standardize inner screen horizontal padding from `24.dp` down to `16.dp` (`RemotePlusLayout.screenPadding`). Top-level tabs receive exact zero double insets inside `MainActivity` while standalone previews and isolated Compose tests still render safe system insets cleanly. Secondary screens without bottom bar use `RemoteTopBar` (`52.dp`) inside the single consumed container.

### 2. Design System Tokens & Typography (`S04-02`)
- **Color Roles:** Warm paper canvas `#FAF7EF` / `#FFFFFF` card surface in Light; warm charcoal `#1B201E` / `#242B27` surface in Dark, enriched with `outlineVariant` hairlines (`#DCD7C9` Light, `#38423C` Dark) to replace heavy uniform `1.dp` gray borders.
- **Compact Typography Scale (`RemotePlusTypography`):**
  - `headlineLarge = 24.sp`, `headlineMedium = 21.sp`, `titleLarge = 19.sp`, `titleMedium = 16.sp`, `titleSmall = 14.sp`, `bodyLarge = 15.sp`, `bodyMedium = 14.sp`, `bodySmall = 12.sp`, `labelLarge = 13.sp`, `labelMedium = 12.sp`, `labelSmall = 11.sp`.
  - Numeric readouts (`AC` temperature, `Energy` kWh/Watts, `Plug` V/mA) use `TabularNumeralStyle` (`fontFeatureSettings = "tnum"`) to avoid horizontal digit jump during `AnimatedContent`.
- **Shapes (`RemotePlusShapes`):** `extraSmall = 8.dp`, `small = 10.dp`, `medium = 14.dp`, `large = 20.dp`, `extraLarge = 24.dp`.
- **Motion (`RemotePlusMotion`):** `fastMs = 140`, `standardMs = 200`; `isReducedMotionEnabled()` honors Android `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` by short-circuiting transition/spring animations to instant state transitions.

### 3. Unified Deterministic Crayon Sketch Direction (`S04-02`)
- Illustrations (`RemoteSketch`, `AcSketch`, `RobotSketch`, `PlugSketch`, `BulbSketch`, `EnergyHomeSketch`, `SceneSketch`, `CategorySketch`) keep crisp minimal rounded geometry with a soft pastel tint fill, deterministic rounded primary stroke (`2.1f`–`2.4f`), and a subtle offset secondary whisper stroke (`+0.8f, +0.9f`, `alpha = 0.22f`) to give tactile hand-drawn warmth without per-frame randomness or noisy text/button textures.

### 4. Screen Ergonomics (`S04-03`..`S04-13`)
- **Home (`DevicesHomeScreen`):** Compact Home selector + `+ Add` pill menu; `Favorites | All | Unassigned`; concise Today's Energy, Indoor Environment, and Ask Local AI strips; unified 2-column (3-column wide) IoT + IR card grid with direct tap, favorite star, `⋮` overflow menu (no inline `Remove` button clutter on IoT cards), `"Add device"` CTA (`devices_add_tv` string copy corrected); subtle hardware diagnostics footer.
- **Add Device (`AddDeviceScreen`):** 2-way `SegmentedToggle` (`Infrared` vs `Wi-Fi / LAN`); Infrared shows offline search, visual 18-category Crayon Sketch grid, Popular Brands filter, alphabetical brand/model list, and Manual IR Lab fallback; Wi-Fi/LAN cleanly groups LAN scan, QR provisioning, Manual IP/Key, and SAF Key import.
- **Guided IR Wizard (`PairDeviceScreen`):** Single `RemoteTopBar`, concise instruction, prominent centered circular Power test trigger (`>= 48dp` target) flanked by `< / >` candidate steppers, inline `ReceiptBanner`, crisp `No / Yes` feedback, progressive name/room save, and compact cancel action.
- **AC Remote (`AcRemoteScreen`):** `RemoteTopBar` + Favorite + `⋮`; tightened hero (`54.sp` tabular temp + Desired label); compact symmetrical keypad (`[Power | Mode]`, `[Speed | Direction | Swing]`, `[ - | Temp | + ]`, `[Timer | Sleep | More]`) fitting in a single compact portrait viewport at 100% font scale while scrolling smoothly at 130%/200% font scale.
- **Smart Plug (`SmartPlugDetailScreen`):** Equal-width 4-tab bar (`Power`, `Timer`, `Electricity`, `Settings`) eliminating right-edge clipping on `360dp`–`412dp` phones, tactile circular Power ring on `Power`, native `SettingsSectionCard` rows on `Settings`.
- **AI Assistant (`AssistantScreen`):** Scrollable conversation body (`Modifier.weight(1f)`) above a pinned, `imePadding()`-aware bottom composer bar (`EN / IN`, Mic button, input field, Send button).
- **Tools & Settings (`ToolsSettingsScreen`):** Native grouped Android preference cards with clean section headers, dividers, dialogs/expandable rows for Tariff/PIN, collapsible receipts, and GPL-3.0 notices.
