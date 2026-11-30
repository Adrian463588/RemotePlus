package com.remoteplus.feature.energy

import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.database.UserPreferences
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.Home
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
import java.io.File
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
class EnergyViewModelsTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun testPrefsRepo(): AppPreferencesRepository {
        val dir = File(System.getProperty("java.io.tmpdir"), "rp-energy-test-${System.nanoTime()}").apply { mkdirs() }
        return AppPreferencesRepository.TestFactory.create(dir)
    }

    @Test
    fun `energy dashboard switches periods computes kwh and builds csv`() = runTest {
        val now = System.currentTimeMillis()
        val plug = SmartDevice(
            id = 1L,
            externalId = "p1",
            name = "Pompa",
            room = "Yard",
            brand = "Tuya",
            model = "Plug",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W, DeviceCapability.ENERGY_CUMULATIVE_KWH),
        )
        val smartRepo = object : SmartHomeRepository {
            override fun observeHomes(): Flow<List<Home>> = flowOf(listOf(Home(1L, "My Home")))
            override fun observeIotDevices(): Flow<List<SmartDevice>> = flowOf(listOf(plug))
            override fun observeIotDeviceStates(): Flow<List<SmartDeviceState>> =
                flowOf(listOf(SmartDeviceState(1L, online = true, powerOn = true, activePowerW = 120.0, lastSeenEpochMs = now, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED)))
            override suspend fun getIotDevice(id: Long): SmartDevice? = if (id == 1L) plug else null
            override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? =
                SmartDeviceState(1L, online = true, powerOn = true, activePowerW = 120.0, lastSeenEpochMs = now, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED)
            override suspend fun listEnergySamples(deviceId: Long): List<EnergySample> = listOf(
                EnergySample(deviceId = 1L, sourceKey = "a", timestampEpochMs = now - 600_000L, powerW = 120.0, voltageV = 220.0, currentMa = 540.0, cumulativeKwh = 1.0, isMeasuredCumulative = true),
                EnergySample(deviceId = 1L, sourceKey = "b", timestampEpochMs = now, powerW = 120.0, voltageV = 220.0, currentMa = 540.0, cumulativeKwh = 1.5, isMeasuredCumulative = true),
            )
        }
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = com.remoteplus.core.database.SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
        }
        val engine = EnergyEngine(smartRepo, clockMs = { now })
        val dispatcher = UniversalDeviceDispatcher(smartRepo, devRepo, UniversalDeviceCatalog({ null }), IrDispatcher(object : IrTransport {
            override fun capabilities() = com.remoteplus.core.model.IrCapabilities.Ready(emptyList())
            override fun transmit(frame: com.remoteplus.core.model.IrFrame) {}
        }), engine, emptyList(), clockMs = { now })

        val vm = EnergyDashboardViewModel(smartRepo, testPrefsRepo(), engine, dispatcher)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(0.5, vm.uiState.value.summary.totalKwh, 0.01)
        vm.selectPeriod(EnergyPeriod.WEEK)
        advanceUntilIdle()
        assertEquals(EnergyPeriod.WEEK, vm.uiState.value.selectedPeriod)
        val csv = vm.buildExportCsv()
        assertTrue(csv.contains("Pompa"))
        collectJob.cancel()
    }

    @Test
    fun `smart plug detail enforces app child lock until authenticated`() = runTest {
        val now = System.currentTimeMillis()
        val devFlow = MutableStateFlow<SmartDevice?>(
            SmartDevice(
                id = 5L,
                externalId = "p5",
                name = "Kulkas",
                room = "Kitchen",
                brand = "Tuya",
                model = "Plug",
                category = DeviceCategory.SMART_PLUG,
                transportType = TransportType.TUYA_LAN,
                appChildLock = true,
                cooldownMs = 0L,
                capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W),
            ),
        )
        val stateFlow = MutableStateFlow<SmartDeviceState?>(
            SmartDeviceState(5L, online = true, powerOn = true, activePowerW = 90.0, lastSeenEpochMs = now, confirmationSource = StateConfirmationSource.READBACK_CONFIRMED),
        )
        val smartRepo = object : SmartHomeRepository {
            override fun observeIotDevice(id: Long) = devFlow
            override fun observeIotDeviceState(deviceId: Long) = stateFlow
            override suspend fun getIotDevice(id: Long) = devFlow.value
            override suspend fun saveIotDevice(device: SmartDevice): Long { devFlow.value = device; return device.id }
            override suspend fun getIotDeviceState(deviceId: Long) = stateFlow.value
            override suspend fun saveIotDeviceState(state: SmartDeviceState) { stateFlow.value = state }
        }
        val devRepo = object : DeviceRepository {
            override fun observeDevices(): Flow<List<PairedDevice>> = flowOf(emptyList())
            override fun observeDevice(id: Long): Flow<PairedDevice?> = flowOf(null)
            override suspend fun getDevice(id: Long): PairedDevice? = null
            override suspend fun savePairedDevice(device: PairedDevice) = com.remoteplus.core.database.SaveDeviceResult.Saved(1L)
            override suspend fun deleteDevice(id: Long) = true
        }
        val tuya = object : DeviceTransport {
            override val transportType = TransportType.TUYA_LAN
            override suspend fun readState(device: SmartDevice, previousState: SmartDeviceState?) = Result.success(stateFlow.value!!)
            override suspend fun execute(device: SmartDevice, command: UniversalCommand, previousState: SmartDeviceState?) =
                UniversalDispatchResult(UniversalDispatchStatus.CONFIRMED, "Confirmed OFF", device.universalId, device.name, stateFlow.value!!.copy(powerOn = false))
        }
        val engine = EnergyEngine(smartRepo, clockMs = { now })
        val dispatcher = UniversalDeviceDispatcher(smartRepo, devRepo, UniversalDeviceCatalog({ null }), IrDispatcher(object : IrTransport {
            override fun capabilities() = com.remoteplus.core.model.IrCapabilities.Ready(emptyList())
            override fun transmit(frame: com.remoteplus.core.model.IrFrame) {}
        }), engine, listOf(tuya), clockMs = { now })

        val vm = SmartPlugDetailViewModel(5L, smartRepo, testPrefsRepo(), dispatcher, engine)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.togglePower(authenticatedUnlock = false)
        advanceUntilIdle()
        assertEquals(UniversalDispatchStatus.LOCKED, vm.uiState.value.lastResult?.status)

        vm.togglePower(authenticatedUnlock = true)
        advanceUntilIdle()
        assertEquals(UniversalDispatchStatus.CONFIRMED, vm.uiState.value.lastResult?.status)
        collectJob.cancel()
    }
}
