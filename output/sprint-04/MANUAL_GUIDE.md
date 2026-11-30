# RemotePlus Sprint 04 — User & QA Manual Guide

## 1. Quick Start & 5-Tab Navigation
- **Home:** Switch Homes (`My Smart Home v`), filter `Favorites | All | Unassigned`, inspect `Today's energy`, `Indoor Environment` (shows `"No local sensor paired"` unless a local sensor is paired), or tap **Ask Local AI** / **+ Add**.
- **Energy:** Switch `Day | Week | Month | Year` periods, browse history with `< Prev` / `Next >`, view tabular `kWh` / `W` / IDR cost (`Rp`), tap bars for exact period totals, or export CSV via Android SAF.
- **Smart:** Create Tap-to-Run scenes, apply one of 4 local templates (`Evening Living Room Lights`, `Sunset Porch`, `Overcharge Cutoff`, `Safe Water Pump Timer`), or build `IF Trigger -> Conditions (ALL/ANY) -> THEN Actions` rules.
- **AI:** Import external `gemma-4-E2B-it-litert-lm` `.litertlm` weights via **Select `.litertlm` file** (optional; zero telemetry). Use `EN` / `IN` toggle, microphone push-to-talk (permission requested strictly on tap), or the bottom IME composer.
- **Settings:** Open **Manual IR Lab**, set active Home / IDR electricity tariff, configure App Child Lock PIN / Biometric, switch `Paper` (Light) / `Slate` (Dark) / `System` theme, switch `English` / `Bahasa Indonesia`, inspect collapsible Command History, or view `GPL-3.0-or-later` Third-Party Notices.

---

## 2. Adding & Using Infrared Remotes (Mi Remote Flow)
1. Tap **+ Add → Add Device** (or **Add device** button on Home).
2. Ensure **Infrared** toggle is selected; search offline or pick any of the **18 device categories** (or a chip under **Popular brands**).
3. Select a compatible profile (`e.g. LG · Split AC Standard`).
4. On the guided pairing wizard: point the top IR blaster toward your appliance, tap the circular **Test Power** trigger, confirm **Yes, it worked** within 10 seconds (or cycle profiles via `< / >` and **Try next profile**), test optional additional buttons, name/assign room, and tap **Save device**.
5. **AC Remote (`1`-screen layout):** Desired temperature & mode appear at top with `"Desired · IR state unverified"` reminder; keypad controls (`Power`, `Mode`, `Speed`, `Direction`, `Swing`, `- / Temp / +`, `Timer`, `Sleep`, `··· More`) reflect protocol capabilities honestly (`(N/A)` when unsupported by hardware protocol).
6. **Fallback (`Manual IR Lab`):** Open **Settings → Open Manual IR Lab** to test hardware carrier ranges (`30–56 kHz`), run Easy/Advanced custom protocol bursts, inspect the microsecond waveform graph, or import/export custom JSON profiles via SAF.

---

## 3. Adding & Controlling Local Smart Home IoT Devices
1. Tap **+ Add → Scan QR Code** (or **Wi-Fi / LAN**). Camera permission is requested strictly if you tap **Enable Camera Scanner**; otherwise paste local JSON or `remoteplus://pair?...` URI directly (Matter `MT:` strings and public internet IPs are rejected offline).
2. Tap a saved Smart Plug card on Home to open its 4-tab view (`Power`, `Timer`, `Electricity`, `Settings`), including circular **Turn ON** (protected by explicit confirmation on high-risk loads like `SMART_PUMP` / pumps), 6 timer modes including offline solar **Astronomical**, and Defense-in-Depth **Child Lock** + **Overcharge / Overload** guards.
3. Use `⋮` (**More actions**) on any Home card to **Open details**, **Rename / Room**, **Duplicate**, or **Remove** without cluttered inline card buttons.
