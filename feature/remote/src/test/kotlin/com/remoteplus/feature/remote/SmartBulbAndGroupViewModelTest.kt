package com.remoteplus.feature.remote

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmartBulbAndGroupViewModelTest {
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
    fun `smart bulb adjusts brightness and room group dispatches multiple bulbs simultaneously`() = runTest {
        val bulb1 = SmartDevice(
            id = 1L,
            externalId = "b1",
            name = "Lampu Tengah 1",
            room = "Ruang Tengah",
            brand = "Tuya",
            model = "Bulb",
            category = DeviceCategory.SMART_BULB,
            transportType = TransportType.TUYA_LAN,
            cooldownMs = 0L,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.BRIGHTNESS, DeviceCapability.COLOR_TEMP),
        )
        val bulb2 = bulb1.copy(id = 2L, externalId = "b2", name = "Lampu Tengah 2")
        val group = DeviceGroup(
            id = 10L,
            homeId = 1L,
            name = "Lampu Ruang Tengah",
            roomName = "Ruang Tengah",
            memberDeviceIds = listOf(bulb1.universalId, bulb2.universalId),
        )
        val states = MutableStateFlow(
            listOf(
                SmartDeviceState(1L, online = true, powerOn = false, brightnessPct = 50, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
                SmartDeviceState(2L, online = true, powerOn = false, brightnessPct = 50, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
            ),
        )
        val smartRepo = object : SmartHomeRepository {
            override fun observeDeviceGroups(homeId: Long): Flow<List<DeviceGroup>> = flowOf(listOf(group))
            override suspend fun getDeviceGroup(groupId: Long): DeviceGroup? = if (groupId == 10L) group else null
            override fun observeIotDevices(): Flow<List<SmartDevice>> = flowOf(listOf(bulb1, bulb2))
            override fun observeIotDevice(id: Long): Flow<SmartDevice?> = flowOf(listOf(bulb1, bulb2).firstOrNull { it.id == id })
            override suspend fun getIotDevice(id: Long): SmartDevice? = listOf(bulb1, bulb2).firstOrNull { it.id == id }
            override fun observeIotDeviceStates(): Flow<List<SmartDeviceState>> = states
            override fun observeIotDeviceState(deviceId: Long): Flow<SmartDeviceState?> = flowOf(states.value.firstOrNull { it.deviceId == deviceId })
            override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = states.value.firstOrNull { it.deviceId == deviceId }
            override suspend fun saveIotDeviceState(state: SmartDeviceState) {
                states.value = states.value.filterNot { it.deviceId == state.deviceId } + state
            }
        }
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
        }
        val executed = mutableListOf<UniversalCommand>()
        val transport = object : DeviceTransport {
            override val transportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?) = Result.success(states.value.first { it.deviceId == device.id })
            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?): UniversalDispatchResult {
                executed.add(command)
                val next = (previousState ?: SmartDeviceState(device.id)).copy(
                    online = true,
                    powerOn = when (command.action) {
                        UniversalActionType.POWER_ON -> true
                        UniversalActionType.POWER_OFF -> false
                        else -> previousState?.powerOn
                    },
                    brightnessPct = command.intParam ?: previousState?.brightnessPct,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                )
                return UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "OK", device.universalId, device.name, next)
            }
        }
        val dispatcher = UniversalDeviceDispatcher(smartRepo, devRepo, UniversalDeviceCatalog({ null }), IrDispatcher(object : IrTransport {
            override fun capabilities() = IrCapabilities.Ready(emptyList())
            override fun transmit(frame: IrFrame) {}
        }), EnergyEngine(smartRepo), listOf(transport))

        val bulbVm = SmartBulbRemoteViewModel(1L, smartRepo, dispatcher)
        val groupVm = DeviceGroupDetailViewModel(10L, smartRepo, devRepo, dispatcher)
        val j1 = launch { bulbVm.uiState.collect {} }
        val j2 = launch { groupVm.uiState.collect {} }
        advanceUntilIdle()

        bulbVm.setBrightness(75)
        advanceUntilIdle()
        assertEquals(75, bulbVm.uiState.value.lastResult?.confirmedState?.brightnessPct)

        groupVm.setAllPower(true)
        advanceUntilIdle()
        assertEquals(UniversalDispatchStatus.CONFIRMED, groupVm.uiState.value.lastResult?.status)
        assertEquals(2, executed.count { it.action == UniversalActionType.POWER_ON })
        j1.cancel()
        j2.cancel()
    }
}
