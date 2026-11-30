# Sprint 07 IoT Capability & UI Controller Mapping

| Category | Dynamic Controller Layout | Required Auth / Safety |
|---|---|---|
| `SMART_PLUG` / `SMART_STRIP` | Circular Power toggle, live Power W / Voltage V / Current mA / Today kWh cards, Canvas trend sparkline, Relay Restore & Timer | Optional App Child Lock |
| `SMART_BULB` | Interactive RGB Color Wheel + Warm Center Disc, Brightness `%` slider, Kelvin `2700-6500K` gradient slider, Scenes | Local LAN / Bridge |
| `AC` / `SMART_THERMOSTAT` | Hero temperature `-/+` stepper, Mode & Fan tiles, Swing/Sleep/Timer strip | IoT live readback or honest IR unverified receipt |
| `SMART_CURTAIN` | Crayon open/close drape preview + Open / Stop / Close controls + `0..100%` slider | Local LAN / Matter / Zigbee |
| `SENSOR_TEMP` / `SENSOR_MOTION` / `SENSOR_CONTACT` | Read-only live sensor badges + timestamps (`No live reading` if offline) | Read-only telemetry |
| `ROBOT_VACUUM` | Start Clean / Pause / Return to Dock / Fan Suction controls + battery state | Local token / bridge |
| `SMART_DOOR_LOCK` / `GARAGE_DOOR` / `WATER_HEATER` / `CIRCUIT_BREAKER` / `GAS_VALVE` / `EV_CHARGER` / `OVEN` | Dynamic toggle + telemetry + mandatory High-Risk Interlock dialog | Explicit Confirmation / BiometricPrompt before dispatch |
