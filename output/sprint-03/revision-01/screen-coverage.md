# RemotePlus Screen Coverage & Live POCO X7 Pro Screenshot Evidence

All live screenshots were captured directly from debug build `com.remoteplus` (`versionName = 0.4.0`, `versionCode = 4`) running on physical **POCO X7 Pro (`2412DPC0AG`, Android 16, `arm64-v8a`)**.

## 1. Captured Evidence Gallery (`output/sprint-03/revision-01/evidence/`)

| # | Screen | Screenshot File | Verified Elements Observed |
|---|---|---|---|
| 1 | **Smart Home Dashboard (`Home`)** | [01-home-dashboard.png](evidence/01-home-dashboard.png) | Home selector (`My Smart Home`), `+ Add` action, Today's Energy card (`0.00 kWh`, `0.0 W`, `EnergyHomeSketch`), Saved devices list, `Add TV device`, IR hardware `RemoteSketch`, 5-tab bar (`Home`, `Energy`, `Smart`, `AI`, `Settings`). |
| 2 | **Energy Monitor (`Energy`)** | [02-energy-monitor.png](evidence/02-energy-monitor.png) | Tariff badge (`Rp1445/kWh`), `Day`/`Week`/`Month`/`Year` filter chips, summary card (`0.000 kWh`, `Current Load`, `Peak Load`, `Est. Cost`), honest data-source note, consumption chart container, `Refresh Meters` & `Export CSV` buttons. |
| 3 | **Smart Automation Hub (`Smart`)** | [03-smart-automation.png](evidence/03-smart-automation.png) | `SceneSketch`, honest Exact Alarm fallback disclosure (`15-min WorkManager fallback`), `+ Automation` & `+ Tap-to-Run`, Scenes & Rules sections. |
| 4 | **Local AI Assistant (`AI`)** | [04-ai-assistant.png](evidence/04-ai-assistant.png) | `RobotSketch`, model-absent disclosure (`Gemma 4 E2B IT`, SAF `Select .litertlm file` & Hugging Face card), EN/ID quick prompt chips, language toggle (`EN` / `ID`). |
| 5 | **Tools & Settings (`Settings`)** | [05-tools-settings.png](evidence/05-tools-settings.png) | `Open Manual IR Lab`, `Smart Home & Energy Tariff` (`1444` IDR/kWh + `Grant Exact Alarm Permission`), Child Lock Security (PIN + Biometric switch below fold), Model Manager, SAF Backup, GPL notices. |
| 6 | **Add Device — Wi-Fi / LAN & Manual IoT** | [06-add-device-iot-lan.png](evidence/06-add-device-iot-lan.png) | Connection mode chips (`Infrared`, `Wi-Fi / LAN`, `Manual IP & Key`, `Import Keys (SAF)`), `Scan Local Network` (Tuya UDP `6666/6667`, mDNS/NSD, SSDP), and honest Ecosystem Compatibility Disclosure. |
| 7 | **Manual IR Lab (Physical IR Verified)** | [07-manual-ir-lab.png](evidence/07-manual-ir-lab.png) | Live POCO X7 Pro hardware telemetry: `IR emitter detected` (`30000`–`56000 Hz` discrete ranges), honest optical wavelength notice, `Easy Mode` / `Advanced Mode`, and 15 IR-only category filters (`supportsIrCatalog = true`). |

## 2. Full Navigation Route Map (`MainActivity.kt`)

- Top-level tabs: `devices`, `energy`, `smart`, `assistant`, `settings`
- Secondary & Control routes:
  - `add` (`AddDeviceRoute`: IR catalog + Wi-Fi/LAN discovery + Manual IP/Key + SAF JSON credential import)
  - `pair/{profileId}` (`PairDeviceRoute`: hardware power test confirmation before saving)
  - `ir_lab` (`ManualIrLabRoute`: Easy & Advanced calibration + waveform canvas)
  - `remote/{deviceId}` (`TvRemoteRoute` / `AcRemoteRoute`)
  - `iot_plug/{deviceId}` (`SmartPlugDetailRoute`: telemetry, chart, App/Physical Child Lock, Anti Rapid-Tap, Relay Restore, LED Mode, Overcharge `<3W/40m`, Overload threshold, Countdown, CSV export)
  - `iot_bulb/{deviceId}` (`SmartBulbRemoteRoute`: brightness, color temperature Kelvin, RGB presets, Child Lock guard)
  - `group/{groupId}` (`DeviceGroupDetailRoute`: multi-device / room group control + group scheduling)
  - `automation_edit?id={id}&target={target}` (`AutomationEditorRoute`: Schedule M–S, Countdown, Auto-Off, Circulate, Overcharge, Overload, multi-device + room-group actions)
  - `scene_edit?id={id}` (`SceneEditorRoute`: Tap-to-Run multi-step scene builder)
