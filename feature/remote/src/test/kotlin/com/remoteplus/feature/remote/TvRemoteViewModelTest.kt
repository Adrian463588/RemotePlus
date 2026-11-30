package com.remoteplus.feature.remote

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.IrTransport
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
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
class TvRemoteViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun sendsSupportedProfileActionAndReportsSentUnverifiedReceipt() = runTest(dispatcher) {
        val transmitted = mutableListOf<IrFrame>()
        val repo = InMemoryRepo(
            PairedDevice(
                id = 1L,
                pairingId = "p1",
                profileId = "tv-continental-edison-celd55sqldv24b6",
                brand = "Continental Edison",
                model = "CELD55SQLDV24B6",
                name = "Living Room TV",
                room = "Living Room",
                createdAtEpochMs = 1L,
            ),
        )
        val catalog = createCatalog(
            IrProfileDecodeResult.Ready(
                listOf(
                    DecodedIrSignal("Power", sampleFrame),
                    DecodedIrSignal("Vol_up", sampleFrame),
                ),
            ),
        )
        val irDispatcher = IrDispatcher(
            transport = object : IrTransport {
                override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
                override fun transmit(frame: IrFrame) {
                    transmitted.add(frame)
                }
            },
            workerDispatcher = dispatcher,
        )

        val vm = TvRemoteViewModel(1L, repo, catalog, irDispatcher, dispatcher)
        advanceUntilIdle()

        val ready = vm.uiState.value as TvRemoteUiState.Ready
        val volUp = checkNotNull(ready.profile.findSignal(TvAction.VOL_UP))
        vm.sendSignal(volUp)
        advanceUntilIdle()

        val after = vm.uiState.value as TvRemoteUiState.Ready
        assertEquals(RemoteSessionReceipt("Vol_up", IrSendReceipt.SENT_UNVERIFIED), after.lastReceipt)
        assertEquals(1, transmitted.size)
    }

    @Test
    fun missingDeviceOrBridgeErrorProducesExplicitErrorState() = runTest(dispatcher) {
        val repo = InMemoryRepo(null)
        val catalog = createCatalog(IrProfileDecodeResult.BridgeUnavailable)
        val irDispatcher = IrDispatcher(
            object : IrTransport {
                override fun capabilities() = IrCapabilities.NoEmitter
                override fun transmit(frame: IrFrame) = Unit
            },
            dispatcher,
        )

        val missingVm = TvRemoteViewModel(99L, repo, catalog, irDispatcher, dispatcher)
        advanceUntilIdle()
        assertEquals(TvRemoteUiState.MissingDevice, missingVm.uiState.value)

        val repoWithDevice = InMemoryRepo(
            PairedDevice(
                id = 2L,
                pairingId = "p2",
                profileId = "tv-sanyo-ds32224",
                brand = "Sanyo",
                model = "DS32224",
                name = "Bedroom TV",
                room = "Bedroom",
                createdAtEpochMs = 1L,
            ),
        )
        val bridgeErrorVm = TvRemoteViewModel(2L, repoWithDevice, catalog, irDispatcher, dispatcher)
        advanceUntilIdle()
        assertTrue(bridgeErrorVm.uiState.value is TvRemoteUiState.ProfileError)
        assertTrue((bridgeErrorVm.uiState.value as TvRemoteUiState.ProfileError).bridgeUnavailable)
    }

    private fun createCatalog(decodeResult: IrProfileDecodeResult): BundledTvCatalog {
        val assetsDir = listOf(
            File("app/src/main/assets"),
            File("../app/src/main/assets"),
            File("../../app/src/main/assets"),
        ).first { it.isDirectory }
        return BundledTvCatalog(
            readAssetBytes = { path -> File(assetsDir, path).readBytes() },
            decodeProfileBytes = { decodeResult },
        )
    }

    private class InMemoryRepo(initial: PairedDevice?) : DeviceRepository {
        private val flow = MutableStateFlow(listOfNotNull(initial))
        override fun observeDevices(): Flow<List<PairedDevice>> = flow
        override fun observeDevice(id: Long): Flow<PairedDevice?> =
            flow.map { list -> list.firstOrNull { it.id == id } }

        override suspend fun getDevice(id: Long): PairedDevice? = flow.value.firstOrNull { it.id == id }
        override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
        override suspend fun deleteDevice(id: Long): Boolean = true
    }
}
