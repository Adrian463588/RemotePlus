package com.remoteplus

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceStatusViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val timeout = IrCapabilities.Unavailable(IrCapabilityFailure.TIMED_OUT)

    @Before
    fun useTestMain() = Dispatchers.setMain(dispatcher)

    @After
    fun restoreMain() = Dispatchers.resetMain()

    @Test
    fun startupRetainsIndependentInfraredAndNativeOutcomes() = runTest(dispatcher) {
        val hardware = IrCapabilities.Ready(listOf(CarrierRange(30000, 56000)))
        val model = DeviceStatusViewModel(
            { hardware }, { NativeBridgeStatus.LibraryUnavailable }, dispatcher, dispatcher,
        )

        assertEquals(DeviceStatusUiState.Checking, model.uiState.value)
        advanceUntilIdle()
        assertEquals(
            DeviceStatusUiState.Result(hardware, NativeBridgeStatus.LibraryUnavailable),
            model.uiState.value,
        )
    }

    @Test
    fun refreshCoalescesWhileBusyAndCanRecoverAfterAnError() = runTest(dispatcher) {
        var probes = 0
        val failure = IrCapabilities.Unavailable(IrCapabilityFailure.PLATFORM_ERROR)
        val bridge = NativeBridgeStatus.Ready(1)
        val model = DeviceStatusViewModel(
            { if (++probes == 1) failure else IrCapabilities.NoEmitter },
            { bridge },
            dispatcher,
            dispatcher,
        )

        repeat(3) { model.refresh() }
        advanceUntilIdle()
        assertEquals(1, probes)
        assertEquals(DeviceStatusUiState.Result(failure, bridge), model.uiState.value)

        model.refresh()
        model.refresh()
        assertEquals(DeviceStatusUiState.Checking, model.uiState.value)
        advanceUntilIdle()
        assertEquals(2, probes)
        assertEquals(DeviceStatusUiState.Result(IrCapabilities.NoEmitter, bridge), model.uiState.value)
    }

    @Test
    fun infraredTimeoutKeepsAbiResultAndBlocksRefreshUntilLateWorkerReturns() = runTest(dispatcher) {
        val infraredWorker = HeldDispatcher()
        val bridge = NativeBridgeStatus.Ready(1)
        var infraredCalls = 0
        val model = DeviceStatusViewModel({
            infraredCalls++
            IrCapabilities.NoEmitter
        }, { bridge }, infraredWorker, dispatcher)

        runCurrent()
        advanceTimeBy(DeviceCheckDeadline)
        runCurrent()
        val pending = DeviceStatusUiState.Result(timeout, bridge, previousWorkPending = true)
        assertEquals(pending, model.uiState.value)
        model.refresh()
        runCurrent()
        assertEquals(1, infraredWorker.queuedCount)

        infraredWorker.release()
        runCurrent()
        assertEquals(pending.copy(previousWorkPending = false), model.uiState.value)
        assertEquals(1, infraredCalls)

        model.refresh()
        runCurrent()
        infraredWorker.release()
        runCurrent()
        assertEquals(DeviceStatusUiState.Result(IrCapabilities.NoEmitter, bridge), model.uiState.value)
        assertEquals(2, infraredCalls)
    }

    @Test
    fun nativeTimeoutKeepsHardwareResult() = runTest(dispatcher) {
        val nativeWorker = HeldDispatcher()
        val hardware = IrCapabilities.Ready(listOf(CarrierRange(38000, 38000)))
        val model = DeviceStatusViewModel({ hardware }, { NativeBridgeStatus.Ready(1) }, dispatcher, nativeWorker)

        advanceTimeBy(DeviceCheckDeadline)
        runCurrent()
        val pending = DeviceStatusUiState.Result(hardware, NativeBridgeStatus.CheckTimedOut, previousWorkPending = true)
        assertEquals(pending, model.uiState.value)

        nativeWorker.release()
        runCurrent()
        assertEquals(pending.copy(previousWorkPending = false), model.uiState.value)
    }

    @Test
    fun clearingViewModelCancelsQueuedChecksAndPreventsScreenUpdates() = runTest(dispatcher) {
        val infraredWorker = HeldDispatcher()
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer {
                DeviceStatusViewModel(
                    { error("The cancelled check ran") }, { NativeBridgeStatus.Ready(1) }, infraredWorker, dispatcher,
                )
            }
        }
        val model = ViewModelProvider.create(store, factory)[DeviceStatusViewModel::class]
        runCurrent()
        store.clear()
        infraredWorker.release()
        advanceUntilIdle()
        assertEquals(DeviceStatusUiState.Checking, model.uiState.value)
    }

    private class HeldDispatcher : CoroutineDispatcher() {
        private val queued = ArrayDeque<Runnable>()
        val queuedCount: Int get() = queued.size

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queued.addLast(block)
        }

        fun release() {
            while (queued.isNotEmpty()) queued.removeFirst().run()
        }
    }
}
