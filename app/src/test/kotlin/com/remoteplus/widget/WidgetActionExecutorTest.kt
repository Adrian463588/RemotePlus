package com.remoteplus.widget

import android.content.Context
import android.content.SharedPreferences
import com.remoteplus.core.ai.AssistantIntentRouter
import com.remoteplus.core.ai.RemoteToolExecutor
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.DeviceTransport
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import com.remoteplus.core.model.UniversalDispatchStatus
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetActionExecutorTest {

    private class RecordingIrTransport : IrTransport {
        val frames = mutableListOf<IrFrame>()
        override fun capabilities(): IrCapabilities =
            IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))

        override fun transmit(frame: IrFrame) {
            frames += frame
        }
    }

    private class FakeDeviceRepo(
        initial: List<PairedDevice>,
        private val customProfiles: Map<String, CustomProfile> = emptyMap(),
    ) : DeviceRepository {
        private val devices = MutableStateFlow(initial)
        private val acStates = MutableStateFlow<Map<Long, DesiredAcState>>(emptyMap())
        val receipts = mutableListOf<CommandReceipt>()

        override fun observeDevices(): Flow<List<PairedDevice>> = devices
        override fun observeDevice(id: Long): Flow<PairedDevice?> = devices.map { it.firstOrNull { d -> d.id == id } }
        override suspend fun getDevice(id: Long): PairedDevice? = devices.value.firstOrNull { it.id == id }
        override suspend fun getCustomProfile(profileId: String): CustomProfile? = customProfiles[profileId]
        override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult {
            devices.value = devices.value.filterNot { it.id == device.id } + device
            return SaveDeviceResult.Saved(device.id)
        }
        override suspend fun deleteDevice(id: Long): Boolean {
            devices.value = devices.value.filterNot { it.id == id }
            return true
        }
        override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = acStates.value[deviceId]
        override suspend fun saveDesiredAcState(state: DesiredAcState) {
            acStates.value = acStates.value + (state.deviceId to state)
        }
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) {
            receipts += receipt
        }
    }

    private class FakeSmartRepo(
        initialIot: List<SmartDevice>,
        initialStates: Map<Long, SmartDeviceState> = emptyMap(),
    ) : SmartHomeRepository {
        private val iotFlow = MutableStateFlow(initialIot)
        private val states = initialStates.toMutableMap()
        override fun observeIotDevices(): Flow<List<SmartDevice>> = iotFlow
        override suspend fun getIotDevice(id: Long): SmartDevice? = iotFlow.value.firstOrNull { it.id == id }
        override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = states[deviceId]
        override suspend fun saveIotDeviceState(state: SmartDeviceState) {
            states[state.deviceId] = state
        }
    }

    private class FakeTuyaTransport : DeviceTransport {
        override val transportType = TransportType.TUYA_LAN
        val executedCommands = mutableListOf<UniversalCommand>()
        var failOffline = false

        override suspend fun readState(
            device: SmartDevice,
            previousState: SmartDeviceState?,
        ): Result<SmartDeviceState> {
            if (failOffline) return Result.failure(IllegalStateException("LAN device unreachable"))
            return Result.success(
                (previousState ?: SmartDeviceState(deviceId = device.id)).copy(
                    online = true,
                    powerOn = previousState?.powerOn ?: true,
                    activePowerW = 42.5,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                ),
            )
        }

        override suspend fun execute(
            device: SmartDevice,
            command: UniversalCommand,
            previousState: SmartDeviceState?,
        ): UniversalDispatchResult {
            executedCommands += command
            if (failOffline) {
                return UniversalDispatchResult(
                    status = UniversalDispatchStatus.OFFLINE,
                    message = "${device.name} unreachable",
                    targetUniversalId = device.universalId,
                    deviceName = device.name,
                )
            }
            val nextPower = when (command.action) {
                UniversalActionType.POWER_ON -> true
                UniversalActionType.POWER_OFF -> false
                UniversalActionType.SET_BRIGHTNESS -> true
                else -> previousState?.powerOn ?: false
            }
            val nextBright = if (command.action == UniversalActionType.SET_BRIGHTNESS) {
                command.intParam
            } else {
                previousState?.brightnessPct
            }
            val nextState = (previousState ?: SmartDeviceState(deviceId = device.id)).copy(
                online = true,
                powerOn = nextPower,
                brightnessPct = nextBright,
                activePowerW = if (nextPower) 18.2 else 0.0,
                confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
            )
            return UniversalDispatchResult(
                status = UniversalDispatchStatus.CONFIRMED,
                message = "OK",
                targetUniversalId = device.universalId,
                deviceName = device.name,
                confirmedState = nextState,
            )
        }
    }

    @Test
    fun `AC widget controls emit real IR frames and cycle power temperature and mode`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val lgAc = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "LG AC Bedroom", "Bedroom", 1L, category = DeviceCategory.AC)
        val irTransport = RecordingIrTransport()
        val devRepo = FakeDeviceRepo(listOf(lgAc))
        val smartRepo = FakeSmartRepo(emptyList())
        var nowMs = 10_000L
        var reqCounter = 0
        val executor = buildExecutor(devRepo, smartRepo, irTransport, FakeTuyaTransport(), { nowMs }, { "req-${++reqCounter}" }, testDispatcher)

        val powerOn = executor.executeRemoteAction("ir:1", WidgetRemoteAction.AC_POWER_TOGGLE)
        assertTrue(powerOn.isSuccess)
        assertTrue(powerOn.snapshot.isPoweredOn)
        assertTrue(powerOn.feedbackText.contains("LG AC Bedroom"))
        assertTrue(powerOn.feedbackText.contains("(IR)"))
        assertEquals(1, irTransport.frames.size)

        nowMs += 2_000L
        val tempDown = executor.executeRemoteAction("ir:1", WidgetRemoteAction.AC_TEMP_DOWN)
        assertTrue(tempDown.isSuccess)
        assertEquals(23, devRepo.getDesiredAcState(1L)?.temperatureC)
        assertTrue(tempDown.snapshot.stateSummary.startsWith("23°C"))

        nowMs += 2_000L
        val modeNext = executor.executeRemoteAction("ir:1", WidgetRemoteAction.AC_MODE_NEXT)
        assertTrue(modeNext.isSuccess)
        assertEquals(AcMode.HEAT, devRepo.getDesiredAcState(1L)?.mode)
        assertEquals(3, irTransport.frames.size)
    }

    @Test
    fun `TV smart plug and bulb widgets dispatch real IR and LAN commands and enforce child lock`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val tv = PairedDevice(2L, "p2", "samsung-tv-bn59", "Samsung", "Smart TV", "Living Room TV", "Living Room", 1L, category = DeviceCategory.TV)
        val plug = SmartDevice(
            id = 5L,
            homeId = 1L,
            externalId = "plug-5",
            name = "Desk Plug",
            room = "Study",
            brand = "Tuya",
            model = "Plug",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.ENERGY_POWER_W),
        )
        val lockedPlug = plug.copy(id = 6L, externalId = "plug-6", name = "Pump", appChildLock = true)
        val bulb = SmartDevice(
            id = 7L,
            homeId = 1L,
            externalId = "bulb-7",
            name = "Bedroom Bulb",
            room = "Bedroom",
            brand = "Tuya",
            model = "RGB",
            category = DeviceCategory.SMART_BULB,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER, DeviceCapability.BRIGHTNESS),
        )
        val irTransport = RecordingIrTransport()
        val tuya = FakeTuyaTransport()
        val tvProfile = CustomProfile(
            profileId = "samsung-tv-bn59",
            name = "Samsung TV",
            room = "Living Room",
            category = DeviceCategory.TV,
            signals = listOf("Power", "Mute", "Vol_up", "Vol_down", "Ch_up", "Ch_down").map { key ->
                CustomRemoteSignal(
                    name = key,
                    protocol = ManualProtocol.SAMSUNG32,
                    carrierHz = 38_000,
                    addressHex = "07",
                    commandHex = "02",
                    timingsUs = listOf(4500, 4500, 560, 1690),
                )
            },
        )
        val devRepo = FakeDeviceRepo(listOf(tv), mapOf("samsung-tv-bn59" to tvProfile))
        val smartRepo = FakeSmartRepo(
            listOf(plug, lockedPlug, bulb),
            mapOf(5L to SmartDeviceState(5L, online = true, powerOn = false, activePowerW = 0.0)),
        )
        var nowMs = 20_000L
        var reqCounter = 0
        val executor = buildExecutor(devRepo, smartRepo, irTransport, tuya, { nowMs }, { "req-${++reqCounter}" }, testDispatcher)

        // TV Power & Vol Up
        val tvPower = executor.executeRemoteAction("ir:2", WidgetRemoteAction.TV_POWER)
        assertTrue(tvPower.isSuccess)
        assertEquals(1, irTransport.frames.size)
        assertTrue(tvPower.feedbackText.contains("(IR)"))

        // LAN Plug Toggle -> turns ON
        val plugRes = executor.executeRemoteAction("iot:5", WidgetRemoteAction.IOT_POWER_TOGGLE)
        assertTrue(plugRes.isSuccess)
        assertTrue(plugRes.snapshot.isPoweredOn)
        assertTrue(plugRes.feedbackText.contains("(LAN)"))
        assertEquals(UniversalActionType.POWER_ON, tuya.executedCommands.last().action)

        // Locked Plug must stay blocked (App Child Lock never bypassed)
        val lockRes = executor.executeRemoteAction("iot:6", WidgetRemoteAction.IOT_POWER_TOGGLE)
        assertFalse(lockRes.isSuccess)
        assertTrue(lockRes.feedbackText.contains("Child Lock"))

        // Bulb brightness preset 60%
        nowMs += 2_000L
        val bulbRes = executor.executeRemoteAction("iot:7", WidgetRemoteAction.BULB_BRIGHTNESS_60)
        assertTrue(bulbRes.isSuccess)
        assertTrue(bulbRes.snapshot.stateSummary.contains("60%"))
        assertEquals(UniversalActionType.SET_BRIGHTNESS, tuya.executedCommands.last().action)
        assertEquals(60, tuya.executedCommands.last().intParam)
    }

    @Test
    fun `AI widget executes both IR and LAN prompts end-to-end and returns affected device id`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val lgAc = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual", "LG AC Bedroom", "Bedroom", 1L, category = DeviceCategory.AC)
        val plug = SmartDevice(
            id = 5L,
            homeId = 1L,
            externalId = "plug-5",
            name = "Desk Smart Plug",
            room = "Study",
            brand = "Tuya",
            model = "Plug",
            category = DeviceCategory.SMART_PLUG,
            transportType = TransportType.TUYA_LAN,
            capabilities = setOf(DeviceCapability.POWER),
        )
        val irTransport = RecordingIrTransport()
        val tuya = FakeTuyaTransport()
        val devRepo = FakeDeviceRepo(listOf(lgAc))
        val smartRepo = FakeSmartRepo(listOf(plug), mapOf(5L to SmartDeviceState(5L, online = true, powerOn = false)))
        var nowMs = 30_000L
        var reqCounter = 0
        val executor = buildExecutor(devRepo, smartRepo, irTransport, tuya, { nowMs }, { "req-${++reqCounter}" }, testDispatcher)

        val irAi = executor.executeAiPrompt("Turn on the LG AC Bedroom")
        assertTrue(irAi.isSuccess)
        assertEquals("ir:1", irAi.affectedUniversalId)
        assertTrue(irAi.statusText.contains("LG AC Bedroom"))
        assertTrue(irAi.statusText.contains("ON"))
        assertTrue(irAi.statusText.contains("(IR)"))
        assertEquals(1, irTransport.frames.size)

        nowMs += 2_000L
        val lanAi = executor.executeAiPrompt("Turn off desk smart plug")
        assertTrue(lanAi.isSuccess)
        assertEquals("iot:5", lanAi.affectedUniversalId)
        assertTrue(lanAi.statusText.contains("Desk Smart Plug"))
        assertTrue(lanAi.statusText.contains("OFF"))
        assertTrue(lanAi.statusText.contains("(LAN)"))
        assertEquals(UniversalActionType.POWER_OFF, tuya.executedCommands.last().action)

        val unmatched = executor.executeAiPrompt("Tell me a bedtime story")
        assertFalse(unmatched.isSuccess)
        assertNull(unmatched.affectedUniversalId)
    }

    @Test
    fun `WidgetPreferencesStore keeps multiple widget instances strictly isolated`() {
        val backingMap = mutableMapOf<String, Any?>()
        val fakePrefs = object : SharedPreferences {
            override fun getAll(): MutableMap<String, *> = backingMap
            override fun getString(key: String, defValue: String?) = backingMap[key] as? String ?: defValue
            override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
            override fun getInt(key: String, defValue: Int) = backingMap[key] as? Int ?: defValue
            override fun getLong(key: String, defValue: Long) = backingMap[key] as? Long ?: defValue
            override fun getFloat(key: String, defValue: Float) = backingMap[key] as? Float ?: defValue
            override fun getBoolean(key: String, defValue: Boolean) = backingMap[key] as? Boolean ?: defValue
            override fun contains(key: String) = backingMap.containsKey(key)
            override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
                override fun putString(k: String, v: String?) = apply { backingMap[k] = v }
                override fun putStringSet(k: String, v: MutableSet<String>?) = this
                override fun putInt(k: String, v: Int) = apply { backingMap[k] = v }
                override fun putLong(k: String, v: Long) = apply { backingMap[k] = v }
                override fun putFloat(k: String, v: Float) = apply { backingMap[k] = v }
                override fun putBoolean(k: String, v: Boolean) = apply { backingMap[k] = v }
                override fun remove(k: String) = apply { backingMap.remove(k) }
                override fun clear() = apply { backingMap.clear() }
                override fun commit() = true
                override fun apply() {}
            }
            override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        }
        val store = WidgetPreferencesStore(fakePrefs)
        store.setTargetUniversalId(101, "ir:1")
        store.setTargetUniversalId(102, "iot:5")
        assertEquals("ir:1", store.getTargetUniversalId(101))
        assertEquals("iot:5", store.getTargetUniversalId(102))
        assertEquals(listOf(101), store.findWidgetIdsForTarget(intArrayOf(101, 102), "ir:1"))

        store.clearWidget(101)
        assertNull(store.getTargetUniversalId(101))
        assertEquals("iot:5", store.getTargetUniversalId(102))
    }

    private fun buildExecutor(
        devRepo: DeviceRepository,
        smartRepo: SmartHomeRepository,
        irTransport: RecordingIrTransport,
        tuyaTransport: FakeTuyaTransport,
        clockMs: () -> Long,
        requestIdProvider: () -> String,
        testDispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ): WidgetActionExecutor {
        val irDispatcher = IrDispatcher(
            transport = irTransport,
            workerDispatcher = testDispatcher,
            clockMs = clockMs,
        )
        val catalog = UniversalDeviceCatalog(readAssetBytes = { null })
        val uniDisp = UniversalDeviceDispatcher(
            smartRepo = smartRepo,
            deviceRepo = devRepo,
            irCatalog = catalog,
            irDispatcher = irDispatcher,
            energyEngine = EnergyEngine(smartRepo),
            transports = listOf(tuyaTransport),
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(3200, 9800)), 0x880834F) },
            clockMs = clockMs,
        )
        val toolExecutor = RemoteToolExecutor(
            repository = devRepo,
            catalog = catalog,
            dispatcher = irDispatcher,
            smartRepo = smartRepo,
            universalDispatcher = uniDisp,
            encodeAcState = { _, _ -> NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(3200, 9800)), 0x880834F) },
            clockMs = clockMs,
        )
        return WidgetActionExecutor(
            deviceRepo = devRepo,
            smartRepo = smartRepo,
            dispatcher = uniDisp,
            intentRouter = AssistantIntentRouter(toolExecutor),
            clockMs = clockMs,
            requestIdProvider = requestIdProvider,
        )
    }
}
