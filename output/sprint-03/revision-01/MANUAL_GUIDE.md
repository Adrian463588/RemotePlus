# RemotePlus User Guide — Universal IR + Offline Smart Home (Sprint 03 Rev 01)

## 1. Infrared Remote & Manual IR Lab
- **Pair Catalog Remotes:** Tap **+ Add -> Infrared**, search across the 15 supported IR categories (AC, TV, Fan, STB, Projector, DVD, Audio, Camera, Lighting, Air Purifier, Heater, etc.), press **Test Power**, and confirm your device reacted before saving.
- **Manual IR Lab:** Access from **Settings -> Open Manual IR Lab** or at the bottom of **Add Device -> Infrared**.
  - **Easy Mode:** Guided testing capped at 20 tests/session (1s cooldown) — tap **It worked!** when your appliance responds to save a custom remote.
  - **Advanced Mode:** Configure carrier frequency strictly within your phone's reported hardware intervals, pick protocol (`NEC`, `NECext`, `Samsung32`, `Sony SIRC`, `RC5`, `RC6`, `JVC`, `Raw`), inspect the waveform preview, and export/import JSON backups via Android SAF.
  - *Note:* Android APIs cannot measure or tune LED optical wavelength (`940 nm`); external USB IR learning requires a verified compatible USB receiver.

## 2. Local Smart Home (Tuya LAN, MQTT, Home Assistant)
- **Zero Cloud Account Required:** All communication stays inside your local Wi-Fi subnet (`192.168.x.x`, `10.x.x.x`, `172.16–31.x.x`). Public internet IPs are blocked.
- **Wi-Fi / LAN Discovery:** Tap **+ Add -> Wi-Fi / LAN -> Scan Local Network** to discover Tuya UDP beacons (`6666/6667`), mDNS/NSD, or SSDP devices, then tap **Configure** and supply your authorized `localKey`.
- **Import Keys via SAF:** Under **+ Add -> Import Keys (SAF)**, pick a local JSON file (`[{"deviceId":"...","localKey":"...","ip":"192.168.1.50","version":"3.4","name":"Pompa"}]`). Keys are stored AES-256-GCM encrypted in Android Keystore and never saved as plaintext in Room SQLite.

## 3. Room Device Groups (e.g., Multiple Bulbs in Living Room)
- From **Home -> Groups & Quick Scenes -> + Group**, enter a group name (such as `Lampu Ruang Tengah`), choose a room, and check all bulbs/devices in that space.
- Open any group chip to adjust master ON/OFF or Brightness together, or tap **Schedule Group** to automate **ON at 18:00** and **OFF at 06:00** daily.

## 4. Energy Monitoring & Electricity Cost Estimation
- Open the **Energy** tab or tap any metering Smart Plug (`iot_plug`):
  - Displays live Watt (`W`), Voltage (`V`), Current (`mA`), and Cumulative `kWh` (non-metering plugs show `—` honestly).
  - Switch between **Day / Week / Month / Year** bar charts.
  - Configure your Indonesian PLN or custom rate in **Settings -> Smart Home & Energy Tariff** (default `1444.70 IDR/kWh`).
  - Tap **Export CSV** on the Energy dashboard or Plug screen to save timezone-stamped telemetry locally via SAF.

## 5. Child Lock, Anti Rapid-Tap & Electrical Safety Notes
- **App Child Lock (Biometric / PIN):** Enable in any Smart Plug (`SmartPlugDetail`) and configure your 4–12 digit PIN or Biometric unlock in **Settings -> Child Lock Security**. Locked plugs cannot be switched or unlocked via UI, Scenes, or AI chat without local Biometric/PIN verification.
- **Physical Child Lock (DP 41):** Disables hardware buttons on compatible Tuya plugs.
- **Anti Rapid-Tap Cooldown:** Prevents accidental double-switching by enforcing a per-plug cooldown (`0–60s`).
- **Overcharge & Overload Protection:** Configure Overcharge Cutoff (default `< 3W for 40m -> OFF`) and Power Overload cutoff thresholds on metering plugs. *Safety disclaimer: Software alerts/cutoff supplement convenience and do NOT replace certified hardware breakers or surge protectors.*

## 6. Offline Gemma 4 E2B IT Assistant & Voice Control (`ID / EN`)
- Import an externally downloaded `gemma-4-E2B-it-litert-lm` `.litertlm` bundle from **AI** or **Settings** (`Select .litertlm file`).
- Speak or type naturally in Indonesian or English (e.g., *"Matikan smart plug pompa"*, *"Atur brightness Lampu Ruang Tengah ke 70%"*, *"Berapa daya pompa sekarang?"*, *"Buat jadwal pompa mati jam 23:00"*).
- Persistent schedules proposed by AI always require an explicit **Approve** tap in chat before becoming active.
