# RemotePlus — Mi Remote, Tuya Smart Life & Sprint 04 Feature Parity Matrix

Status definitions: **PASS** = implemented & verified on code/physical POCO X7 Pro; **PARTIAL** = offline/loopback UI & engine verified while external physical receiver/plug hardware or optional weights remain absent; **BLOCKED** = depends on unattached physical hardware/target not present in test bench; **N/A** = intentionally excluded by local-first privacy & open-source (`GPL-3.0-or-later`) scope.

---

## 1. Infrared & Mi Remote Parity (Priority P0–P1)

| Area | Target Capability | RemotePlus Status | Actual Scope, Code Evidence & Boundary |
| :--- | :--- | :---: | :--- |
| **18 Device Categories** | Mi TV/Box, TV, Set-top Box, AC, Fan, Smart Box, A/V Receiver, DVD/Blu-ray, Projector, Chinese Satellite TV, Camera, Soundbar, Home Theater, HDMI Switch, Lighting, Air Purifier, Water Heater, Custom IR | `PASS` | `DeviceCategory` (`supportsIrCatalog = true`), 48 SHA-256 verified `CC0-1.0` Flipper-IRDB assets + 14 AC entries + custom `CategorySketch` vector art (`MiRemoteParityAndroidTest`). |
| **Multi-Brand Offline Catalog** | LG, Daikin, Midea, Gree, Panasonic, Samsung, Sharp, Sony, Toshiba, Mitsubishi, Philips, Xiaomi, Hisense, TCL, etc. without scraping Xiaomi DB | `PASS` | `UniversalDeviceCatalog` (48 profiles) + `AcProtocol` catalog (14 profiles across 10 brands); unknown devices route cleanly to `Manual IR Lab`. |
| **AC Controls & Checksums** | Power ON/OFF, Temp `-`/`+` & display, Cool/Heat/Dry/Fan/Auto, Fan Auto/Low/Med/High, Airflow Direction, Swing (V/H), Timer, Sleep, Turbo, Eco, Quiet, Display LED, More Sheet | `PASS` | 9 clean-room stateful Rust encoders (`native/ir-core/src/ac_protocols.rs`) + capability-gated `AcRemoteScreen` (`(N/A)` when unsupported); verified via 18 Rust unit tests & `AcRemoteScreen` Android test. |
| **Category Remote Layouts** | Category-appropriate controls (TV D-Pad/NumPad/Vol/Ch, Fan Speed/Oscillation/Timer, Camera Shutter, Projector Keystone/Focus, Lighting, Purifier, Water Heater confirmation) | `PASS` | `TvRemoteScreen` dynamic `TvAction` signal grouping + Water Heater high-risk confirmation dialog + `SENT_UNVERIFIED` receipt (`TvPairingAndRemoteAndroidTest`, `MiRemoteParityAndroidTest`). |
| **Guided Pairing & Saved Grid** | Profile `1 of N` stepping, Power test, 10s user confirm, additional key test, 2-col grid, Favorite star, Rename/Room, Duplicate, Delete | `PASS` | `PairDeviceScreen` + `DevicesHomeScreen` + `RoomDeviceRepository.duplicateDevice`; blocks saving until confirmed (`PairDeviceScreen` UX & test). |
| **IR Engine Reliability** | `ConsumerIrManager`, valid raw pulse timings, bounded queue, debounce/cooldown, offline zero-ANR execution | `PASS` | `IrDispatcher` queue + debounce/cooldown + `NativeBridge` Rust JNI verified on POCO X7 Pro hardware IR ranges (`30–56 kHz`). |
| **Physical External Appliance Reception** | Verify physical LG AC / Sony TV physically toggles when pointed at | `BLOCKED` | External AC/TV appliances not present on automated bench; Android `ConsumerIrManager` is transmit-only (`SENT_UNVERIFIED`). |
| **USB External IR Learning** | Capture signals from unknown physical remotes | `PARTIAL` / `BLOCKED` | Honest `UsbManager` capability gate + SAF JSON custom import/export implemented in `ManualIrLabScreen`; live USB capture blocked unless supported USB IR hardware attached. |

---

## 2. Smart Home, Tuya & Energy Parity (Sprint 03 Rev 03 Baseline Retested)

| Area | Target Capability | RemotePlus Status | Actual Scope, Code Evidence & Boundary |
| :--- | :--- | :---: | :--- |
| **Smart Home Dashboard** | Multi-Home switcher, Room tabs + `Favorites \| All \| Unassigned`, 5-item `+ Add` menu, `Add Card` toggle, honest `Indoor Environment`, `Ask Local AI`, overflow `⋮` | `PASS` | `DevicesHomeScreen` + `TuyaParityAndroidTest`; interactive `Surface(onClick)` verified on physical touch. |
| **4-Tab Smart Plug Control** | Unclipped `Power \| Timer \| Electricity \| Settings` tabs, 6 timer modes (`Countdown`, `Schedule`, `Circulate`, `Random`, `Inching`, `Astronomical` NOAA), `< Prev / Next >` charts, PF/DP 26 telemetry, Child Lock/Relay/LED/Overcharge/Overload | `PASS` | `SmartPlugDetailScreen` + `SmartPlugDetailViewModel` synchronous tab fix + `EnergyEngine` (`TuyaParityAndroidTest`, `Sprint04UiRedesignAndroidTest`). |
| **Automation & Groups** | Multi-bulb Room Groups, Tap-to-Run Scenes, 4 Recommended Local Templates, `IF -> Conditions -> THEN` builder, conflict advisories, App Child Lock PIN/Biometric | `PASS` | `SmartHubScreen`, `AutomationEditorScreen`, `SceneEditorScreen`, `DeviceGroupDetailScreen`, Keystore AES-GCM (`1/1` connected test). |
| **Live Physical Tuya Port-6668 Hardware** | Toggle physical Tuya Smart Plug / Bulb over local Wi-Fi | `BLOCKED` | Codecs (`55AA` / `CRC32`) and loopback dispatcher pass; zero live Tuya port-6668 plugs present on test subnet. |
| **On-Device AI (`.litertlm`) & Voice** | Gemma 4 E2B IT tool calling across IR + IoT + bilingual ID/EN STT | `PARTIAL` / `BLOCKED` | `RemoteToolExecutor`, SAF import disclosure, and pinned IME composer verified; actual `.litertlm` token inference blocked without external weights. |
| **Cloud Relays / Proprietary Accounts** | Xiaomi Account / Tuya Cloud / Play Billing / Store | `N/A` | Excluded by offline-first zero-telemetry `GPL-3.0-or-later` architecture. |
