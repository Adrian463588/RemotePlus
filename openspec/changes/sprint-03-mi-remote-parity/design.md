## Architecture Decisions

1. **Single Native ABI (`ac_protocols.rs` -> `nativeEncodeAcStateV2`)**:
   - All 9 AC protocols run in pure `#![forbid(unsafe_code)]` Rust inside `native/ir-core/src/ac_protocols.rs` and emit 38 kHz frames strictly within Android hardware limits (`<= 1,024` timings, `< 2,000,000 µs`). Using 38 kHz ensures compatibility across discrete-carrier Android emitters such as POCO X7 Pro (`30/33/36/38/40/56 kHz`).
   - Discrete-button AC toggles (e.g., LG swing/turbo/light, Coolix swing/turbo/led/sleep) pass an explicit `trigger_id` to `nativeEncodeAcStateV2` so discrete-frame protocols emit exact toggle/direction packets while stateful frame protocols (Gree, Daikin, Panasonic, Mitsubishi, Sharp, Samsung, TCL) recompute full state + checksum.

2. **Capability-Gated AC UI**:
   - `AcProtocolCapabilities` on each `AcProtocol` declares supported modes, fans, vertical swing, horizontal swing, airflow direction, timer, sleep, turbo, eco, quiet, and display/LED controls. UI tiles/sheet switches disable unsupported controls with clear explanatory text rather than silently failing or sending dead packets.

3. **Room Migration v3 -> v4**:
   - `DesiredStateEntity` gains nullable-safe default-backed columns (`horizontal_swing`, `airflow_direction`, `timer_minutes`, `sleep_mode`, `turbo_mode`, `eco_mode`, `quiet_mode`, `display_led_on`, `last_commanded_summary`) via `MIGRATION_3_4` without touching IoT/Energy/Automation tables.

4. **Profile Signal Aliasing & Category Layouts**:
   - Real Flipper-IRDB assets vary in signal naming (`Power`/`On_off`/`POWER`/`ON_OFF`, `Vol+`/`VOLUME_UP`/`Vol_up`/`Vol_plus`, `KEY_1`/`1`, `Channel_up`/`Ch_next`/`Ch_plus`, `2sec_Shutter`, `Dimmer+`, `Play / Pause`). Normalizing separators/case in `TvAction.fromSignalName` avoids brittle layout gaps while still rendering **only** controls present in the active profile.

5. **IrDispatcher Cooldown & Debounce**:
   - Rapid-tap debounce (`debounceWindowMs`, default `0L` for backward-compatible deterministic unit tests, `120 ms` in `RemotePlusContainer`) suppresses duplicate taps of the same `signatureKey` with `IrSendReceipt.COOLDOWN_DEBOUNCED`. Inter-frame spacing (`minInterFrameCooldownMs`, `60 ms` in production) executes asynchronously via coroutine `delay(...)` on the worker lane without blocking the UI thread.
