# RemotePlus — PRD Sprint 03

Status: proposed | Author: Adrian Syah Abidin | Output: `output/sprint-03/`

## Objective
Combine existing IR and Manual IR Lab with an offline-first, multi-brand smart home controller inspired by Tuya Smart Life, Xiaomi Home, eWeLink, Tapo/Kasa and Home Assistant. Keep Kotlin/Compose, Rust IR core, modular Clean MVVM, local Gemma 4 E2B IT and bilingual STT. No mandatory cloud, account, subscription, new server or duplicate project. Offline means internet unavailable while local Wi-Fi remains available; initial vendor provisioning/credentials may require external online setup. Do not promise all devices work.

## Requirements and priorities
| ID | Priority | Requirement and acceptance |
|---|---|---|
| S03-01 | P0 | Extend shared dispatcher with typed transport and capability contracts; existing IR, Manual IR Lab, favorites and AI remain functional. |
| S03-02 | P0 | User-initiated LAN discovery via NSD/mDNS, SSDP and relevant Tuya UDP; bounded timeout/cancel, manual IP fallback, deduplication by stable identity; no uncontrolled scans. |
| S03-03 | P0 | Tuya LAN: authorized device ID/local key, protocol detection or explicit selection, authenticated local session, profile-specific DPS mapping. Verify supported versions against fixtures and real models; no cloud calls in app. |
| S03-04 | P0 | Smart plug: relay control/readback, actual W/V/A and cumulative kWh where supported, device-native schedule, countdown, child lock, relay restore and LED if supported. |
| S03-05 | P0 | Bulb (brightness/color/CT), AC (mode/temp/fan), TV (navigation/volume/input), switch, fan: implement capability-based controls for verified profiles, preserve IR fallback only when explicitly configured. |
| S03-06 | P0 | Home/room/group/favorite CRUD, device detail, online/offline/stale state, last seen, rename/remove; no fake status. |
| S03-07 | P0 | Energy dashboard: current power, voltage, current, daily/weekly/monthly/yearly kWh, cost with user tariff, peak, history, CSV SAF export. |
| S03-08 | P0 | Scenes, schedule/repeat, countdown, auto-off, rule enable/disable, history; native schedule preferred, local gateway optional, Android best effort. |
| S03-09 | P0 | Separate physical child lock, authenticated app lock, anti rapid-tap and idempotent dispatch; enforce across UI, AI, widgets, macros and automations. |
| S03-10 | P0 | Local Gemma and bilingual STT use same dispatcher for IR/IoT, read telemetry and propose automation; explicit approval for durable automation and unlock; no arbitrary network/tool access. |
| S03-11 | P1 | Tapo/Kasa, Xiaomi miIO/MIoT, eWeLink/Sonoff and TV vendor protocols: independent adapters, only advertise tested model/firmware combinations. |
| S03-12 | P1 | Matter local commissioning/controller, MQTT via existing broker, compatible BLE GATT and RF gateway; no mandatory additional infrastructure. Thread needs compatible border router; RF needs external hardware. |
| S03-13 | P1 | Sensor-driven conditions, energy threshold alerts, away mode, multi-device sequences, optional Home Assistant local integration. |
| S03-14 | P0 | Native permissions, Keystore-backed credential encryption, network isolation, R8 release regression, actual POCO X7 Pro ADB testing, manual guide and compatibility evidence. |

## Architecture
Extend existing `core/remote` dispatcher rather than replace it. Add `core/iot` packages only as needed: discovery, tuya, lan, matter, mqtt, ble, rf. Add `feature/energy` and `feature/automation` if warranted; reuse devices, remote, assistant, settings, design system. Kotlin owns networking/orchestration/lifecycle/Room; Rust stays IR codec and optional proven pure protocol computation, not duplicated Kotlin/Rust networking. Keep one writer per shared contract.

```mermaid
flowchart TD
 UI[Compose UI] --> D[Universal dispatcher]
 AI[Gemma local + STT] --> D
 AU[Automation engine] --> D
 D --> P[Policy, lock, capabilities, dedupe]
 P --> IR[Existing IR adapter]
 P --> LAN[Tuya and LAN adapters]
 P --> OT[Optional Matter MQTT BLE RF]
 LAN --> S[State and telemetry repository]
 OT --> S
 S --> DB[(Room)]
 DB --> UI
```
Transport contract: discover, authenticate, capabilities, readState, execute, observe, disconnect. Commands carry requestId, deviceId, action, typed parameters, source and deadline. Results: CONFIRMED (readback), ACKNOWLEDGED (not necessarily physical state), SENT_UNVERIFIED (IR), UNSUPPORTED, LOCKED, OFFLINE, TIMEOUT, UNKNOWN_OUTCOME, FAILED. Serialize relay operations per device, bounded queue, no automatic retry of uncertain writes. Reconnect/backoff only for safe reads/session recovery. Never silently switch transports for uncertain commands.

## Data and energy
Room migration preserves old device records. Proposed entities: Home, Room, Device, TransportConfig (credential reference only), Capability, DeviceState, EnergySample, EnergyAggregate, AutomationRule, Trigger, Condition, Action, ExecutionLog, Scene/SceneAction. Existing IR profiles remain. Store timestamps UTC and aggregate with explicit timezone; unique source/sample identity, counter reset/rollover handling, bounded retention/downsampling. Do not store secret keys in Room plaintext or exports.

Use measured cumulative energy preferentially; normalize DPS scale per verified model. If only active power exists, estimated kWh = sum((P_i+P_next)/2 * deltaSeconds)/3,600,000. Do not integrate across excessive gaps; mark incomplete coverage, stale samples, and estimated values. Avoid double-counting parent meter/submeters. W is instantaneous power; kWh is energy; cost = kWh × user-entered tariff (not a utility bill). Provide local graph and CSV export, no fake values. Suggested foreground polling 5–15s if supported and safe; background best effort, no always-running polling guarantee.

## Automation and lock
Schedule once/repeat, countdown, auto-off, manual scene; optional sensor/power triggers with hysteresis, cooldown, loop prevention and bounded actions. Prefer device-native schedule, then configured existing local gateway, then AlarmManager/WorkManager as appropriate. Exact alarm special access only if justified and permitted; WorkManager periodic minimum 15 minutes; phone off/force-stop/outside LAN may miss app schedules. Persist rules, timezone, missed-run policy (skip stale ON by default), execution ID and logs; reconcile after reboot/time change. Show execution owner and last run. IR automation needs line of sight and cannot confirm state. Do not silently execute risky loads.

Physical child lock is vendor capability, app lock uses PIN/biometric, anti rapid-tap is separate; no claim app lock disables physical button or other apps. App lock blocks state-changing actions by default across all sources, including preexisting scenes; explicitly configured exceptions must be visible, authenticated and tested. Read-only energy access allowed. Relay cooldown per profile, safe default, no blocking UI thread. Power threshold alerts/auto-off are best-effort and not replacement for hardware safety. No unverified relay command for heaters/high-risk loads.

## UI / UX
Maintain Modern Minimalist Hand-Drawn & Crayon Sketch UI, accessibility and ID/EN. Home, Add Device (IR/Manual IR Lab/LAN/manual/Matter if supported), Discovery, Pairing, Device Detail, Smart Plug/Energy, bulb/AC/TV capability controls, Energy dashboard, Automation list/editor/history, Scene editor, Home/Room management, AI Assistant, Settings/Model/Permissions/Backup/Help. All applicable screens: loading, empty, stale, denied, timeout, error, unsupported and recovery. Use actual Android permission dialogs and SAF; no startup permission dump or automatic settings redirect. INTERNET manifest permission; local network and nearby permissions per OS/target SDK; exact alarm special access is system settings, not fake popup.

## Security
Authorized devices only; no credentials guessing, bypassing vendor authentication, TLS trust-all, arbitrary endpoint tool calls, or cloud fallback. Encrypt local credentials with Android Keystore-backed keys; exclude from backup/logs/screenshots. Validate discovery packets, DPS schemas, size/time bounds and peer identity. Plaintext legacy protocols explicitly documented, not globally enable cleartext. No public inbound server or router port forwarding. Keep R8/resource shrinking and specific JNI/LiteRT rules, signed release, secret/dependency/license audit and SBOM. Preserve noncommercial project license and third-party notices.

## Verification and release gates
Primary POCO X7 Pro (official specs include IR blaster); POCO F7 Pro optional. Use `adb devices -l`, `adb shell getprop ro.product.model`, `adb shell pm list features`, existing Gradle wrapper and package ID; install debug and signed minified release only with authorization and preserve existing data. Actual compatible smart plug with metering plus bulb/AC/TV where available; phone alone cannot prove IoT compatibility. Compare physical relay and telemetry with trusted device reference; use safe test load. Disable WAN on test router while keeping Wi-Fi, or airplane mode with Wi-Fi restored; confirm no cloud dependency. Unit tests: codecs, DPS scale, energy integration (100W × 1h = 0.1kWh), gaps/reset/timezone, scheduler, lock, dedupe, AI schema. Integration: fake local servers/protocol fixtures, Room migrations, JNI, denial/disconnect/reconnect, timeout. E2E: discover → authenticate → save → control/readback → telemetry → schedule → lock → AI text/voice → reboot/offline; IR and Manual IR Lab regression. Test app force-stop and screen off; report limitations, no fabricated results. Capture actual screenshots and redacted logs. P1 unsupported hardware explicitly BLOCKED or DEFERRED; no production-ready claim with failed P0.

## Output
`output/sprint-03/summary.md`, `checklist.md`, `test-results.md`, `device-compatibility.md`, `screen-coverage.md`, `MANUAL_GUIDE.md`, `evidence/` only as needed. Revisions inside `revision-NN/`. Update canonical OpenSpec/architecture/design/README where relevant, no parallel spec trees or duplicate projects. Manual guide covers provisioning caveats, local credentials, LAN, energy, schedules, locks, AI, IR, permission, backup and troubleshooting. Update GitHub release APK links only after verified publication and authorization.

## Definition of Done
- [ ] P0 requirements mapped to actual evidence; P1 statuses explicit.
- [ ] Real local pairing/control and capability/readback verified.
- [ ] Energy data, units, aggregation, gaps and export verified.
- [ ] Schedule, scenes, cancellation, missed runs and lock policies verified.
- [ ] Local Gemma/STT and IR regression verified.
- [ ] Native permissions and offline WAN-blocked operation verified.
- [ ] Unit/integration/ADB E2E and signed R8 release tests recorded.
- [ ] Security/license audit, screenshots, README and manual guide updated.
- [ ] Clean output and Git diff reviewed; no false PASS.

## References
- https://github.com/jasonacox/tinytuya/blob/master/PROTOCOL.md
- https://github.com/make-all/tuya-local
- https://github.com/python-kasa/python-kasa
- https://github.com/AlexxIT/SonoffLAN
- https://github.com/rytilahti/python-miio
- https://github.com/project-chip/connectedhomeip
- https://github.com/tronikos/androidtvremote2
- https://github.com/hivemq/hivemq-mqtt-client
- https://github.com/1technophile/OpenMQTTGateway
- https://www.home-assistant.io/docs/energy/faq/
- https://www.home-assistant.io/integrations/utility_meter/
- https://developer.android.com/develop/background-work/services/alarms
- https://developer.android.com/privacy-and-security/local-network-permission
- https://www.mi.co.id/id/product/poco-x7-pro/specs/
