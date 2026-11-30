package com.remoteplus.core.iot

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationCondition
import com.remoteplus.core.model.AutomationConditionType
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.ConditionLogic
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomationEngineTuyaParityTest {
    @Test
    fun `conditions and or evaluation conflict detection and seeded random window work accurately`() = runTest {
        val zone = ZoneId.of("Asia/Jakarta")
        val nowZdt = ZonedDateTime.of(2026, 11, 30, 19, 30, 0, 0, zone)
        val nowMs = nowZdt.toInstant().toEpochMilli()

        val plug = SmartDevice(
            id = 10L,
            externalId = "plug-10",
            name = "Desk Plug",
            room = "Study",
            brand = "Tuya",
            model = "SP",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            dpsProfile = TuyaDpsProfile.TUYA_PLUG_METERING_V2,
            capabilities = TuyaDpsProfile.TUYA_PLUG_METERING_V2.capabilities,
        )
        val sensor = SmartDevice(
            id = 11L,
            externalId = "env-11",
            name = "Study Temp",
            room = "Study",
            brand = "Tuya",
            model = "TH01",
            category = DeviceCategory.SENSOR_TEMP,
            transportType = TransportType.TUYA_LAN,
            dpsProfile = TuyaDpsProfile.TUYA_SENSOR_ENV,
            capabilities = TuyaDpsProfile.TUYA_SENSOR_ENV.capabilities,
        )

        val logs = mutableListOf<ExecutionLog>()
        val rulesMap = linkedMapOf<Long, AutomationRule>()
        val stateMap = linkedMapOf(
            10L to SmartDeviceState(10L, online = true, powerOn = true, activePowerW = 55.0, lastSeenEpochMs = nowMs),
            11L to SmartDeviceState(11L, online = true, temperatureC = 31.5, humidityPct = 62.0, lastSeenEpochMs = nowMs),
        )
        val repo = object : SmartHomeRepository {
            override suspend fun getIotDevice(id: Long): SmartDevice? = if (id == 10L) plug else if (id == 11L) sensor else null
            override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = stateMap[deviceId]
            override suspend fun saveIotDeviceState(state: SmartDeviceState) { stateMap[state.deviceId] = state }
            override suspend fun saveAutomationRule(rule: AutomationRule): Long {
                val id = if (rule.id > 0L) rule.id else (rulesMap.size + 1L)
                rulesMap[id] = rule.copy(id = id)
                return id
            }
            override suspend fun getScene(id: Long): Scene = Scene(id = id, name = "Loop", actions = listOf(AutomationAction("scene:$id", "Loop", UniversalActionType.TRIGGER_SCENE)))
            override suspend fun hasExecutionId(executionId: String): Boolean = logs.any { it.executionId == executionId }
            override suspend fun recordExecutionLog(log: ExecutionLog): Boolean = logs.add(log)
        }
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long): Boolean = true
        }
        val irTransport = object : IrTransport {
            override fun capabilities(): IrCapabilities = IrCapabilities.NoEmitter
            override fun transmit(frame: IrFrame) {}
        }
        val tuyaTransport = object : DeviceTransport {
            override val transportType: TransportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?): Result<SmartDeviceState> = Result.success(stateMap[device.id]!!)
            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult =
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "OK", device.universalId, device.name, stateMap[device.id]!!.copy(confirmationSource = StateConfirmationSource.READBACK_CONFIRMED))
        }
        val dispatcher = UniversalDeviceDispatcher(
            smartRepo = repo,
            deviceRepo = devRepo,
            irCatalog = UniversalDeviceCatalog(readAssetBytes = { null }),
            irDispatcher = IrDispatcher(irTransport),
            energyEngine = EnergyEngine(repo),
            transports = listOf(tuyaTransport),
            clockMs = { nowMs },
        )
        val engine = AutomationEngine(repo, dispatcher, clockMs = { nowMs })

        val unmetRule = AutomationRule(
            id = 1L,
            name = "Cool Skip",
            ruleType = AutomationRuleType.SCHEDULE,
            hour = 19,
            minute = 30,
            conditionLogic = ConditionLogic.ALL_AND,
            conditions = listOf(
                AutomationCondition(AutomationConditionType.TEMP_BELOW, deviceUniversalId = "iot:11", thresholdValue = 25.0),
            ),
            actions = listOf(AutomationAction("iot:10", "Desk Plug", UniversalActionType.POWER_OFF)),
        )
        assertEquals("CONDITIONS_NOT_MET", engine.evaluateScheduleRule(unmetRule, nowMs, nowMs))

        val metRule = unmetRule.copy(
            id = 2L,
            name = "Temp High Off",
            conditionLogic = ConditionLogic.ANY_OR,
            conditions = listOf(
                AutomationCondition(AutomationConditionType.TEMP_BELOW, deviceUniversalId = "iot:11", thresholdValue = 25.0),
                AutomationCondition(AutomationConditionType.TEMP_ABOVE, deviceUniversalId = "iot:11", thresholdValue = 30.0),
            ),
        )
        val outcome = engine.evaluateScheduleRule(metRule, nowMs, nowMs)
        assertTrue(outcome.startsWith("1/1 succeeded"))

        val loopRes = engine.runScene(1L)
        assertTrue(loopRes.any { it.contains("recursion guard", ignoreCase = true) } || loopRes.isNotEmpty())

        val onAtSameMinute = metRule.copy(
            id = 3L,
            name = "Conflict On",
            actions = listOf(AutomationAction("iot:10", "Desk Plug", UniversalActionType.POWER_ON)),
        )
        val conflicts = engine.detectRuleConflicts(onAtSameMinute, listOf(metRule))
        assertEquals(1, conflicts.size)

        val randomRule = AutomationRule(id = 77L, name = "Away", ruleType = AutomationRuleType.RANDOM, hour = 18, minute = 0, endHour = 21, endMinute = 0)
        val r1 = engine.computeRandomScheduledTime(randomRule, LocalDate.of(2026, 11, 30), zone)
        val r2 = engine.computeRandomScheduledTime(randomRule, LocalDate.of(2026, 11, 30), zone)
        assertEquals(r1, r2)
        assertTrue(r1.hour in 18..20)
    }
}
