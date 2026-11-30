package com.remoteplus.core.iot

import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyCsvExporter
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyEngineTest {

    private class FakeEnergyRepo : SmartHomeRepository {
        val samples = mutableListOf<EnergySample>()
        val states = mutableMapOf<Long, SmartDeviceState>()

        override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = states[deviceId]

        override suspend fun recordEnergySample(sample: EnergySample): Boolean {
            if (samples.any { it.sourceKey == sample.sourceKey }) return false
            samples.add(sample)
            return true
        }

        override suspend fun listEnergySamples(deviceId: Long): List<EnergySample> =
            samples.filter { it.deviceId == deviceId }.sortedBy { it.timestampEpochMs }
    }

    @Test
    fun `trapezoidal integration calculates 100W for 1h as 0_100 kWh and flags gaps`() {
        val engine = EnergyEngine(FakeEnergyRepo())
        val base = 1_700_000_000_000L
        val samples = (0..6).map { idx ->
            EnergySample(
                deviceId = 1L,
                sourceKey = "k-$idx",
                timestampEpochMs = base + idx * 600_000L,
                powerW = 100.0,
                voltageV = 220.0,
                currentMa = 454.0,
                cumulativeKwh = null,
                isMeasuredCumulative = false,
            )
        }
        val res = engine.calculateSeriesEnergy(samples)
        assertEquals(0.100, res.energyKwh, 0.0001)
        assertEquals(100.0, res.peakWatts, 0.01)
        assertEquals(3600L, res.activeSeconds)
        assertTrue(res.isEstimated)
        assertFalse(res.incompleteCoverage)

        // Gap > 600s must NOT be filled with zero/interpolated energy
        val gapped = listOf(
            samples[0],
            samples[1], // 0..600s
            samples[3].copy(timestampEpochMs = base + 1_800_000L), // 1200s gap -> skipped!
            samples[4].copy(timestampEpochMs = base + 2_400_000L), // +600s
        )
        val gapRes = engine.calculateSeriesEnergy(gapped)
        assertTrue(gapRes.incompleteCoverage)
        assertEquals(1200L, gapRes.activeSeconds)
        assertEquals(0.03333, gapRes.energyKwh, 0.0005)
    }

    @Test
    fun `cumulative deltas handle hardware counter resets and duplicate suppression`() = runTest {
        val repo = FakeEnergyRepo()
        val engine = EnergyEngine(repo)
        val base = 1_700_000_000_000L

        assertTrue(engine.recordSample(EnergySample(deviceId = 1L, sourceKey = "s1", timestampEpochMs = base, powerW = 80.0, voltageV = 220.0, currentMa = 360.0, cumulativeKwh = 1.00, isMeasuredCumulative = true)))
        assertFalse(engine.recordSample(EnergySample(deviceId = 1L, sourceKey = "s1", timestampEpochMs = base, powerW = 80.0, voltageV = 220.0, currentMa = 360.0, cumulativeKwh = 1.00, isMeasuredCumulative = true)))
        engine.recordSample(EnergySample(deviceId = 1L, sourceKey = "s2", timestampEpochMs = base + 300_000L, powerW = 80.0, voltageV = 220.0, currentMa = 360.0, cumulativeKwh = 1.50, isMeasuredCumulative = true))
        // Hardware meter reset -> dropped from 1.50 to 0.25 kWh!
        engine.recordSample(EnergySample(deviceId = 1L, sourceKey = "s3", timestampEpochMs = base + 600_000L, powerW = 80.0, voltageV = 220.0, currentMa = 360.0, cumulativeKwh = 0.25, isMeasuredCumulative = true))

        val calc = engine.calculateSeriesEnergy(repo.listEnergySamples(1L))
        assertEquals(0.75, calc.energyKwh, 0.001)
        assertFalse(calc.isEstimated)
    }

    @Test
    fun `home summary avoids submeter double counting and formats csv with explicit timezone`() = runTest {
        val repo = FakeEnergyRepo()
        val zone = ZoneId.of("Asia/Jakarta")
        val now = ZonedDateTime.of(2026, 11, 30, 14, 0, 0, 0, zone).toInstant().toEpochMilli()
        val engine = EnergyEngine(repo, clockMs = { now })

        val mainMeter = SmartDevice(id = 1L, externalId = "main", name = "Main Meter", room = "Panel", brand = "Tuya", model = "Main", category = DeviceCategory.SMART_PLUG, transportType = TransportType.TUYA_LAN, isSubmeter = false)
        val subPlug = mainMeter.copy(id = 2L, externalId = "sub", name = "Sub Plug", isSubmeter = true)

        repo.states[1L] = SmartDeviceState(1L, online = true, activePowerW = 500.0, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED, lastSeenEpochMs = now)
        repo.states[2L] = SmartDeviceState(2L, online = true, activePowerW = 200.0, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED, lastSeenEpochMs = now)

        repo.recordEnergySample(EnergySample(deviceId = 1L, sourceKey = "m1", timestampEpochMs = now - 600_000L, powerW = 500.0, voltageV = 220.0, currentMa = 2270.0, cumulativeKwh = 2.0, isMeasuredCumulative = true))
        repo.recordEnergySample(EnergySample(deviceId = 1L, sourceKey = "m2", timestampEpochMs = now, powerW = 500.0, voltageV = 220.0, currentMa = 2270.0, cumulativeKwh = 3.0, isMeasuredCumulative = true))
        repo.recordEnergySample(EnergySample(deviceId = 2L, sourceKey = "sb1", timestampEpochMs = now - 600_000L, powerW = 200.0, voltageV = 220.0, currentMa = 900.0, cumulativeKwh = 1.0, isMeasuredCumulative = true))
        repo.recordEnergySample(EnergySample(deviceId = 2L, sourceKey = "sb2", timestampEpochMs = now, powerW = 200.0, voltageV = 220.0, currentMa = 900.0, cumulativeKwh = 1.5, isMeasuredCumulative = true))

        val homeSummary = engine.computeHomeSummary(listOf(mainMeter, subPlug), EnergyPeriod.DAY, 1444.70, zone)
        assertEquals(1.0, homeSummary.totalKwh, 0.001) // excluded subPlug so total is 1.0, not 1.5!
        assertEquals(500.0, homeSummary.currentLoadWatts, 0.01)
        assertEquals(1444.70, homeSummary.estimatedCostIdr, 0.5)

        val csv = EnergyCsvExporter.toCsv("Main Meter", repo.listEnergySamples(1L), zone)
        assertTrue(csv.startsWith("timestamp_utc,timestamp_local,device_name,power_w"))
        assertTrue(csv.contains("+07:00"))
    }
}
