package com.remoteplus.core.iot

import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.tuya.TuyaDpsMapper
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyEngineTuyaParityTest {
    private class FakeTuyaEnergyRepo : SmartHomeRepository {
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

        override suspend fun clearEnergyForDevice(deviceId: Long) {
            samples.removeAll { it.deviceId == deviceId }
        }

        override suspend fun countEnergySamples(deviceId: Long): Int =
            samples.count { it.deviceId == deviceId }
    }

    @Test
    fun `period offset navigation operation stats and verified local clear work accurately`() = runTest {
        val zone = ZoneId.of("Asia/Jakarta")
        val todayNoon = ZonedDateTime.of(2026, 11, 30, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val yesterdayMorning = todayNoon - 90_000_000L // 25h ago -> yesterday 11:00, outside 24h op window
        val repo = FakeTuyaEnergyRepo()
        val engine = EnergyEngine(repo, clockMs = { todayNoon })

        repo.states[1L] = SmartDeviceState(
            deviceId = 1L,
            online = true,
            powerOn = true,
            activePowerW = 110.0,
            voltageV = 220.0,
            currentMa = 550.0,
            faultCode = 2,
            lastSeenEpochMs = todayNoon,
        )
        repo.recordEnergySample(EnergySample(deviceId = 1L, sourceKey = "y1", timestampEpochMs = yesterdayMorning, powerW = 200.0, voltageV = 220.0, currentMa = 900.0, cumulativeKwh = 1.0, isMeasuredCumulative = true))
        repo.recordEnergySample(EnergySample(deviceId = 1L, sourceKey = "y2", timestampEpochMs = yesterdayMorning + 1_800_000L, powerW = 200.0, voltageV = 220.0, currentMa = 900.0, cumulativeKwh = 1.5, isMeasuredCumulative = true))
        repo.recordEnergySample(EnergySample(deviceId = 1L, sourceKey = "t1", timestampEpochMs = todayNoon - 1_200_000L, powerW = 80.0, voltageV = 220.0, currentMa = 400.0, cumulativeKwh = 2.0, isMeasuredCumulative = true))
        repo.recordEnergySample(EnergySample(deviceId = 1L, sourceKey = "t2", timestampEpochMs = todayNoon - 600_000L, powerW = 100.0, voltageV = 220.0, currentMa = 500.0, cumulativeKwh = 2.05, isMeasuredCumulative = true))
        repo.recordEnergySample(EnergySample(deviceId = 1L, sourceKey = "t3", timestampEpochMs = todayNoon, powerW = 120.0, voltageV = 220.0, currentMa = 600.0, cumulativeKwh = 2.1, isMeasuredCumulative = true))

        val todaySummary = engine.computeDeviceSummary(1L, EnergyPeriod.DAY, 1444.70, zone, periodOffset = 0)
        assertEquals(0.1, todaySummary.totalKwh, 0.001)
        assertEquals("2026-11-30", engine.formatPeriodLabel(EnergyPeriod.DAY, 0, zone, todayNoon))

        val yesterdaySummary = engine.computeDeviceSummary(1L, EnergyPeriod.DAY, 1444.70, zone, periodOffset = -1)
        assertEquals(0.5, yesterdaySummary.totalKwh, 0.001)
        assertEquals("2026-11-29", engine.formatPeriodLabel(EnergyPeriod.DAY, -1, zone, todayNoon))

        val opStats = engine.computeOperationStats(1L, windowHours = 24, nowEpochMs = todayNoon)
        assertEquals(80.0, opStats.minWatts, 0.01)
        assertEquals(120.0, opStats.maxWatts, 0.01)
        assertEquals(100.0, opStats.avgWatts, 0.01)
        assertEquals(20L, opStats.activeDurationMinutes)
        assertEquals(2, opStats.faultCode)
        assertNotNull(opStats.powerFactor)
        assertEquals(110.0 / (220.0 * 0.55), opStats.powerFactor!!, 0.001)

        val remaining = engine.clearLocalEnergyAndVerify(1L)
        assertEquals(0, remaining)
    }

    @Test
    fun `tuya dps mapper decodes fault dp26 and gates hardware energy clear cleanly`() {
        val plugV2 = SmartDevice(
            id = 5L,
            externalId = "plug5",
            name = "Plug v2",
            room = "Lab",
            brand = "Tuya",
            model = "SP-V2",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            dpsProfile = TuyaDpsProfile.TUYA_PLUG_METERING_V2,
            capabilities = TuyaDpsProfile.TUYA_PLUG_METERING_V2.capabilities,
        )
        val state = TuyaDpsMapper.decodeStateFromJson(
            device = plugV2,
            rawJson = """{"dps":{"1":true,"19":1100,"20":2200,"18":550,"17":125,"26":4}}""",
            previousState = null,
            nowEpochMs = 1_000L,
        )
        assertNotNull(state)
        assertEquals(110.0, state!!.activePowerW!!, 0.01)
        assertEquals(220.0, state.voltageV!!, 0.01)
        assertEquals(4, state.faultCode)
        assertEquals(0.909, state.powerFactor!!, 0.01)

        // Hardware clear rejected when capability absent
        val clearAttempt = TuyaDpsMapper.encodeCommandDps(
            plugV2,
            UniversalCommand("c1", "iot:5", UniversalActionType.CLEAR_ENERGY_HARDWARE, CommandSource.MANUAL_UI),
        )
        assertNull(clearAttempt)

        val inchingCmd = TuyaDpsMapper.encodeCommandDps(
            plugV2,
            UniversalCommand("c2", "iot:5", UniversalActionType.SET_INCHING, CommandSource.MANUAL_UI, intParam = 90, boolParam = true),
        )
        assertEquals("90", inchingCmd!!["44"].toString())
    }
}
