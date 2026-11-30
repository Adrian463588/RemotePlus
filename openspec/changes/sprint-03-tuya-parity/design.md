## Architecture Decisions

1. **Zero Cloud Telemetry / Zero Unsolicited Permissions:**
   - Weather cards requiring external internet APIs, ads, Plus tiers, and AI Notes are excluded. The Dashboard `Indoor Environment` card reads only local paired sensor telemetry (`temperatureC`, `humidityPct`) and shows an honest `"No local sensor paired"` state otherwise.
   - `CAMERA` permission is declared in `AndroidManifest.xml` with `required="false"` camera feature and requested ONLY on-demand via `ActivityResultContracts.RequestPermission()` inside `AddDeviceScreen`'s `Scan QR Code` mode. Manual QR payload paste fallback remains usable without camera permission.
2. **Offline NOAA Astronomical Scheduling (`SolarCalculator`):**
   - Computes local sunrise/sunset using Jean Meeus / NOAA solar equations with user-configurable offline latitude/longitude in `UserPreferences` (defaulting to Jakarta `-6.2088, 106.8456`), avoiding location permissions or internet weather APIs.
3. **Room Schema Migration `v4 -> v5`:**
   - `IotDeviceStateEntity` adds `fault_code INTEGER NOT NULL DEFAULT 0`.
   - `AutomationRuleEntity` adds `end_hour`, `end_minute`, `solar_event`, `solar_offset_minutes`, `circulate_on_minutes`, `circulate_off_minutes`, `inching_seconds`, `condition_logic`, `conditions_json`, `trigger_device_id`, `trigger_metric`, and `trigger_threshold` via `MIGRATION_4_5` while preserving all v1–v4 rows.
4. **Honest Clear Power Data & Safety Separation:**
   - Local deletion (`EnergyEngine.clearLocalEnergyAndVerify`) deletes `energy_samples` and `energy_aggregates` in Room and verifies remaining `countForDevice == 0`.
   - Hardware flash reset (`CLEAR_ENERGY_HARDWARE`) is enabled only if the device capability set explicitly declares support, preventing fake hardware reset claims.
   - `SMART_PUMP` / `isHighRiskLoad` requires explicit confirmation in UI, scenes/rules (`confirmHighRisk`), and `RemoteToolExecutor`.
