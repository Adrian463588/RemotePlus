package com.remoteplus.feature.devices

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ManualIrLabViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeTransport(var caps: IrCapabilities) : IrTransport {
        val sent = mutableListOf<IrFrame>()
        override fun capabilities(): IrCapabilities = caps
        override fun transmit(frame: IrFrame) {
            sent.add(frame)
        }
    }

    private class InMemoryLabRepo : DeviceRepository {
        val customProfiles = MutableStateFlow<List<CustomProfile>>(emptyList())
        val savedDevices = MutableStateFlow<List<PairedDevice>>(emptyList())
        val receipts = mutableListOf<CommandReceipt>()
        private var nextId = 1L

        override fun observeDevices(): Flow<List<PairedDevice>> = savedDevices
        override fun observeDevice(id: Long): Flow<PairedDevice?> = savedDevices.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getDevice(id: Long): PairedDevice? = savedDevices.value.firstOrNull { it.id == id }
        override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult {
            val saved = device.copy(id = nextId++)
            savedDevices.value = savedDevices.value + saved
            return SaveDeviceResult.Saved(saved.id)
        }
        override suspend fun deleteDevice(id: Long): Boolean = true
        override suspend fun saveCustomProfile(profile: CustomProfile) {
            customProfiles.value = customProfiles.value + profile
        }
        override fun observeCustomProfiles(): Flow<List<CustomProfile>> = customProfiles
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) {
            receipts.add(receipt)
        }
    }

    @Test
    fun `disjoint carrier ranges reject gap frequency and preserve local waveform preview`() = runTest(testDispatcher) {
        val disjointCaps = IrCapabilities.Ready(
            listOf(CarrierRange(30_000, 34_000), CarrierRange(38_000, 40_000)),
        )
        val transport = FakeTransport(disjointCaps)
        val repo = InMemoryLabRepo()
        val vm = ManualIrLabViewModel(
            catalog = UniversalDeviceCatalog(
                readAssetBytes = { "# stub".toByteArray() },
                decodeProfileBytes = { IrProfileDecodeResult.Rejected },
            ),
            dispatcher = IrDispatcher(transport, testDispatcher),
            repository = repo,
            probeCapabilities = { disjointCaps },
            encodeManual = { proto, carrier, _, _, _ ->
                if (carrier in 10_000..1_000_000) {
                    NativeEncodeResult.Ready(IrFrame(carrier, intArrayOf(9_000, 4_500, 560)))
                } else {
                    NativeEncodeResult.Rejected
                }
            },
        )
        advanceUntilIdle()
        vm.selectTab(IrLabTab.ADVANCED)

        // 36 kHz lies in gap between [30-34k] and [38-40k], must reject transmit while rendering preview.
        vm.onCarrierHzChange(36_000)
        assertFalse(vm.uiState.value.carrierSupportedByHardware)
        assertFalse(vm.uiState.value.canSendAdvancedTest)
        assertNotNull(vm.uiState.value.encodedWaveform)

        // 38 kHz is inside [38-40k], permits single explicit transmit and Room custom save.
        vm.onCarrierHzChange(38_000)
        assertTrue(vm.uiState.value.canSendAdvancedTest)
        vm.sendAdvancedTest()
        advanceUntilIdle()
        assertEquals(IrSendReceipt.SENT_UNVERIFIED, vm.uiState.value.advancedLastReceipt)
        assertEquals(1, transport.sent.size)

        vm.onSaveNameChange("Sony VCR Lab")
        vm.onSaveRoomChange("Studio")
        vm.saveCurrentSignalAsCustomRemote()
        advanceUntilIdle()
        assertEquals(1, repo.customProfiles.value.size)
        assertEquals("Sony VCR Lab", repo.savedDevices.value.single().name)
    }

    @Test
    fun `easy mode enforces cooldown and max 20 tests per session`() = runTest(testDispatcher) {
        val readyCaps = IrCapabilities.Ready(listOf(CarrierRange(30_000, 60_000)))
        val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))
        val transport = FakeTransport(readyCaps)
        val repo = InMemoryLabRepo()
        val sampleCatalog = UniversalDeviceCatalog(
            readAssetBytes = { _ -> ByteArray(0) },
            decodeProfileBytes = { IrProfileDecodeResult.Rejected },
        )
        val vm = ManualIrLabViewModel(
            catalog = sampleCatalog,
            dispatcher = IrDispatcher(transport, testDispatcher),
            repository = repo,
            probeCapabilities = { readyCaps },
            encodeManual = { _, carrier, _, _, _ -> NativeEncodeResult.Ready(IrFrame(carrier, sampleFrame.copyTimingsUs())) },
            tickDelayMs = 200L,
        )
        vm.selectEasyCategory(DeviceCategory.AC)
        advanceUntilIdle()

        repeat(RemoteTimeouts.IR_LAB_MAX_SESSION_TESTS) {
            assertTrue(vm.uiState.value.canSendEasyTest)
            vm.sendEasyCandidateTest()
            advanceTimeBy(RemoteTimeouts.IR_LAB_COOLDOWN_MS + 200L)
            advanceUntilIdle()
        }
        assertTrue(vm.uiState.value.easySessionExhausted)
        assertFalse(vm.uiState.value.canSendEasyTest)
    }
}
