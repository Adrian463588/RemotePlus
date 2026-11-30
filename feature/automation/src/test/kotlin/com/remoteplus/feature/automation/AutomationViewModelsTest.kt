package com.remoteplus.feature.automation

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutomationViewModelsTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `automation editor saves cross device room group schedule and smart hub runs scene`() = runTest {
        val rulesFlow = MutableStateFlow<List<AutomationRule>>(emptyList())
        val scenesFlow = MutableStateFlow<List<Scene>>(emptyList())
        val logsFlow = MutableStateFlow<List<ExecutionLog>>(emptyList())
        val bulb = SmartDevice(1L, externalId = "b1", name = "Lampu Tengah", room = "Living Room", brand = "Tuya", model = "Bulb", category = DeviceCategory.SMART_BULB, transportType = TransportType.TUYA_LAN, cooldownMs = 0L, capabilities = setOf(DeviceCapability.POWER))
        val charger = SmartDevice(2L, externalId = "p2", name = "Charger Plug", room = "Living Room", brand = "Tuya", model = "Plug", category = DeviceCategory.SMART_PLUG, transportType = TransportType.TUYA_LAN, cooldownMs = 0L, capabilities = setOf(DeviceCapability.POWER))
        val group = DeviceGroup(10L, 1L, "Living Room Bulbs", "Living Room", memberDeviceIds = listOf(bulb.universalId))

        val smartRepo = object : SmartHomeRepository {
            override fun observeDeviceGroups(homeId: Long) = flowOf(listOf(group))
            override suspend fun getDeviceGroup(groupId: Long) = if (groupId == 10L) group else null
            override fun observeIotDevices() = flowOf(listOf(bulb, charger))
            override suspend fun getIotDevice(id: Long) = listOf(bulb, charger).firstOrNull { it.id == id }
            override fun observeAutomationRules() = rulesFlow
            override suspend fun listAutomationRules() = rulesFlow.value
            override suspend fun saveAutomationRule(rule: AutomationRule): Long {
                val id = if (rule.id == 0L) (rulesFlow.value.size + 1).toLong() else rule.id
                rulesFlow.value = rulesFlow.value.filterNot { it.id == id } + rule.copy(id = id)
                return id
            }
            override fun observeScenes() = scenesFlow
            override suspend fun getScene(id: Long) = scenesFlow.value.firstOrNull { it.id == id }
            override suspend fun saveScene(scene: Scene): Long {
                val id = if (scene.id == 0L) (scenesFlow.value.size + 1).toLong() else scene.id
                scenesFlow.value = scenesFlow.value.filterNot { it.id == id } + scene.copy(id = id)
                return id
            }
            override fun observeExecutionLogs(limit: Int) = logsFlow
            override suspend fun hasExecutionId(executionId: String) = logsFlow.value.any { it.executionId == executionId }
            override suspend fun recordExecutionLog(log: ExecutionLog): Boolean {
                logsFlow.value = logsFlow.value + log
                return true
            }
        }
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
        }
        val executed = mutableListOf<String>()
        val transport = object : DeviceTransport {
            override val transportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?) = Result.success(SmartDeviceState(device.id, online = true, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED))
            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult {
                executed.add("${device.universalId}:${command.action}")
                return UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "OK", device.universalId, device.name, SmartDeviceState(device.id, online = true, powerOn = command.action == UniversalActionType.POWER_ON, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED))
            }
        }
        val dispatcher = UniversalDeviceDispatcher(smartRepo, devRepo, UniversalDeviceCatalog({ null }), IrDispatcher(object : IrTransport {
            override fun capabilities() = IrCapabilities.Ready(emptyList())
            override fun transmit(frame: IrFrame) {}
        }), EnergyEngine(smartRepo), listOf(transport))
        val engine = AutomationEngine(smartRepo, dispatcher)

        // Editor saves schedule targeting BOTH Room Bulbs Group AND Smart Plug Charger!
        val editorVm = AutomationEditorViewModel(null, isSceneMode = false, preselectedTargetId = null, smartRepo = smartRepo, deviceRepo = devRepo)
        val ej = launch { editorVm.uiState.collect {} }
        advanceUntilIdle()
        editorVm.saveRule(
            name = "Evening Lights + Charger",
            ruleType = AutomationRuleType.SCHEDULE,
            hour = 18,
            minute = 0,
            daysMask = 127,
            durationMinutes = 0,
            thresholdWatts = null,
            missedRunPolicy = MissedRunPolicy.SKIP_STALE_ON,
            actions = listOf(
                AutomationAction("group:10", "Living Room Bulbs", UniversalActionType.POWER_ON),
                AutomationAction(charger.universalId, "Charger Plug", UniversalActionType.POWER_ON),
            ),
        )
        advanceUntilIdle()
        assertTrue(editorVm.uiState.value.savedDone)
        assertEquals(1, rulesFlow.value.size)

        // Scene Editor + Hub runScene
        val sceneVm = AutomationEditorViewModel(null, isSceneMode = true, preselectedTargetId = null, smartRepo = smartRepo, deviceRepo = devRepo)
        val sj = launch { sceneVm.uiState.collect {} }
        advanceUntilIdle()
        sceneVm.saveScene("All ON", listOf(AutomationAction("group:10", "Living Room Bulbs", UniversalActionType.POWER_ON)))
        advanceUntilIdle()

        val hubVm = SmartHubViewModel(smartRepo, engine)
        val hj = launch { hubVm.uiState.collect {} }
        advanceUntilIdle()
        hubVm.runScene(scenesFlow.value.single().id)
        advanceUntilIdle()

        assertTrue(executed.contains("${bulb.universalId}:${UniversalActionType.POWER_ON}"))
        assertTrue(logsFlow.value.any { it.source == "SCENE" })
        ej.cancel(); sj.cancel(); hj.cancel()
    }
}
