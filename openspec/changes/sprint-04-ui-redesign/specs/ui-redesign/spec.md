## ADDED Requirements

### Requirement: S04-01 UI Baseline, Reconciled Spec & Before/After Verification
RemotePlus SHALL maintain canonical OpenSpec requirements (`S04-01`..`S04-16`) reconciling `PRD.md` Section 6 roadmap numbering explicitly, and capture comparable Before/After screenshots on the physical POCO X7 Pro under matching Light/Dark themes and font scale.

#### Scenario: OpenSpec validates strictly and roadmap numbering conflict is documented
- **WHEN** `openspec validate --all --strict` executes
- **THEN** all specifications validate with zero errors and `proposal.md` documents how Sprint 04 UI Redesign succeeds Sprint 03 while preserving historical artifacts

### Requirement: S04-02 Normalized Design System, Single Inset Owner & Reduced-Motion Micro-Interactions
RemotePlus SHALL define compact M3 typography, normalized radii (`10/14/20dp`) and `16.dp` layout spacing, unified deterministic Crayon Sketch vector illustrations, `140–200ms` reduced-motion-aware micro-interactions, and single window-inset consumption across navigation hosts.

#### Scenario: MainActivity consumes Scaffold insets once without empty top void
- **GIVEN** the user opens Home or any secondary screen inside `MainActivity`
- **WHEN** window insets are applied on Android 16 (3-button or gesture navigation)
- **THEN** root `Scaffold` padding is marked consumed so nested screens do not add duplicate status bar or navigation bar voids and headers start compactly near the top bar

#### Scenario: Tactile interactions obey Android reduced-motion accessibility setting
- **GIVEN** `Settings.Global.ANIMATOR_DURATION_SCALE` is `0`
- **WHEN** the user navigates between tabs or presses remote buttons
- **THEN** UI transitions and press animations degrade cleanly to instant updates without blocking input

### Requirement: S04-03..S04-07 Home, Add Device, Guided Pairing & Manual IR Lab Ergonomics
RemotePlus SHALL refine Home (`"Add device"` CTA, 2-column unified IoT/IR cards with overflow menus instead of inline Delete buttons), Add Device (`Infrared` vs `Wi-Fi / LAN` primary split, 18-category Crayon Sketch grid, popular/alphabetical brand filtering, QR/LAN discovery), Guided IR Pairing (centered circular Power test trigger + `< / >` steppers), and clean Easy vs Advanced Manual IR Lab.

#### Scenario: Home renders Add device CTA and hides inline IoT delete clutter
- **GIVEN** Home Dashboard is displayed with saved IR and IoT devices
- **WHEN** inspected at default font scale
- **THEN** the primary CTA reads `"Add device"` (never `"Add TV device"`), IoT cards expose favorite and `⋮` overflow actions instead of inline Delete buttons, and `+ Add` preserves all 5 local actions

#### Scenario: Add Device segments Infrared vs Wi-Fi/LAN cleanly while preserving all 18 categories
- **GIVEN** the user navigates to Add Device
- **WHEN** selecting `Infrared` vs `Wi-Fi / LAN`
- **THEN** `Infrared` renders all 18 `supportsIrCatalog` categories in a visual Crayon Sketch grid with offline brand/model search and Manual IR Lab fallback, while `Wi-Fi / LAN` groups LAN Scan, Scan QR Code, Manual IP & Key, and Import Keys (SAF) without prompting `CAMERA` until tapped

### Requirement: S04-08..S04-13 Ergonomic Remotes, 4-Tab Plug Fit, Pinned AI Composer & Native Settings
RemotePlus SHALL keep primary AC controls in a single compact portrait viewport at default font scale while scrolling at 130%/200%, keep all 4 Smart Plug tabs (`Power`, `Timer`, `Electricity`, `Settings`) unclipped on standard widths, pin the AI chat composer above IME/navigation bars, and group Settings cleanly.

#### Scenario: AC Remote primary controls fit within compact portrait viewport without clipping
- **GIVEN** a paired LG 28-bit AC remote opened on portrait `1220x2712` (or standard `360–412dp` width) at 1.0x font scale
- **WHEN** `AcRemoteScreen` renders
- **THEN** header, desired temperature readout, `Power`, `Mode`, `Speed`, `Direction`, `Swing`, `Temp -/+`, `Timer`, `Sleep`, and `More` are all reachable inside the initial viewport and `More` opens the protocol capability sheet

#### Scenario: Smart Plug 4-tab bar and AI Assistant composer do not clip at viewport edges
- **GIVEN** `SmartPlugDetailScreen` and `AssistantScreen` are rendered on standard mobile widths
- **WHEN** inspecting tab bounds and bottom composer bounds
- **THEN** `Power`, `Timer`, `Electricity`, and `Settings` fit within root width without clipping and the AI composer (`EN / IN`, Mic, text input, Send) remains pinned above the bottom bar and soft keyboard

### Requirement: S04-14..S04-16 Responsive Accessibility, Localization & Clean Documentation
RemotePlus SHALL verify Light/Dark themes, English/Indonesian (`en`/`id`), font scale `1.0`/`1.3`/`2.0`, landscape layouts, TalkBack semantics with `>= 48dp` targets, updated documentation (`design.md`, `README.md`, `output/sprint-04/`), and strictly prohibit unauthorized git push/release or startup permission prompts.

#### Scenario: Accessibility touch targets, large fonts, and permission privacy remain enforced
- **GIVEN** the redesigned app launches cold on a physical Android 16 IR device
- **WHEN** checking runtime permissions, touch target bounds, 200% font scaling, and navigation behavior
- **THEN** `RECORD_AUDIO` and `CAMERA` stay `PERMISSION_DENIED` on cold startup, interactive controls maintain `>= 48dp` touch bounds, and screens scroll cleanly at 200% font scale without overlapping text
