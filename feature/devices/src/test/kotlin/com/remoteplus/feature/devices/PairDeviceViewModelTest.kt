package com.remoteplus.feature.devices

import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.IrTransport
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
