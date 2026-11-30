package com.remoteplus.feature.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SmartBulbUiState(
    val isLoading: Boolean = true,
    val device: SmartDevice? = null,
    val state: SmartDeviceState? = null,
    val isBusy: Boolean = false,
    val lastResult: UniversalDispatchResult? = null,
)

class SmartBulbRemoteViewModel(
    private val deviceId: Long,
    private val smartRepo: SmartHomeRepository,
    private val dispatcher: UniversalDeviceDispatcher,
) : ViewModel() {
    private val busyAndResult = MutableStateFlow<Pair<Boolean, UniversalDispatchResult?>>(false to null)

    val uiState: StateFlow<SmartBulbUiState> = combine(
        smartRepo.observeIotDevice(deviceId),
        smartRepo.observeIotDeviceState(deviceId),
        busyAndResult,
    ) { dev, state, (busy, res) ->
        SmartBulbUiState(
            isLoading = false,
            device = dev,
            state = state,
            isBusy = busy,
            lastResult = res,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SmartBulbUiState(),
    )

    fun togglePower(authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        val currentlyOn = uiState.value.state?.powerOn == true
        val action = if (currentlyOn) UniversalActionType.POWER_OFF else UniversalActionType.POWER_ON
        sendCommand(dev, action, authenticatedUnlock = authenticatedUnlock)
    }

    fun setBrightness(pct: Int, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        if (DeviceCapability.BRIGHTNESS !in dev.capabilities) return
        sendCommand(dev, UniversalActionType.SET_BRIGHTNESS, intParam = pct.coerceIn(1, 100), authenticatedUnlock = authenticatedUnlock)
    }

    fun setColorTemp(kelvin: Int, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        if (DeviceCapability.COLOR_TEMP !in dev.capabilities) return
        sendCommand(dev, UniversalActionType.SET_COLOR_TEMP, intParam = kelvin.coerceIn(2700, 6500), authenticatedUnlock = authenticatedUnlock)
    }

    fun setRgbHex(hex: String, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        if (DeviceCapability.RGB_COLOR !in dev.capabilities) return
        sendCommand(dev, UniversalActionType.SET_RGB, strParam = hex, authenticatedUnlock = authenticatedUnlock)
    }

    fun refreshState() {
        viewModelScope.launch {
            busyAndResult.value = true to busyAndResult.value.second
            val res = dispatcher.refreshIotDeviceState(deviceId)
            busyAndResult.value = false to res
        }
    }

    private fun sendCommand(
        dev: SmartDevice,
        action: UniversalActionType,
        intParam: Int? = null,
        strParam: String? = null,
        authenticatedUnlock: Boolean = false,
    ) {
        viewModelScope.launch {
            busyAndResult.value = true to busyAndResult.value.second
            val res = dispatcher.dispatch(
                UniversalCommand(
                    requestId = "bulb-${UUID.randomUUID()}",
                    targetUniversalId = dev.universalId,
                    action = action,
                    source = CommandSource.MANUAL_UI,
                    intParam = intParam,
                    strParam = strParam,
                    authenticatedUnlock = authenticatedUnlock,
                ),
            )
            busyAndResult.value = false to res
        }
    }
}
