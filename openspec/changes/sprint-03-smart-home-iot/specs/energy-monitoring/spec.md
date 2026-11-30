## ADDED Requirements

### Requirement: S03-04 S03-07 Smart Plug Metering, Aggregation & CSV Export
RemotePlus SHALL record real device power (`W`), voltage (`V`), current (`mA`), and cumulative `kWh`, compute Day/Week/Month/Year energy consumption and estimated IDR cost via user-configured tariff, handle resets/duplicates/gaps/timezones honestly, prevent double counting, and export CSV via SAF.

#### Scenario: Trapezoidal energy calculation and gap handling
- **GIVEN** a plug reporting `100.0 W` monotonically over `3600 seconds` without a cumulative `kWh` register
- **WHEN** `EnergyEngine` integrates the interval within `maxGapSec = 600` (with intermediate samples `<= 600s` apart)
- **THEN** estimated energy equals `0.100 kWh` marked `isEstimated = true`, and gaps exceeding `600s` are excluded cleanly with `incompleteCoverage = true` rather than filled with zeros

#### Scenario: Counter reset and non-metering plug honesty
- **GIVEN** a cumulative energy counter resets from `1.50 kWh` to `0.12 kWh`, or a basic plug lacks `ENERGY_POWER_W`
- **WHEN** `EnergyEngine` or UI renders telemetry
- **THEN** delta accumulation handles the reset without producing negative energy, and basic plugs hide fake W/V/kWh readouts as `Unsupported`
