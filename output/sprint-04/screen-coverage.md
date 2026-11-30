# RemotePlus Sprint 04 — Screen Coverage & Visual Audit (`POCO X7 Pro`)

All screenshots below were captured directly on physical **POCO X7 Pro (`QSWSEMRKNFZ9LJRC`, `1220×2712`, Android `16`)** and visually inspected via `read_file`.

---

## 1. Before Baseline Matrix (`output/sprint-04/evidence/before/`)

| File | Screen / State | Captured Issue / Observation |
| :--- | :--- | :--- |
| [01-home-dark.png](evidence/before/01-home-dark.png) | Home Dashboard (Before) | Misleading `"Add TV device"` button, large padding/typography, inline clutter |
| [02-energy-dark.png](evidence/before/02-energy-dark.png) | Capture landed on Home before `uiautomator` coordinate targeting | Preserved baseline capture |
| [03-smart-dark.png](evidence/before/03-smart-dark.png) | Smart Automation (Before) | Unbounded vertical whitespace & unpolished border contrast |
| [04-ai-dark.png](evidence/before/04-ai-dark.png) | AI Assistant (Before) | Composer stacked inside scrolling column instead of pinned bottom dock |
| [05-settings-dark.png](evidence/before/05-settings-dark.png) | Tools & Settings (Before) | 8 uniform boxes with loose vertical rhythm |
| [06-add-device-dark.png](evidence/before/06-add-device-dark.png) | Capture landed on Home before `uiautomator` coordinate targeting | Preserved baseline capture |
| [07-ir-lab-dark.png](evidence/before/07-ir-lab-dark.png) | Manual IR Lab (Before) | Unpinned header scrolled off-screen; dense chip stacking |

---

## 2. After Redesign Matrix (`output/sprint-04/evidence/after/`) — 19 Verified Captures

| # | Screenshot | Mode / Scale / Locale | Visual Audit Outcome |
| :---: | :--- | :--- | :--- |
| 01 | [01-home-dark.png](evidence/after/01-home-dark.png) | Dark · `1.0x` · EN | **PASS** — Zero double-inset top gap, compact Energy/Env/AI cards, `"Add device"` CTA, crisp 5-tab bar with hairline divider |
| 02 | [02-add-categories-dark.png](evidence/after/02-add-categories-dark.png) | Dark · `1.0x` · EN | **PASS** — Pinned `RemoteTopBar`, crisp `Infrared \| Wi-Fi / LAN` `SegmentedToggle`, 2-column Crayon Sketch category grid |
| 03 | [03-add-brands-dark.png](evidence/after/03-add-brands-dark.png) | Dark · `1.0x` · EN | **PASS** — Popular Brands strip, brand filter chips, model protocol range cards (`LG · Split AC Standard`) |
| 04 | [04-pair-wizard-dark.png](evidence/after/04-pair-wizard-dark.png) | Dark · `1.0x` · EN | **PASS** — Pinned `Pair Air Conditioner` header, `< (108dp Test Power) >` circular stepper, `Previous / Try next profile`, `Cancel pairing` |
| 05 | [05-ir-lab-dark.png](evidence/after/05-ir-lab-dark.png) | Dark · `1.0x` · EN | **PASS** — Pinned `Manual IR Lab` bar, honest `30–56 kHz` & wavelength notice, `Easy \| Advanced` toggle, 18 category chips |
| 06 | [06-ac-remote-dark.png](evidence/after/06-ac-remote-dark.png) | Dark · `1.0x` · EN | **PASS** — Single-viewport Mi Remote layout (`24°C` hero, Power/Mode, Speed/Direction/Swing, `- Temp +`, Timer/Sleep/More, Ask AI) |
| 07 | [07-tv-remote-dark.png](evidence/after/07-tv-remote-dark.png) | Dark · `1.0x` · EN | **PASS** — Pinned `RemoteTopBar`, Power/Input/Mute, twin Vol/Ch rockers, framed D-pad/OK/Home/Exit/Settings |
| 08 | [08-smart-plug-4tabs-dark.png](evidence/after/08-smart-plug-4tabs-dark.png) | Dark · `1.0x` · EN | **PASS** — Pinned `TestPlug` header, equal-width 4-tab bar (`Power \| Timer \| Electricity \| Settings`) unclipped, `108dp` circular `Turn ON` button |
| 09 | [09-energy-dark.png](evidence/after/09-energy-dark.png) | Dark · `1.0x` · EN | **PASS** — 4-way `Day \| Week \| Month \| Year` toggle, `< Prev / Next >`, tabular `0.000 kWh` card, honest empty chart state |
| 10 | [10-smart-hub-dark.png](evidence/after/10-smart-hub-dark.png) | Dark · `1.0x` · EN | **PASS** — Exact alarm disclosure, `+ Automation \| + Tap-to-Run`, 4 Recommended Local Templates with right-aligned `Use` CTA |
| 11 | [11-ai-composer-dark.png](evidence/after/11-ai-composer-dark.png) | Dark · `1.0x` · EN | **PASS** — Compact Crayon Robot header, honest SAF `.litertlm` prompt, pinned `EN/IN + Mic + Input + Send` bottom composer |
| 12 | [12-ai-ime-dark.png](evidence/after/12-ai-ime-dark.png) | Dark · `1.0x` · EN · Gboard Open | **PASS (Re-verified after Fix B)** — Top bar stays below `16:59` status bar; composer sits flush directly above Gboard with zero black gap |
| 13 | [13-settings-grouped-dark.png](evidence/after/13-settings-grouped-dark.png) | Dark · `1.0x` · EN | **PASS** — Native `SettingsSectionCard` + `SettingsRow` grouping with clean hairline dividers |
| 14 | [14-home-light.png](evidence/after/14-home-light.png) | **Paper Light** · `1.0x` · EN | **PASS** — Warm paper `#FAF7EF` / sage `#285C46` palette, populated IoT `TestPlug` card with clean `⋮` overflow (zero inline `Remove`) |
| 15 | [15-ac-remote-light.png](evidence/after/15-ac-remote-light.png) | **Paper Light** · `1.0x` · EN | **PASS** — High-contrast ink & sage highlights on Light AC Remote |
| 16 | [16-settings-light.png](evidence/after/16-settings-light.png) | **Paper Light** · `1.0x` · EN | **PASS** — Crisp grouped Settings cards and inputs in Light theme |
| 17 | [17-home-font-200.png](evidence/after/17-home-font-200.png) | Dark · **`2.0x` Font** · EN | **PASS** — `Saved devices` cards (`Continental Edison TV`, `LG AC`), `Add device`, and Hardware IR list wrap cleanly with zero overlap/clipping |
| 18 | [18-home-indonesian.png](evidence/after/18-home-indonesian.png) | Dark · `1.0x` · **`Bahasa Indonesia`** | **PASS** — Localized headings (`Perangkat tersimpan`, `Tambah perangkat`, `Pemancar IR terdeteksi`, `Perangkat keras IR`) cleanly rendered |
| 19 | [19-ac-landscape.png](evidence/after/19-ac-landscape.png) | Paper Light · `1.0x` · **Landscape** | **PASS** — Centered `600.dp` max-width AC Remote adapts cleanly in landscape orientation without clipping |
