# RemotePlus Sprint 04 — UI/UX Redesign, Anti-AI Slop & Full Parity Regression Summary

**Date:** 2026-11-30  
**Target Version:** `0.4.0` (`versionCode = 4`)  
**Canonical Specs:** `openspec/changes/sprint-04-ui-redesign/` (`PRD_SPRINT_04.md`, `PROMPT_SPRINT_04.md`, `design.md`, `AGENTS.md`)  
**Primary Physical Test Device:** POCO X7 Pro (`QSWSEMRKNFZ9LJRC`, model `2412DPC0AG`, Android `16`, `1220×2712`, `arm64-v8a`, hardware IR ready)

---

## 1. Executive Summary

Sprint 04 unified RemotePlus under a cohesive **Modern Minimalist Hand-Drawn & Crayon Sketch + Material 3** design system without sacrificing any Sprint 01–03 functionality across **Mi Remote 18-category IR parity**, **9 clean-room Rust A/C engines**, **Manual IR Lab & Calibration**, **Tuya Smart Life 4-tab Plug / Solar Timer / Energy / Automation parity**, **Android Keystore AES-GCM credential vault**, or **Gemma 4 E2B IT + bilingual ID/EN STT architecture**.

### Real UX & Functional Defects Resolved During Physical Testing
1. **Eliminated double window-inset void & status-bar IME pan:**
   - Added `.consumeWindowInsets(scaffoldPadding)` in `MainActivity.kt`.
   - Added `android:windowSoftInputMode="adjustResize"` in `app/src/main/AndroidManifest.xml` and switched all `.imePadding()` screens from `WindowInsets.safeDrawing` to `WindowInsets.systemBars`, fixing status-bar text overlap and double IME spacing verified in [12-ai-ime-dark.png](evidence/after/12-ai-ime-dark.png).
2. **Fixed M3 `Surface(.clickable)` pointer-swallowing across cards & segmented tabs:**
   - Replaced non-interactive `Surface(.clickable)` with interactive `Surface(onClick = ...)` and selectable `Surface(selected = ..., onClick = ...)` across `DevicesHomeScreen`, `EnergyDashboardScreen`, `SmartHubScreen`, `AcRemoteScreen`, `RemoteComponents` (`SegmentedToggle`), and `SmartPlugDetailScreen` 4-tab bar.
3. **Eliminated Smart Plug tab-switching lag:**
   - Refactored `SmartPlugDetailViewModel` to compute `PlugEnergySnapshot` independently of synchronous `selectedTab` / `electricitySubTab` updates so tab switches respond immediately without awaiting 4 `suspend` Room queries.
4. **Pinned navigation chrome & single-viewport AC remote:**
   - Pinned `RemoteTopBar` outside `verticalScroll` across secondary screens (`AddDeviceScreen`, `PairDeviceScreen`, `ManualIrLabScreen`, `AcRemoteScreen`, `TvRemoteScreen`, `SmartBulbRemoteScreen`, `DeviceGroupDetailScreen`, `SmartPlugDetailScreen`, `AutomationEditorScreen`, `SceneEditorScreen`).
   - Redesigned `AcRemoteScreen` into a compact single-viewport portrait control deck verified on `1220×2712` (`Sprint04UiRedesignAndroidTest`).
5. **Cleaned Home dashboard & Settings hierarchy:**
   - Updated Home CTA copy from misleading `"Add TV device"` to `"Add device"` / `"Tambah perangkat"`.
   - Moved Home IoT card `"Remove"` actions into card `⋮` `"More actions"` menus, compacted summary cards, added tabular numerals (`tnum`), and reorganized `ToolsSettingsScreen` into `SettingsSectionCard` + `SettingsRow` sections with collapsible Command History.

---

## 2. Cold Launch Benchmark (Debug APK on POCO X7 Pro)

| Run | Before Sprint 04 (`TotalTime`) | After Final Fix (`TotalTime`) |
| --- | :---: | :---: |
| Cold Run 1 | `1216 ms` | `1167 ms` |
| Cold Run 2 | `1101 ms` | `1116 ms` |
| Cold Run 3 | `1054 ms` | `1112 ms` |
| **Median** | **`1101 ms`** | **`1116 ms`** |

- Note: Release APK (`app-release-unsigned.apk`, `55,659,700` bytes) compiles cleanly with R8 minification & resource shrinking and passes `zipalign -c -P 16 4` + `16384` ELF alignment. Direct release install onto `QSWSEMRKNFZ9LJRC` is `NOT RUN` separately in Sprint 04 without repository signing keys (`ANDROID_KEYSTORE_*` not configured); `.github/workflows/release.yml` packages unsigned GitHub pre-releases cleanly.

---

## 3. Phased Priority Boundaries (Realistic Feature Parity)

- **P0 (Delivered & Verified Offline / On-Device):** Single-inset shell, IME resize fix, pinned `RemoteTopBar`, single-viewport AC remote, 4-tab Smart Plug unclipped bar, interactive `Surface(onClick)` cards, 18 IR categories + 48 CC0 Flipper-IRDB assets + 14 AC profiles (9 Rust stateful encoders), Manual IR Lab (`30–56 kHz` Android API truth), Local Smart Home CRUD + Keystore AES-GCM + Room `v5` migrations (`7/7`), offline Solar calculator & Energy engine, and DevSecOps CI/GitHub Pre-Release workflow (`GPL-3.0-or-later`).
- **P1 / Hardware-Gated (`BLOCKED` Without External Targets):** Optical IR actuation of physical external AC/TV appliances (`SENT_UNVERIFIED` by Android `ConsumerIrManager` API design), external USB IR receiver learning (blocked unless verified USB IR hardware attached), live Tuya port-6668 LAN plug/bulb actuation (zero physical Tuya plugs on test subnet), and on-device `.litertlm` token generation (external ~1.5–2.5 GB model weights not bundled).
- **Out of Scope (`N/A`):** Xiaomi/Tuya cloud login, proprietary Mi Remote IR scraping, Google Play Store upload, Play Billing, or telemetry SDKs.
