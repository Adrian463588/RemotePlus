# RemotePlus — Sprint 04 Continuation User & Operator Guide

## 1. Manual IR Lab & Signal Sequences
Open **Settings → Open Manual IR Lab** (or **+ Add → Infrared → Open Manual IR Lab**):
- **Global IR Code Discovery Search:** Enter any brand, category, or protocol keyword (`Samsung`, `LG`, `NEC`, `Coolix`) and press Search. Tap any result to load its timing/protocol directly into the waveform tester or append it to a Sequence.
- **Easy Mode (4-Step Guided Discovery):**
  1. Choose device category & signal mode (`Step 1 of 4`).
  2. Point your phone's top IR blaster at the appliance, review the live **`kHz` Waveform Preview**, and tap **Send Test Signal** (`Step 2 of 4`). Use **Prev**, **Retry**, **Skip**, **Pause**, or **Stop** to step candidates safely.
  3. Confirm **Yes, it works** and test secondary controls (`Volume` / `Mute` / `Mode`) in `Step 3 of 4`.
  4. Save as a named `CustomProfile` in `Step 4 of 4`.
- **Advanced Mode & SAF Import/Export:** Fine-tune disjoint-validated carrier frequencies (`kHz`), toggle protocols (`NEC`, `Samsung32`, `Sony SIRC`, `Kaseikyo`, `RC5`, `RC6`, `JVC`, `Raw`), inspect the µs pulse waveform, or import/export `.json` IR specs via Android SAF.
- **Sequence Tab (Macro Tester):** Tap **+ Current Signal** or add **Delay (`50..10000 ms`)** steps, reorder or remove steps, then tap **Run Sequence**, **Step**, or **Stop**. Session dispatch history updates in real time.
- **Honest Hardware Note:** Android `ConsumerIrManager` only transmits IR signals; `Optical wavelength` cannot be read/tuned via Android APIs, and IR receiving remains disabled unless an external USB/BLE/LAN receiver is connected.

## 2. Custom IR Remote Layout Editor
On any **Custom IR Remote** saved to Home:
- Open the remote toolbar editor to **Add**, **Rename**, **Move / Reorder**, **Remove**, or **Reset** buttons cleanly, or export the custom button layout as JSON via Android SAF. Bundled Flipper-IRDB remotes stay read-only so factory presets are preserved.

## 3. Local Smart Plug Dashboard, Smart Off & Pairing Guides
- **Pairing Guides (`+ Add → Add Device → Wi-Fi / LAN`):** Selecting `Tuya LAN`, `Local MQTT`, or `Home Assistant LAN` updates the step-by-step **Pairing Guide** card automatically (EZ/AP blink pairing, 2.4 GHz subnet checks, Local Key / Token entry, and explicit disclosure that Matter `MT:` payloads and BLE mesh sensors require a commissioned local bridge).
- **Power Tab Quick Controls (`Pompa Air` / Smart Plug):** Top cards show live **Power (`W`)** and **Today (`kWh`)** side by side (`—` when non-metering or offline), with a **2×2 Quick controls** grid (`Schedule`, `Countdown`, `Child lock`, `Smart Off`) jumping directly to the corresponding tab.
- **Smart Off Startup Grace Period (`Settings → 4. Smart Off & Overload Guard`):**
  - Configure **Threshold (`W`)**, **Obs (`min`)**, and **Grace (`min`, `0..60`)**. During initial motor/pump spin-up inside the Grace window, or whenever plug telemetry is offline/`STALE`, automatic low-load cutoff will not trip.
  - On high-risk pumps (`SMART_PUMP`), Smart Off defaults to **OFF** with an amber safety notice reinforcing that app automation never replaces hardware fuses or circuit breakers.

## 4. Local Agentic AI (`Gemma 4 E2B IT`)
- Import an external `gemma-4-E2B-it-litert-lm` `.litertlm` bundle locally via **Select `.litertlm` file** (zero weights shipped in APK; zero cloud calls).
- **Dynamic Suggested Actions:** Quick suggestion chips automatically adapt to your saved devices (for example, `Check power usage of Pompa Air`).
- **Action Feedback Cards, Disambiguation & Controls:**
  - Executed tools display a structured Crayon card showing device/room, state pill, and honest receipt (`State confirmed` vs `Sent (unverified)` — never raw JSON).
  - Ambiguous targets present clickable **`Name (Room)` chips**; discovery/pairing replies include direct **`Open IR Lab`** or **`Open Add Device`** buttons.
  - Tap **Cancel** mid-generation to halt inference cleanly, or tap the top-bar **Clear session** button to reset the chat without modifying saved devices or automations.
