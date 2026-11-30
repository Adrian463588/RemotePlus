# RemotePlus — Local AI Allowlisted Tool Registry (`26` Tools)

All tools execute locally inside `core/ai/.../RemoteToolExecutor.kt`. Public network calls are disabled; mutating actions pass `1500 ms` identical-call deduplication (`DUPLICATE_SUPPRESSED`), App Child Lock enforcement, range/capability validation, and honest status attribution (`State confirmed` for verified IoT LAN responses vs `Sent (unverified)` for one-way IR).

## A. Discovery & Inspection Tools (`Read-Only`)

| Tool Name | Key Parameters | Purpose & Validation / Honesty Behavior |
| :--- | :--- | :--- |
| `list_devices` | `room?`, `category?` | Lists saved IR devices, Smart IoT devices, and Room Groups matching filters. |
| `find_device` *(new)* | `query?`, `room?`, `category?` | Searches saved IR/IoT/Room targets; populates `disambiguationOptions` when multiple matches exist. |
| `get_room_devices` | `room` *(req)* | Lists all devices and groups inside a room. |
| `get_device_capabilities` | `device_id?`, `device_name?`, `room?` | Reports supported AC modes/fan/swing flags, Smart Plug metering/lock capabilities, and current App Child Lock status. |
| `get_device_status` | `device_id?`, `device_name?`, `room?` | Reads latest IoT online/power/watt state or returns honest one-way IR `SENT_UNVERIFIED` notice. |
| `get_device_state` *(new)* | `target?`, `device_id?`, `device_name?`, `room?` | Normalized structured state inspection returning `statePill` and stale-telemetry flags cleanly without raw JSON. |
| `get_current_power` | `device_id?`, `device_name?`, `room?` | Reads live `W`, `V`, `mA` on metering plugs; returns `"—"` honesty message for non-metering or offline plugs. |
| `get_energy_usage` | `device_id?`, `device_name?`, `period?` (`DAY`/`WEEK`/`MONTH`/`YEAR`) | Computes Room kWh usage & IDR tariff estimate (avoids submeter double-counting). |
| `get_schedules` | `device_name?` | Lists persisted timers, schedules, and automation rules for a device or all devices. |
| `search_ir_profiles` *(new)* | `query?`, `category?` | Searches bundled offline Flipper-IRDB (`48`) and AC (`14`) catalog profiles; returns `navigationRoute = "ir_lab"` CTA. |
| `start_pairing` *(new)* | `category?`, `mode?` | Provides local offline pairing instructions and returns `navigationRoute = "add_device"` (or `"ir_lab"`). |

## B. Direct Device Control Tools (`IR & Smart IoT`)

| Tool Name | Key Parameters | Purpose & Guards (`App Child Lock`, `High-Risk`, `1500 ms` Dedup) |
| :--- | :--- | :--- |
| `control_device` | `device_id?`, `device_name?`, `room?`, `category?`, `action?`, `power_on?`, `brightness_pct?`, `temp_c?`, `mode?`, `fan_speed?`, `swing?`, `swing_v?`, `swing_h?`, `airflow_direction?`, `timer_minutes?`, `sleep?`, `turbo?`, `eco?`, `quiet?`, `display_led?`, `scope?`, `confirm_toggle_power?`, `confirm_risk?` | Unified dispatcher across AC (`16..30°C` / protocol bounds), Keyed IR, Smart Plug/Bulb/Switch, and Room Groups; enforces `confirm_toggle_power` for Water Heater ON toggles and `confirm_risk` for `SMART_PUMP` / high-risk loads. |
| `set_device_power` *(new)* | `target?`, `device_id?`, `device_name?`, `room?`, `power_on` *(req)*, `confirm_risk?` | Turns a Smart Plug, Smart Bulb, Room Group, or AC ON/OFF cleanly with `"Name (Room)"` disambiguation and `1500 ms` duplicate suppression. |
| `set_ac_temperature` *(new)* | `target?`, `device_id?`, `device_name?`, `room?`, `temperature_c` *(req)*, `power_on?` | Validates AC protocol min/max Celsius bounds (`INVALID_PARAMETERS` if out of range), encodes full-state frame via Rust JNI, emits `SENT_UNVERIFIED` with `statePill = "<T>°C"`. |
| `set_ac_mode` *(new)* | `target?`, `device_id?`, `device_name?`, `room?`, `mode` *(req: `COOL`/`HEAT`/`DRY`/`AUTO`/`FAN`)* | Capability-checks protocol support before emitting stateful AC frame. |
| `set_ac_fan_speed` *(new)* | `target?`, `device_id?`, `device_name?`, `room?`, `fan_speed` *(req: `AUTO`/`LOW`/`MEDIUM`/`HIGH`)* | Sets fan speed and persists desired AC state in Room. |
| `set_ac_swing` *(new)* | `target?`, `device_id?`, `device_name?`, `room?`, `vertical?`, `horizontal?` | Updates vertical/horizontal louver swing flags when supported by the AC protocol. |
| `send_ir_command` *(new)* | `target?`, `device_id?`, `device_name?`, `room?`, `signal_name` *(req)*, `confirm_toggle_power?`, `confirm_risk?` | Normalizes & transmits named IR buttons (`Power`, `Mute`, `Vol_up`, `Input`, `Menu`, etc.) via `IrDispatcher` with one-way honesty receipt. |
| `run_scene` | `scene_name` *(req)* | Runs a saved Tap-to-Run scene while respecting App Child Lock on protected plug targets. |

## C. Automation Proposals & Plug Settings Tools

| Tool Name | Key Parameters | Safety / Confirmation Rule |
| :--- | :--- | :--- |
| `create_schedule` | `device_name?`, `room?`, `action?`, `schedule_type?`, `hour?`, `minute?`, `end_hour?`, `end_minute?`, `solar_event?`, `solar_offset_minutes?`, `circulate_on_minutes?`, `circulate_off_minutes?`, `inching_seconds?`, `duration_minutes?`, `name?` | **Proposal-only:** Creates a confirmation card in UI; never writes/activates Room schedules until user taps **Approve** in chat. |
| `create_automation` | `device_name?`, `threshold_watts?`, `below_minutes?`, `name?` | **Proposal-only:** Proposes energy/overcharge automation requiring explicit user approval in UI. |
| `set_smart_off` *(new)* | `target?`, `device_id?`, `device_name?`, `room?`, `enabled?`, `threshold_watts?`, `duration_minutes?`, `grace_period_minutes?` | **Proposal-only:** Validates threshold/observation/grace bounds (`0..60` min) and displays user confirmation + high-risk warning before persisting. |
| `set_child_lock` | `device_name?`, `locked?` | Can **enable** App Child Lock directly via AI; **unlocking always rejects AI** and requires Biometric/PIN in UI. |
| `set_relay_status` | `device_name?`, `relay_mode?` (`OFF`, `ON`, `RESTORE_LAST`) | Updates Smart Plug power-loss relay restore mode when online/valid. |
| `set_light_mode` | `device_name?`, `light_mode?` (`INDICATE_ON_OFF`, `INDICATE_LOCATION`, `ALWAYS_OFF`) | Configures plug LED indicator behavior. |
| `clear_energy_data` | `device_name?`, `confirm_clear?` | Requires explicit `confirm_clear = true`; otherwise returns `CONFIRMATION_REQUIRED` safeguard. |
