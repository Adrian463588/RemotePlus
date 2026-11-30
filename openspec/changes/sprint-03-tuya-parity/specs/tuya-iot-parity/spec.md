## ADDED Requirements

### Requirement: TUYA-PARITY-01 Offline Smart Home Dashboard, Card Customization & Navigation
RemotePlus SHALL expose Tuya-style Smart Home dashboard controls (`Favorites` / `All` / `Unassigned` tabs, room filtering, 5-action `+` menu, customizable cards, honest `Online`/`Offline`/`Connecting`/`Unavailable` badges, local `Indoor Environment` card, and bottom AI shortcut) without ads, subscriptions, AI Notes, or cloud weather APIs.

#### Scenario: Dashboard Add menu presents five local actions without commercial bloat
- **GIVEN** the user opens Home Dashboard
- **WHEN** tapping `+ Add`
- **THEN** a dropdown offers `Add Device`, `Create Automation`, `Create Tap-to-Run`, `Add Card`, and `Scan QR Code` without promotional Plus tiers or ads

#### Scenario: Indoor Environment discloses absence of local sensors cleanly
- **GIVEN** no local temperature/humidity sensor has reported telemetry
- **WHEN** `Indoor Environment` card is visible on Home Dashboard
- **THEN** it displays `"No local sensor paired"` rather than fetching cloud weather or fabricating readings

### Requirement: TUYA-PARITY-02 On-Demand Offline QR Provisioning & Extended Categories
RemotePlus SHALL support `SMART_PUMP`, `IOT_GATEWAY`, and offline QR onboarding with on-demand `CAMERA` permission gating, `LanAddressValidator` enforcement, and manual payload fallback.

#### Scenario: Camera permission stays denied at cold launch and QR parser enforces LAN boundaries
- **GIVEN** fresh cold app launch
- **WHEN** inspected at startup or when an offline QR payload with a public IP (`8.8.8.8`) or Matter payload (`MT:...`) is pasted in `Scan QR Code`
- **THEN** `CAMERA` remains `PERMISSION_DENIED` on cold startup, public IPs are rejected by `LanAddressValidator`, Matter payloads show honest unsupported disclosure, and valid RFC1918 JSON/URI payloads populate local LAN provisioning

### Requirement: TUYA-PARITY-03 Smart Plug 4-Tab Detail, 6 Timers & Operation Monitoring
RemotePlus SHALL provide Smart Plug tabs (`Power`, `Timer`, `Electricity`, `Settings`) with 6 timer modes (`Schedule`, `Countdown`, `Circulate`, `Random`, `Inching`, `Astronomical` via offline NOAA `SolarCalculator`), `< Prev / Next >` period navigation + `Operation Monitoring` (`W/A/V/kWh/PF`, min/max/avg, duration, trend line, fault code), Child Lock history/controls, and verified local Clear Power Data.

#### Scenario: Clear Power Data deletes Room history cleanly without claiming hardware flash reset
- **GIVEN** a smart plug with recorded local `EnergySample` rows and no `ENERGY_CLEAR_HARDWARE` capability
- **WHEN** the user confirms Clear Power Data in `Settings`
- **THEN** Room deletes local samples/aggregates, verifies `countForDevice == 0`, and discloses clearly that only hardware-supported models reset onboard flash counters

### Requirement: TUYA-PARITY-04 Smart Automation Templates, IF/Conditions/THEN Builder & AI Tools
RemotePlus SHALL provide Recommended Templates, structured `IF Trigger -> Conditions (ALL AND / ANY OR) -> THEN Actions` automation building with loop/conflict detection, and AI tool parity (`get_schedules`, `set_relay_status`, `set_light_mode`, confirmed `clear_energy_data`, `SMART_PUMP` confirmation).

#### Scenario: Conflicting automation rules warn inline and high-risk pumps require confirmation
- **GIVEN** an existing `18:00` `POWER_ON` rule on a target or a `SMART_PUMP` turn-on request via AI/UI
- **WHEN** a user creates a conflicting `18:00` `POWER_OFF` rule on the same target or AI attempts `POWER_ON` on `SMART_PUMP` without `confirm_risk = true`
- **THEN** conflict detection emits a clear warning and AI/UI enforces explicit high-risk confirmation before actuation
