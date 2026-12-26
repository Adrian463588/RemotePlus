# Sprint 09 — Samsung AC Device Compatibility Matrix

| Profile ID | Source | Encoding | Carrier | Power ON/OFF Frame | State Frame | Automated Verification | Physical Bedroom Samsung AC |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `ac-samsung-ar09` | Native Rust `ir-core` (`SAMSUNG_AC`) | Stateful (`IRremoteESP8266` verified) | `38,000 Hz` | 21-byte extended (`349` pulses, `277.43 ms`) | 14-byte (`233` pulses) | PASS (8 golden vectors + bounds + Kotlin triggers + ARM64 JNI + `ConsumerIrManager` transmit on POCO X7 Pro) | **BLOCKED** (awaiting human observation of AC beep/louver/LED) |
| `ac-samsung-ac-ar12k` | Bundled CC0 Flipper-IRDB (`DB93`) | Raw 38 kHz capture | `38,000 Hz` | 21-byte extended (`349` pulses, `POWER`) | 14-byte (`233` pulses) | PASS (decoded bytes match `ac-samsung-ar09` SwingV ON) | **BLOCKED** (awaiting physical test) |
| `ac-samsung-wind-free` | Bundled CC0 Flipper-IRDB | Raw 38 kHz capture | `38,000 Hz` | 21-byte extended (`349` pulses, `POWER` / `Off`) | 14-byte (`233` pulses) | PASS (decoded bytes match `ac-samsung-ar09` Med fan) | **BLOCKED** (awaiting physical test) |

## Physical Testing Steps (POCO X7 Pro → Bedroom Samsung Split AC)

When the POCO X7 Pro (`2412DPC0AG`) is connected via USB/Wireless ADB and positioned within line-of-sight (1–3 m) of the bedroom Samsung AC indoor unit:

1. Verify ADB and IR emitter:
   ```powershell
   adb devices -l
   adb shell getprop ro.product.model
   adb shell pm list features | findstr consumerir
   ```
2. Install the `v0.9.1` APK (preserves existing data):
   ```powershell
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Open **Manual IR Lab → Easy → AC** and test **Samsung AC · Power ON (21B Extended)** once, or pair **Samsung → Digital Inverter / AR-Series (21B Power + 14B State)**.
4. Record physical AC response for each action:
   - Power ON (audible beep, louver opening, LED panel lit)
   - Temperature `−` / `+` (display updates)
   - Mode & Fan speed changes
   - Power OFF (audible beep, louver closes, LED turns off)
   - Repeat on the signed minified R8 release APK
5. If the indoor unit still ignores `ac-samsung-ar09`, `ac-samsung-ac-ar12k`, and `ac-samsung-wind-free`, capture the side-panel indoor unit model nameplate (e.g., `AR09...` / `AS09...` / `AQ09...`) and original remote model code (e.g., `DB93-...` / `DB96-...`) to determine whether it uses a legacy non-extended Samsung protocol requiring an external IR receiver capture.
