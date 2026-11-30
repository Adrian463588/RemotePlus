package com.remoteplus.feature.remote

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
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

    private class FakeAcRepo(private val device: PairedDevice) : DeviceRepository {
        var desired: DesiredAcState? = null
        val receipts = mutableListOf<CommandReceipt>()
        override fun observeDevices(): Flow<List<PairedDevice>> = MutableStateFlow(listOf(device))
        override fun observeDevice(id: Long): Flow<PairedDevice?> = MutableStateFlow(device)
        override suspend fun getDevice(id: Long): PairedDevice? = if (id == device.id) device else null
        override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult = SaveDeviceResult.Saved(1L)
        override suspend fun deleteDevice(id: Long): Boolean = true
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
}
