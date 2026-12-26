package com.remoteplus.feature.remote

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.IrTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AcRemoteViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeTransport : IrTransport {
        val frames = mutableListOf<IrFrame>()
        override fun capabilities(): IrCapabilities = IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))
        override fun transmit(frame: IrFrame) {
            frames.add(frame)
        }
    }

    private class FakeAcRepo(initial: PairedDevice) : DeviceRepository {
        val deviceFlow = MutableStateFlow(initial)
        var duplicated: PairedDevice? = null
        var deleted = false
        var desired: DesiredAcState? = null
        val receipts = mutableListOf<CommandReceipt>()
        override fun observeDevices(): Flow<List<PairedDevice>> = MutableStateFlow(listOf(deviceFlow.value))
        override fun observeDevice(id: Long): Flow<PairedDevice?> = deviceFlow
        override suspend fun getDevice(id: Long): PairedDevice? = if (!deleted && id == deviceFlow.value.id) deviceFlow.value else null
        override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult = SaveDeviceResult.Saved(1L)
        override suspend fun deleteDevice(id: Long): Boolean {
            if (id == deviceFlow.value.id) {
                deleted = true
                return true
            }
            return false
        }
        override suspend fun setDeviceFavorite(id: Long, isFavorite: Boolean): Boolean {
            deviceFlow.value = deviceFlow.value.copy(isFavorite = isFavorite)
            return true
        }
        override suspend fun updateDeviceMetadata(id: Long, name: String, room: String): Boolean {
            deviceFlow.value = deviceFlow.value.copy(name = name, room = room)
            return true
        }
        override suspend fun updateDeviceProfile(id: Long, profileId: String, model: String, protocolLabel: String): Boolean {
            deviceFlow.value = deviceFlow.value.copy(profileId = profileId, model = model, protocolLabel = protocolLabel)
            return true
        }
        override suspend fun duplicateDevice(id: Long, newPairingId: String, copySuffix: String): SaveDeviceResult {
            duplicated = deviceFlow.value.copy(id = 99L, pairingId = newPairingId, name = "${deviceFlow.value.name} ($copySuffix)")
            return SaveDeviceResult.Saved(99L)
        }
        override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = desired
        override suspend fun saveDesiredAcState(state: DesiredAcState) {
            desired = state
        }
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) {
            receipts.add(receipt)
        }
    }

    @Test
    fun `stepping temperature encodes full state dispatches once and saves desired state`() = runTest(dispatcher) {
        val ac = PairedDevice(
            id = 5L,
            pairingId = "pair-ac-lg",
            profileId = "ac-lg-standard-28",
            brand = "LG",
            model = "Split AC",
            name = "Bedroom AC",
            room = "Bedroom",
            createdAtEpochMs = 1L,
            category = DeviceCategory.AC,
        )
        val repo = FakeAcRepo(ac)
        val transport = FakeTransport()
        val vm = AcRemoteViewModel(
            deviceId = 5L,
            repository = repo,
            dispatcher = IrDispatcher(transport, dispatcher),
            encodeAcState = { _, st ->
                NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(8_500, 4_250, 550)), 0x880092B + st.temperatureC)
            },
            ioDispatcher = dispatcher,
        )
        advanceUntilIdle()

        vm.stepTemperature(-2)
        advanceUntilIdle()

        val ready = vm.uiState.value as AcRemoteUiState.Ready
        assertEquals(22, ready.desired.temperatureC)
        assertTrue(ready.desired.powerOn)
        assertEquals(IrSendReceipt.SENT_UNVERIFIED, ready.lastReceipt?.receipt)
        assertEquals(1, transport.frames.size)
        assertEquals(22, repo.desired?.temperatureC)
        assertEquals(1, repo.receipts.size)

        vm.togglePower(false)
        advanceUntilIdle()
        assertEquals(false, (vm.uiState.value as AcRemoteUiState.Ready).desired.powerOn)
        assertEquals(2, transport.frames.size)
    }

    @Test
    fun `resolves all new ac protocols enforces capabilities and supports device management`() = runTest(dispatcher) {
        val protocolCases = listOf(
            "ac-daikin-arc433" to AcProtocol.DAIKIN_ARC,
            "ac-gree-64" to AcProtocol.GREE_64BIT,
            "ac-panasonic-ac" to AcProtocol.PANASONIC_AC,
            "ac-mitsubishi-144" to AcProtocol.MITSUBISHI_144,
            "ac-sharp-ac" to AcProtocol.SHARP_AC,
            "ac-samsung-ac" to AcProtocol.SAMSUNG_AC,
            "ac-tcl-112" to AcProtocol.TCL_112,
        )
        for ((id, expected) in protocolCases) {
            assertEquals(expected, AcProtocol.fromProfileId(id))
        }

        // LG AC rejects Timer (unsupported by LG_28BIT)
        val lgAc = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual Inverter", "LG AC", "Living Room", 1L, category = DeviceCategory.AC)
        val lgRepo = FakeAcRepo(lgAc)
        val lgTransport = FakeTransport()
        val lgVm = AcRemoteViewModel(1L, lgRepo, IrDispatcher(lgTransport, dispatcher), { _, _ -> NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(8_500, 4_250))) }, dispatcher)
        advanceUntilIdle()
        lgVm.setTimerMinutes(60)
        advanceUntilIdle()
        assertNotNull((lgVm.uiState.value as AcRemoteUiState.Ready).errorBanner)
        assertEquals(0, lgTransport.frames.size)

        // Coolix toggleSwing emits SWING_V trigger
        val coolixAc = PairedDevice(2L, "p2", "ac-midea-coolix", "Midea", "Coolix", "Midea AC", "Bedroom", 1L, category = DeviceCategory.AC)
        val triggers = mutableListOf<AcCommandTrigger>()
        val coolixTransport = FakeTransport()
        val coolixVm = AcRemoteViewModel(
            2L,
            FakeAcRepo(coolixAc),
            IrDispatcher(coolixTransport, dispatcher),
            { _, st ->
                triggers.add(st.trigger)
                NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(4_500, 4_500)))
            },
            dispatcher,
        )
        advanceUntilIdle()
        coolixVm.toggleSwing()
        advanceUntilIdle()
        assertEquals(listOf(AcCommandTrigger.SWING_V), triggers)

        // Daikin AC supports Quiet + Timer, rejects Sleep; verify device actions
        val daikinAc = PairedDevice(3L, "p3", "ac-daikin-arc433", "Daikin", "ARC433", "Daikin AC", "Bedroom", 1L, category = DeviceCategory.AC)
        val daikinRepo = FakeAcRepo(daikinAc)
        val daikinTransport = FakeTransport()
        val daikinVm = AcRemoteViewModel(
            3L,
            daikinRepo,
            IrDispatcher(daikinTransport, dispatcher),
            { _, _ -> NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(3_500, 1_750))) },
            dispatcher,
        )
        advanceUntilIdle()
        daikinVm.toggleSleep()
        advanceUntilIdle()
        assertNotNull((daikinVm.uiState.value as AcRemoteUiState.Ready).errorBanner)
        assertEquals(0, daikinTransport.frames.size)

        daikinVm.toggleQuiet()
        advanceUntilIdle()
        daikinVm.setTimerMinutes(60)
        advanceUntilIdle()
        assertEquals(2, daikinTransport.frames.size)
        assertNull((daikinVm.uiState.value as AcRemoteUiState.Ready).errorBanner)
        assertEquals(60, (daikinVm.uiState.value as AcRemoteUiState.Ready).desired.timerMinutes)
        assertTrue((daikinVm.uiState.value as AcRemoteUiState.Ready).desired.quietMode)

        daikinVm.toggleFavorite()
        advanceUntilIdle()
        assertTrue((daikinVm.uiState.value as AcRemoteUiState.Ready).device.isFavorite)
        daikinVm.renameDevice("Master Bedroom AC", "Master Bedroom")
        advanceUntilIdle()
        assertEquals("Master Bedroom AC", (daikinVm.uiState.value as AcRemoteUiState.Ready).device.name)
        daikinVm.duplicateDevice()
        advanceUntilIdle()
        assertEquals("Master Bedroom AC (Copy)", daikinRepo.duplicated?.name)

        var deletedCount = 0
        val job = launch { daikinVm.deletedEvents.collect { deletedCount++ } }
        daikinVm.deleteDevice()
        advanceUntilIdle()
        job.cancel()
        assertEquals(1, deletedCount)
    }

    @Test
    fun `lg standard 28-bit supports eco and quiet state transitions without silent rejection`() = runTest(dispatcher) {
        val lgAc = PairedDevice(10L, "p10", "ac-lg-standard-28", "LG", "Split AC", "AC LG", "Kamar", 1L, category = DeviceCategory.AC)
        val lgRepo = FakeAcRepo(lgAc)
        val lgTransport = FakeTransport()
        val triggers = mutableListOf<AcCommandTrigger>()
        val vm = AcRemoteViewModel(
            10L,
            lgRepo,
            IrDispatcher(lgTransport, dispatcher),
            { _, st ->
                triggers.add(st.trigger)
                NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(8_500, 4_250)), packetWord = 0x88C7D00)
            },
            dispatcher,
        )
        advanceUntilIdle()

        vm.toggleEco()
        advanceUntilIdle()
        val afterEco = vm.uiState.value as AcRemoteUiState.Ready
        assertNull("LG_28BIT Eco must be supported, got: ${afterEco.errorBanner}", afterEco.errorBanner)
        assertTrue(afterEco.desired.ecoMode)
        assertEquals(AcMode.COOL, afterEco.desired.mode)
        assertEquals(listOf(AcCommandTrigger.ECO), triggers)

        vm.toggleQuiet()
        advanceUntilIdle()
        val afterQuiet = vm.uiState.value as AcRemoteUiState.Ready
        assertTrue(afterQuiet.desired.quietMode)
        assertEquals(listOf(AcCommandTrigger.ECO, AcCommandTrigger.QUIET), triggers)

        // Setting Eco level 60% & 40% propagates cleanly and switching variant preserves name & room
        vm.setEcoLevel(60)
        advanceUntilIdle()
        assertEquals(60, (vm.uiState.value as AcRemoteUiState.Ready).desired.ecoLevelPct)

        vm.selectMode(AcMode.DRY)
        advanceUntilIdle()
        assertEquals(false, (vm.uiState.value as AcRemoteUiState.Ready).desired.ecoMode)

        vm.switchProfileVariant("ac-lg-esaver-28", "Split AC e-Saver", "LG AC e-Saver (28-bit)")
        advanceUntilIdle()
        val switched = vm.uiState.value as AcRemoteUiState.Ready
        assertEquals("AC LG", switched.device.name)
        assertEquals("Kamar", switched.device.room)
        assertEquals(AcProtocol.LG_ESAVER_28BIT, switched.desired.protocol)
    }

    @Test
    fun `samsung ac emits extended power triggers on off-to-on transitions and full state while on`() = runTest(dispatcher) {
        val samsungAc = PairedDevice(20L, "p20", "ac-samsung-ar09", "Samsung", "AR-Series", "AC Samsung", "Kamar", 1L, category = DeviceCategory.AC)
        val repo = FakeAcRepo(samsungAc)
        val transport = FakeTransport()
        val recorded = mutableListOf<Pair<Boolean, AcCommandTrigger>>()
        val vm = AcRemoteViewModel(
            20L,
            repo,
            IrDispatcher(transport, dispatcher),
            { _, st ->
                recorded.add(st.powerOn to st.trigger)
                NativeEncodeResult.Ready(IrFrame(38_000, intArrayOf(690, 17_844, 3_086, 8_864)), packetWord = recorded.size)
            },
            dispatcher,
        )
        advanceUntilIdle()

        // While OFF, stepping temperature transitions OFF -> ON and must emit POWER_ON
        vm.stepTemperature(-1)
        advanceUntilIdle()
        // While already ON, stepping temperature must emit FULL_STATE
        vm.stepTemperature(-1)
        advanceUntilIdle()
        // Powering OFF must emit POWER_OFF
        vm.togglePower(false)
        advanceUntilIdle()
        // Powering ON must emit POWER_ON
        vm.togglePower(true)
        advanceUntilIdle()

        assertEquals(
            listOf(
                true to AcCommandTrigger.POWER_ON,
                true to AcCommandTrigger.FULL_STATE,
                false to AcCommandTrigger.POWER_OFF,
                true to AcCommandTrigger.POWER_ON,
            ),
            recorded,
        )
        assertEquals(4, transport.frames.size)
    }

    @Test
    fun `ac protocol resolve maps samsung oem and opaque catalog keys without falling back to lg`() {
        assertEquals(
            AcProtocol.COOLIX_24BIT,
            AcProtocol.resolve("ac-samsung-coolix-oem", "Samsung", "Split AC HQ / RG10A OEM (Coolix 24-bit x2)", ""),
        )
        assertEquals(
            AcProtocol.COOLIX_24BIT,
            AcProtocol.resolve("smarthomehub_smartir:e047c346654e", "Samsung", "AR**TSHQBURN [SmartIR #1405]", "Broadlink-IR"),
        )
        assertEquals(
            AcProtocol.KELVINATOR_64,
            AcProtocol.resolve("ac-samsung-kelvinator-oem", "Samsung", "Split AC TSHGAWK OEM (Kelvinator 64-bit Dual)", ""),
        )
        assertEquals(
            AcProtocol.KELVINATOR_64,
            AcProtocol.resolve("smarthomehub_smartir:b5f31f438f30", "Samsung", "AR**TSHGAWK [SmartIR #1402]", "Broadlink-IR"),
        )
        assertEquals(
            AcProtocol.MIDEA_48,
            AcProtocol.resolve("ac-samsung-midea-oem", "Samsung", "Split AC Midea OEM (48-bit Dual)", ""),
        )
        assertEquals(
            AcProtocol.SAMSUNG_AC,
            AcProtocol.resolve("lucaslhm_flipper_irdb:b71ae6e9aca7", "Samsung", "AR13TYHZCWKN", "Raw"),
        )
        assertEquals(
            AcProtocol.SAMSUNG_AC,
            AcProtocol.resolve("ac-samsung-ar09", "Samsung", "Digital Inverter / AR-Series", ""),
        )
    }
}
