package com.remoteplus.feature.devices

import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.AcCommandTrigger
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.IrProfileProvenance
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PairDeviceViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun confirmedTestWithinTenSecondsUnlocksSaveAndRetryIsIdempotent() = runTest(dispatcher) {
        val repo = FakeDeviceRepository(nextSaveResult = SaveDeviceResult.TimedOut)
        var counter = 0
        val vm = createViewModel(repo, READY_IR_CAPS, idGenerator = { "id-${++counter}" })
        advanceUntilIdle()

        assertFalse(vm.uiState.value.canSave)
        vm.testPower()
        runCurrent()

        assertEquals(IrSendReceipt.SENT_UNVERIFIED, vm.uiState.value.lastReceipt)
        assertEquals(ConfirmationPhase.AWAITING, vm.uiState.value.confirmationPhase)
        assertEquals(10, vm.uiState.value.remainingConfirmSeconds)

        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(7, vm.uiState.value.remainingConfirmSeconds)

        vm.confirmWorked()
        assertEquals(ConfirmationPhase.CONFIRMED, vm.uiState.value.confirmationPhase)
        assertTrue(vm.uiState.value.canSave)

        vm.onDeviceNameChange("Main TV")
        vm.onRoomNameChange("Living Room")
        vm.saveDevice()
        runCurrent()
        assertEquals(PairSaveError.TimedOut, vm.uiState.value.saveError)

        val savedIds = mutableListOf<Long>()
        val job = launch { vm.savedEvents.collect { savedIds.add(it) } }
        vm.saveDevice()
        runCurrent()
        job.cancel()

        assertEquals(listOf(1L), savedIds)
        val rows = repo.observeDevices().first()
        assertEquals(1, rows.size)
        assertEquals("Main TV", rows.single().name)
    }

    @Test
    fun expiredTenSecondConfirmationLocksSavingUntilRetested() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val vm = createViewModel(repo, READY_IR_CAPS)
        advanceUntilIdle()

        vm.testPower()
        runCurrent()
        assertEquals(ConfirmationPhase.AWAITING, vm.uiState.value.confirmationPhase)

        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(ConfirmationPhase.TIMED_OUT, vm.uiState.value.confirmationPhase)
        assertFalse(vm.uiState.value.canSave)
        vm.confirmWorked()
        assertFalse(vm.uiState.value.canSave)
        assertTrue(vm.uiState.value.canTestPower)
    }

    @Test
    fun noEmitterLocksSavingAndNeverEntersConfirmationWindow() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val vm = createViewModel(repo, IrCapabilities.NoEmitter)
        advanceUntilIdle()

        vm.testPower()
        runCurrent()
        assertEquals(IrSendReceipt.NO_EMITTER, vm.uiState.value.lastReceipt)
        assertEquals(ConfirmationPhase.IDLE, vm.uiState.value.confirmationPhase)
        assertFalse(vm.uiState.value.canSave)
    }

    @Test
    fun negativeUserConfirmationLocksSaving() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val vm = createViewModel(repo, READY_IR_CAPS)
        advanceUntilIdle()

        vm.testPower()
        runCurrent()
        vm.confirmFailed()
        assertEquals(ConfirmationPhase.REJECTED, vm.uiState.value.confirmationPhase)
        assertFalse(vm.uiState.value.canSave)
        assertTrue(vm.uiState.value.canTestPower)
    }

    @Test
    fun switchesCandidateProfilesTestsAdditionalCommandsAndSavesAcProtocol() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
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
                        DecodedIrSignal("Vol_up", sampleFrame),
                        DecodedIrSignal("Mute", sampleFrame),
                    ),
                )
            },
        )
        val irDispatcher = IrDispatcher(
            transport = object : IrTransport {
                override fun capabilities() = READY_IR_CAPS
                override fun transmit(frame: IrFrame) = Unit
            },
            workerDispatcher = dispatcher,
        )
        val tvVm = PairDeviceViewModel(
            profileId = "tv-lg-standard",
            catalog = BundledTvCatalog(readAssetBytes = { null }),
            dispatcher = irDispatcher,
            repository = repo,
            probeCapabilities = { READY_IR_CAPS },
            ioDispatcher = dispatcher,
            universalCatalog = uCatalog,
        )
        advanceUntilIdle()
        assertEquals(
            uCatalog.candidateProfileIdsFor("tv-lg-standard").size,
            tvVm.uiState.value.candidateProfileIds.size,
        )
        assertTrue(
            tvVm.uiState.value.candidateProfileIds.all { id ->
                uCatalog.findIrEntry(id)?.brand.equals("LG", ignoreCase = true)
            },
        )
        assertFalse("tv-sony-bravia" in tvVm.uiState.value.candidateProfileIds)
        assertEquals(0, tvVm.uiState.value.currentProfileIndex)
        assertTrue(tvVm.uiState.value.hasNextProfile)

        tvVm.nextProfile()
        advanceUntilIdle()
        assertEquals(1, tvVm.uiState.value.currentProfileIndex)
        assertEquals("tv-lg-32lf650v", tvVm.uiState.value.profile?.entry?.id)

        tvVm.previousProfile()
        advanceUntilIdle()
        assertEquals(0, tvVm.uiState.value.currentProfileIndex)

        tvVm.testPower()
        runCurrent()
        tvVm.confirmWorked()
        assertTrue(tvVm.uiState.value.additionalTestSignals.isNotEmpty())
        tvVm.testAdditionalSignal(tvVm.uiState.value.additionalTestSignals.first())
        advanceUntilIdle()
        assertEquals(IrSendReceipt.SENT_UNVERIFIED, tvVm.uiState.value.additionalTestReceipt?.second)

        var recordedProto: AcProtocol? = null
        val acVm = PairDeviceViewModel(
            profileId = "ac-daikin-arc433",
            catalog = BundledTvCatalog(readAssetBytes = { null }),
            dispatcher = irDispatcher,
            repository = repo,
            probeCapabilities = { READY_IR_CAPS },
            ioDispatcher = dispatcher,
            universalCatalog = uCatalog,
            encodeAcState = { proto, _ ->
                recordedProto = proto
                NativeEncodeResult.Ready(sampleFrame, 1)
            },
        )
        advanceUntilIdle()
        assertEquals(AcProtocol.DAIKIN_ARC, recordedProto)
        assertTrue(acVm.uiState.value.additionalTestSignals.any { it.action == TvAction.TEMP_DOWN })
    }

    @Test
    fun pairingSamsungAcUsesExtendedPowerTriggersAndSendsOncePerTap() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val uCatalog = UniversalDeviceCatalog(readAssetBytes = { null })
        val transmitted = mutableListOf<IrFrame>()
        val irDispatcher = IrDispatcher(
            transport = object : IrTransport {
                override fun capabilities() = READY_IR_CAPS
                override fun transmit(frame: IrFrame) {
                    transmitted.add(frame)
                }
            },
            workerDispatcher = dispatcher,
        )
        val recorded = mutableListOf<Pair<Boolean, AcCommandTrigger>>()
        val vm = PairDeviceViewModel(
            profileId = "ac-samsung-ar09",
            catalog = BundledTvCatalog(readAssetBytes = { null }),
            dispatcher = irDispatcher,
            repository = repo,
            probeCapabilities = { READY_IR_CAPS },
            ioDispatcher = dispatcher,
            universalCatalog = uCatalog,
            encodeAcState = { proto, state ->
                assertEquals(AcProtocol.SAMSUNG_AC, proto)
                recorded.add(state.powerOn to state.trigger)
                NativeEncodeResult.Ready(sampleFrame, recorded.size)
            },
        )
        advanceUntilIdle()

        assertEquals(
            listOf(
                true to AcCommandTrigger.POWER_ON,
                true to AcCommandTrigger.FULL_STATE,
                false to AcCommandTrigger.POWER_OFF,
            ),
            recorded,
        )
        vm.testPower()
        runCurrent()
        assertEquals(1, transmitted.size)
    }

    @Test
    fun smartIrAcProfileNeverSendsOffForTestPowerAndExposesOffAsSecondary() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val offFrame = IrFrame(38_000, intArrayOf(4_597, 4_564, 591, 558))
        val cool24Frame = IrFrame(38_000, intArrayOf(4_597, 4_564, 591, 1_675))
        val heat24Frame = IrFrame(38_000, intArrayOf(4_597, 4_564, 591, 1_200))
        val smartIrProfile = TvProfile(
            entry = TvCatalogEntry(
                id = "smarthomehub_smartir:e047c346654e",
                brand = "Samsung",
                model = "AR**TSHQBURN [SmartIR #1405]",
                assetPath = "",
                protocolLabel = "Broadlink-IR",
                provenance = IrProfileProvenance("SmartIR", "codes/climate/1405.json", "abc", "sha", "MIT"),
                category = DeviceCategory.AC,
            ),
            signals = listOf(
                TvSignal("off", TvAction.POWER, offFrame),
                TvSignal("heat low 24", null, heat24Frame),
                TvSignal("cool auto 24", null, cool24Frame),
            ),
        )
        val uCatalog = object : UniversalDeviceCatalog(readAssetBytes = { null }) {
            override fun loadIrProfile(profileId: String, toggleActive: Boolean): com.remoteplus.core.remote.TvProfileLoadResult =
                com.remoteplus.core.remote.TvProfileLoadResult.Ready(smartIrProfile)
        }
        val transmitted = mutableListOf<IrFrame>()
        val irDispatcher = IrDispatcher(
            transport = object : IrTransport {
                override fun capabilities() = READY_IR_CAPS
                override fun transmit(frame: IrFrame) {
                    transmitted.add(frame)
                }
            },
            workerDispatcher = dispatcher,
        )
        val vm = PairDeviceViewModel(
            profileId = smartIrProfile.entry.id,
            catalog = BundledTvCatalog(readAssetBytes = { null }),
            dispatcher = irDispatcher,
            repository = repo,
            probeCapabilities = { READY_IR_CAPS },
            ioDispatcher = dispatcher,
            universalCatalog = uCatalog,
        )
        advanceUntilIdle()

        vm.testPower()
        runCurrent()
        assertEquals(1, transmitted.size)
        assertTrue(
            "Expected testPower to transmit cool auto 24 frame, not off!",
            transmitted.single().copyTimingsUs().contentEquals(cool24Frame.copyTimingsUs()),
        )
        assertTrue(
            "Expected 'off' to remain accessible in additionalTestSignals",
            vm.uiState.value.additionalTestSignals.any { it.name.equals("off", ignoreCase = true) },
        )
    }

    private fun createViewModel(
        repo: FakeDeviceRepository,
        capabilities: IrCapabilities,
        idGenerator: () -> String = { java.util.UUID.randomUUID().toString() },
    ): PairDeviceViewModel {
        val assetsDir = listOf(
            File("app/src/main/assets"),
            File("../app/src/main/assets"),
            File("../../app/src/main/assets"),
        ).first { it.isDirectory }

        val catalog = BundledTvCatalog(
            readAssetBytes = { path -> File(assetsDir, path).readBytes() },
            decodeProfileBytes = {
                IrProfileDecodeResult.Ready(
                    listOf(DecodedIrSignal("Power", sampleFrame)),
                )
            },
        )
        val irDispatcher = IrDispatcher(
            transport = object : IrTransport {
                override fun capabilities() = capabilities
                override fun transmit(frame: IrFrame) = Unit
            },
            workerDispatcher = dispatcher,
        )
        return PairDeviceViewModel(
            profileId = "tv-sanyo-ds32224",
            catalog = catalog,
            dispatcher = irDispatcher,
            repository = repo,
            probeCapabilities = { capabilities },
            ioDispatcher = dispatcher,
            clockMs = { 1_000L },
            idGenerator = idGenerator,
        )
    }
}
