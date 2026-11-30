package com.remoteplus.feature.remote

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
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

    @Test
    fun waterHeaterConfirmsPowerAndTempUpAndSupportsDeviceActions() = runTest(dispatcher) {
        val heater = PairedDevice(
            id = 7L,
            pairingId = "p-heater",
            profileId = "heater-delonghi-eco",
            brand = "DeLonghi",
            model = "Heater",
            name = "Bath Heater",
            room = "Bathroom",
            createdAtEpochMs = 1L,
            category = DeviceCategory.WATER_HEATER,
        )
        val repo = InMemoryRepo(heater)
        val assetRoots = listOf(
            File("core/remote/src/main/assets"),
            File("../core/remote/src/main/assets"),
            File("../../core/remote/src/main/assets"),
            File("app/src/main/assets"),
            File("../app/src/main/assets"),
            File("../../app/src/main/assets"),
        ).filter { it.isDirectory }
        val uCatalog = UniversalDeviceCatalog(
            readAssetBytes = { path -> assetRoots.map { File(it, path) }.firstOrNull(File::exists)?.readBytes() },
            decodeProfileBytes = {
                IrProfileDecodeResult.Ready(
                    listOf(
                        DecodedIrSignal("Power", sampleFrame),
                        DecodedIrSignal("Temp_up", sampleFrame),
                        DecodedIrSignal("Temp_dn", sampleFrame),
                    ),
                )
            },
        )
        val sent = mutableListOf<IrFrame>()
        val irDispatcher = IrDispatcher(
            object : IrTransport {
                override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
                override fun transmit(frame: IrFrame) {
                    sent.add(frame)
                }
            },
            dispatcher,
        )
        val vm = TvRemoteViewModel(
            deviceId = 7L,
            repository = repo,
            catalog = BundledTvCatalog(readAssetBytes = { null }),
            dispatcher = irDispatcher,
            ioDispatcher = dispatcher,
            universalCatalog = uCatalog,
        )
        advanceUntilIdle()

        val ready = vm.uiState.value as TvRemoteUiState.Ready
        val powerSig = ready.profile.findSignal(TvAction.POWER)!!
        val tempUpSig = ready.profile.findSignal(TvAction.TEMP_UP)!!
        val tempDnSig = ready.profile.findSignal(TvAction.TEMP_DOWN)!!

        // TEMP_DOWN sends immediately without confirmation dialog
        vm.requestSendSignal(tempDnSig)
        advanceUntilIdle()
        assertEquals(1, sent.size)
        assertNull((vm.uiState.value as TvRemoteUiState.Ready).pendingConfirmSignal)

        // POWER prompts and holds until confirmed
        vm.requestSendSignal(powerSig)
        assertNotNull((vm.uiState.value as TvRemoteUiState.Ready).pendingConfirmSignal)
        assertEquals(1, sent.size)
        vm.dismissPendingSignal()
        assertNull((vm.uiState.value as TvRemoteUiState.Ready).pendingConfirmSignal)
        assertEquals(1, sent.size)

        // TEMP_UP prompts and transmits after confirmPendingSignal()
        vm.requestSendSignal(tempUpSig)
        assertEquals(tempUpSig, (vm.uiState.value as TvRemoteUiState.Ready).pendingConfirmSignal)
        vm.confirmPendingSignal()
        advanceUntilIdle()
        assertNull((vm.uiState.value as TvRemoteUiState.Ready).pendingConfirmSignal)
        assertEquals(2, sent.size)

        vm.toggleFavorite()
        advanceUntilIdle()
        assertTrue((vm.uiState.value as TvRemoteUiState.Ready).device.isFavorite)
        vm.renameDevice("Guest Heater", "Guest Bath")
        advanceUntilIdle()
        assertEquals("Guest Heater", (vm.uiState.value as TvRemoteUiState.Ready).device.name)
        vm.duplicateDevice()
        advanceUntilIdle()
        assertEquals("Guest Heater (Copy)", repo.duplicated?.name)

        var deletedCount = 0
        val job = launch { vm.deletedEvents.collect { deletedCount++ } }
        vm.deleteDevice()
        advanceUntilIdle()
        job.cancel()
        assertEquals(1, deletedCount)
    }

    @Test
    fun customRemoteEditorSupportsAddRenameReorderRemoveResetAndExport() = runTest(dispatcher) {
        val customProfile = CustomProfile(
            profileId = "custom-abc",
            name = "Projector Custom",
            room = "Study",
            category = DeviceCategory.PROJECTOR,
            signals = listOf(
                CustomRemoteSignal("Power", ManualProtocol.NEC, 38_000, "00", "01", listOf(9_000, 4_500, 560)),
                CustomRemoteSignal("Menu", ManualProtocol.NEC, 38_000, "00", "02", listOf(9_000, 4_500, 560)),
            ),
        )
        val device = PairedDevice(11L, "p-custom", "custom-abc", "Custom IR", "NEC", "Projector Custom", "Study", 1L, category = DeviceCategory.PROJECTOR)
        val repo = InMemoryRepo(device, initialCustom = customProfile)
        val irDispatcher = IrDispatcher(
            object : IrTransport {
                override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
                override fun transmit(frame: IrFrame) = Unit
            },
            dispatcher,
        )
        val vm = TvRemoteViewModel(11L, repo, createCatalog(IrProfileDecodeResult.Rejected), irDispatcher, dispatcher)
        advanceUntilIdle()

        val initialReady = vm.uiState.value as TvRemoteUiState.Ready
        assertTrue(initialReady.isCustomProfile)
        assertEquals(listOf("Power", "Menu"), initialReady.profile.signals.map { it.name })

        vm.addCustomButton("HDMI 1", "Menu")
        advanceUntilIdle()
        vm.renameCustomButton(2, "Source HDMI")
        advanceUntilIdle()
        vm.moveCustomButton(2, 0)
        // delta move up cleanly
        vm.moveCustomButton(2, -1)
        advanceUntilIdle()
        assertEquals(listOf("Power", "Source HDMI", "Menu"), (vm.uiState.value as TvRemoteUiState.Ready).profile.signals.map { it.name })

        vm.removeCustomButton(2)
        advanceUntilIdle()
        assertEquals(2, (vm.uiState.value as TvRemoteUiState.Ready).profile.signals.size)

        val exported = vm.exportCustomProfileJson()
        assertNotNull(exported)
        assertTrue(exported!!.contains("Source HDMI"))

        vm.resetCustomLayout()
        advanceUntilIdle()
        assertEquals(listOf("Power", "Menu"), (vm.uiState.value as TvRemoteUiState.Ready).profile.signals.map { it.name })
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

    private class InMemoryRepo(
        initial: PairedDevice?,
        initialCustom: CustomProfile? = null,
    ) : DeviceRepository {
        private val flow = MutableStateFlow(listOfNotNull(initial))
        private val customProfiles = MutableStateFlow(
            initialCustom?.let { mapOf(it.profileId to it) } ?: emptyMap(),
        )
        var duplicated: PairedDevice? = null
        override fun observeDevices(): Flow<List<PairedDevice>> = flow
        override suspend fun getCustomProfile(profileId: String): CustomProfile? = customProfiles.value[profileId]
        override suspend fun saveCustomProfile(profile: CustomProfile) {
            customProfiles.value = customProfiles.value + (profile.profileId to profile)
        }
        override fun observeDevice(id: Long): Flow<PairedDevice?> =
            flow.map { list -> list.firstOrNull { it.id == id } }

        override suspend fun getDevice(id: Long): PairedDevice? = flow.value.firstOrNull { it.id == id }
        override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
        override suspend fun deleteDevice(id: Long): Boolean {
            val before = flow.value.size
            flow.value = flow.value.filterNot { it.id == id }
            return flow.value.size < before
        }

        override suspend fun setDeviceFavorite(id: Long, isFavorite: Boolean): Boolean {
            flow.value = flow.value.map { if (it.id == id) it.copy(isFavorite = isFavorite) else it }
            return true
        }

        override suspend fun updateDeviceMetadata(id: Long, name: String, room: String): Boolean {
            flow.value = flow.value.map { if (it.id == id) it.copy(name = name, room = room) else it }
            return true
        }

        override suspend fun duplicateDevice(id: Long, newPairingId: String, copySuffix: String): SaveDeviceResult {
            val src = flow.value.firstOrNull { it.id == id } ?: return SaveDeviceResult.Failed("Not found")
            val copy = src.copy(id = 99L, pairingId = newPairingId, name = "${src.name} ($copySuffix)")
            duplicated = copy
            flow.value = flow.value + copy
            return SaveDeviceResult.Saved(99L)
        }
    }
}
