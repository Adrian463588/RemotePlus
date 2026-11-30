package com.remoteplus.feature.devices

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.IrSequenceStep
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.nativebridge.NativeEncodeResult
import com.remoteplus.core.remote.IrDispatcher
import com.remoteplus.core.remote.IrTransport
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.io.File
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ManualIrLabContinuationTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class RecordingTransport : IrTransport {
        val sent = mutableListOf<IrFrame>()
        override fun capabilities() = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
        override fun transmit(frame: IrFrame) { sent.add(frame) }
    }

    private class FakeLabRepo : DeviceRepository {
        val savedProfiles = MutableStateFlow<List<CustomProfile>>(emptyList())
        val savedDevices = MutableStateFlow<List<PairedDevice>>(emptyList())
        val receipts = mutableListOf<CommandReceipt>()
        override fun observeDevices(): Flow<List<PairedDevice>> = savedDevices
        override fun observeDevice(id: Long): Flow<PairedDevice?> = savedDevices.map { l -> l.firstOrNull { it.id == id } }
        override suspend fun getDevice(id: Long): PairedDevice? = savedDevices.value.firstOrNull { it.id == id }
        override suspend fun savePairedDevice(device: PairedDevice) = SaveDeviceResult.Saved(1L)
        override suspend fun deleteDevice(id: Long): Boolean = true
        override suspend fun saveCustomProfile(profile: CustomProfile) { savedProfiles.value = savedProfiles.value + profile }
        override fun observeCustomProfiles(): Flow<List<CustomProfile>> = savedProfiles
        override suspend fun recordCommandReceipt(receipt: CommandReceipt) { receipts.add(receipt) }
    }

    private fun realCatalog(): UniversalDeviceCatalog {
        val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560, 1_690))
        val assetRoots = listOf(
            File("app/src/main/assets"),
            File("../app/src/main/assets"),
            File("../../app/src/main/assets"),
            File("core/remote/src/main/assets"),
            File("../core/remote/src/main/assets"),
            File("../../core/remote/src/main/assets"),
        ).filter { it.isDirectory }
        return UniversalDeviceCatalog(
            readAssetBytes = { p -> assetRoots.map { File(it, p) }.firstOrNull(File::exists)?.readBytes() },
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
    }

    @Test
    fun `easy mode 4 step guided discovery renders waveform supports prev next pause stop and secondary save`() = runTest(testDispatcher) {
        val transport = RecordingTransport()
        val repo = FakeLabRepo()
        val vm = ManualIrLabViewModel(
            catalog = realCatalog(),
            dispatcher = IrDispatcher(transport, testDispatcher, minInterFrameCooldownMs = 0L, debounceWindowMs = 0L),
            repository = repo,
            probeCapabilities = { transport.capabilities() },
            tickDelayMs = 50L,
        )
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.easyStep)
        assertNotNull(vm.uiState.value.easyCandidateWaveform)
        assertTrue(vm.uiState.value.easyCandidates.size > 1)

        vm.skipEasyCandidate()
        assertEquals(1, vm.uiState.value.easyCandidateIndex)
        vm.previousEasyCandidate()
        assertEquals(0, vm.uiState.value.easyCandidateIndex)

        vm.sendEasyCandidateTest()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.easyAwaitingFeedback)
        assertEquals(1, vm.uiState.value.easyHistory.size)

        vm.markEasyWorked()
        // Profile has Vol_up & Mute secondary signals -> Step 3 Verification!
        assertEquals(3, vm.uiState.value.easyStep)
        assertTrue(vm.uiState.value.easySecondarySignals.isNotEmpty())
        vm.sendEasySecondaryTest()
        advanceUntilIdle()
        vm.confirmEasySecondaryWorked()
        assertEquals(4, vm.uiState.value.easyStep)
        assertTrue(vm.uiState.value.easyWorkedConfirmed)

        vm.onSaveNameChange("Denon Multi")
        vm.onSaveRoomChange("Living Room")
        vm.saveCurrentSignalAsCustomRemote()
        advanceUntilIdle()
        val saved = repo.savedProfiles.value.single()
        assertTrue(saved.signals.size >= 2)

        vm.togglePauseEasySession()
        assertTrue(vm.uiState.value.easyPaused)
        vm.stopEasySession()
        assertEquals(1, vm.uiState.value.easyStep)
        assertFalse(vm.uiState.value.easyPaused)
    }

    @Test
    fun `global ir search and sequence builder support add reorder bounds delay step run and cancel`() = runTest(testDispatcher) {
        val transport = RecordingTransport()
        val repo = FakeLabRepo()
        val vm = ManualIrLabViewModel(
            catalog = realCatalog(),
            dispatcher = IrDispatcher(transport, testDispatcher, minInterFrameCooldownMs = 0L, debounceWindowMs = 0L),
            repository = repo,
            probeCapabilities = { transport.capabilities() },
            encodeManual = { _, carrier, _, _, _ -> NativeEncodeResult.Ready(IrFrame(carrier, intArrayOf(9_000, 4_500, 560))) },
            tickDelayMs = 50L,
        )
        advanceUntilIdle()

        vm.onGlobalSearchChange("LG")
        val hits = vm.uiState.value.globalSearchResults
        assertTrue(hits.isNotEmpty())

        vm.loadGlobalSearchMatch(hits.first(), appendToSequence = false)
        assertEquals(IrLabTab.ADVANCED, vm.uiState.value.activeTab)
        assertNotNull(vm.uiState.value.encodedFrame)

        vm.selectTab(IrLabTab.SEQUENCE)
        vm.addCurrentSignalToSequence("Step A")
        vm.addDelayToSequence(99_999) // Clamped to 10_000ms
        vm.addCurrentSignalToSequence("Step B")
        assertEquals(3, vm.uiState.value.sequenceSteps.size)
        val delayStep = vm.uiState.value.sequenceSteps[1] as IrSequenceStep.DelayMs
        assertEquals(10_000, delayStep.delayMs)

        vm.moveSequenceStep(2, -1)
        assertEquals("Step B", vm.uiState.value.sequenceSteps[1].label)
        vm.updateSequenceDelay(delayStep.id, 300)
        assertEquals(300, (vm.uiState.value.sequenceSteps[2] as IrSequenceStep.DelayMs).delayMs)

        // Step once executes Step A only
        vm.runNextSequenceStep()
        advanceUntilIdle()
        assertEquals(1, transport.sent.size)
        assertEquals(1, vm.uiState.value.sequenceNextCursor)

        // Start full sequence and cancel mid-wait before Step 3 delay finishes
        vm.runSequenceFull()
        advanceTimeBy(100L)
        assertTrue(vm.uiState.value.isRunningSequence)
        vm.stopSequence()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isRunningSequence)
        assertNull(vm.uiState.value.activeSequenceIndex)
        assertEquals("Sequence stopped.", vm.uiState.value.sequenceStatus)
    }
}
