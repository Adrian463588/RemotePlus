package com.remoteplus

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal val DeviceCheckDeadline = 5.seconds

// Each synchronous platform call holds its lane until it actually returns.
private val infraredChecks = Dispatchers.IO.limitedParallelism(1)
private val nativeChecks = Dispatchers.IO.limitedParallelism(1)

internal sealed interface DeviceStatusUiState {
    data object Checking : DeviceStatusUiState

    data class Result(
        val infrared: IrCapabilities,
        val nativeBridge: NativeBridgeStatus,
        val previousWorkPending: Boolean = false,
    ) : DeviceStatusUiState
}

internal class DeviceStatusViewModel(
    private val detectInfrared: () -> IrCapabilities,
    private val checkNativeBridge: () -> NativeBridgeStatus,
    private val infraredWorker: CoroutineDispatcher = infraredChecks,
    private val nativeWorker: CoroutineDispatcher = nativeChecks,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<DeviceStatusUiState>(DeviceStatusUiState.Checking)
    val uiState = mutableUiState.asStateFlow()
    private var check: Job? = null

    init {
        refresh()
    }

    @MainThread
    fun refresh() {
        if (check?.isCompleted == false) return

        mutableUiState.value = DeviceStatusUiState.Checking
        check = viewModelScope.launch {
            val infrared = async(infraredWorker) { detectInfrared() }
            val native = async(nativeWorker) { checkNativeBridge() }
            // The deadline cancels only the wait. A Binder/native call can outlive it.
            val result = withTimeoutOrNull(DeviceCheckDeadline) {
                DeviceStatusUiState.Result(infrared.await(), native.await())
            }
            if (result != null) {
                mutableUiState.value = result
            } else {
                val timedOut = DeviceStatusUiState.Result(
                    infrared = if (infrared.isCompleted) infrared.await()
                    else IrCapabilities.Unavailable(IrCapabilityFailure.TIMED_OUT),
                    nativeBridge = if (native.isCompleted) native.await() else NativeBridgeStatus.CheckTimedOut,
                    previousWorkPending = true,
                )
                mutableUiState.value = timedOut
                infrared.join()
                native.join()
                mutableUiState.value = timedOut.copy(previousWorkPending = false)
            }
        }
    }
}
