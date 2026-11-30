package com.remoteplus.feature.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.catalog.IotEntitySchema
import com.remoteplus.core.iot.catalog.UnifiedIotCatalogRepository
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
import org.json.JSONObject

data class UniversalIotControlUiState(
    val isLoading: Boolean = true,
    val device: SmartDevice? = null,
    val state: SmartDeviceState? = null,
    val schemaEntities: List<IotEntitySchema> = emptyList(),
    val dynamicDpValues: Map<String, String> = emptyMap(),
    val isBusy: Boolean = false,
    val lastResult: UniversalDispatchResult? = null,
)

class UniversalIotControlViewModel(
    private val deviceId: Long,
    private val smartRepo: SmartHomeRepository,
    private val dispatcher: UniversalDeviceDispatcher,
) : ViewModel() {
    private val busyAndResult = MutableStateFlow<Pair<Boolean, UniversalDispatchResult?>>(false to null)

    val uiState: StateFlow<UniversalIotControlUiState> = combine(
        smartRepo.observeIotDevice(deviceId),
        smartRepo.observeIotDeviceState(deviceId),
        busyAndResult,
    ) { dev, state, (busy, res) ->
        val entities = dev?.let { UnifiedIotCatalogRepository.parseEntitiesFromSchemaJson(it.schemaJson) }.orEmpty()
        val dynValues = parseDynamicDps(state?.dynamicDpValuesJson)
        UniversalIotControlUiState(
            isLoading = false,
            device = dev,
            state = state,
            schemaEntities = entities,
            dynamicDpValues = dynValues,
            isBusy = busy,
            lastResult = res,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UniversalIotControlUiState(),
    )

    fun refreshState() {
        viewModelScope.launch {
            busyAndResult.value = true to busyAndResult.value.second
            val res = dispatcher.refreshIotDeviceState(deviceId)
            busyAndResult.value = false to res
        }
    }

    fun togglePower(confirmHighRisk: Boolean = false, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        val currentlyOn = uiState.value.state?.powerOn == true
        val action = if (currentlyOn) UniversalActionType.POWER_OFF else UniversalActionType.POWER_ON
        sendCommand(dev, action, confirmHighRisk = confirmHighRisk, authenticatedUnlock = authenticatedUnlock)
    }

    fun sendCoverAction(action: UniversalActionType, positionPct: Int? = null, confirmHighRisk: Boolean = false, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        if (DeviceCapability.CURTAIN_POSITION !in dev.capabilities && action == UniversalActionType.SET_CURTAIN_POSITION) return
        sendCommand(
            device = dev,
            action = action,
            intParam = positionPct?.coerceIn(0, 100),
            confirmHighRisk = confirmHighRisk,
            authenticatedUnlock = authenticatedUnlock,
        )
    }

    fun sendLockAction(unlock: Boolean, confirmHighRisk: Boolean, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        val action = if (unlock) UniversalActionType.UNLOCK_DEVICE else UniversalActionType.LOCK_DEVICE
        sendCommand(dev, action, boolParam = unlock, confirmHighRisk = confirmHighRisk, authenticatedUnlock = authenticatedUnlock)
    }

    fun sendVacuumAction(action: UniversalActionType) {
        val dev = uiState.value.device ?: return
        sendCommand(dev, action)
    }

    fun sendCustomDpBoolean(dpId: Int, value: Boolean, confirmHighRisk: Boolean = false, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        sendCommand(dev, UniversalActionType.SET_CUSTOM_DP, intParam = dpId, boolParam = value, confirmHighRisk = confirmHighRisk, authenticatedUnlock = authenticatedUnlock)
    }

    fun sendCustomDpInt(dpId: Int, rawScaledInt: Int, confirmHighRisk: Boolean = false, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        sendCommand(dev, UniversalActionType.SET_CUSTOM_DP, intParam = dpId, strParam = rawScaledInt.toString(), confirmHighRisk = confirmHighRisk, authenticatedUnlock = authenticatedUnlock)
    }

    fun sendCustomDpEnum(dpId: Int, value: String, confirmHighRisk: Boolean = false, authenticatedUnlock: Boolean = false) {
        val dev = uiState.value.device ?: return
        sendCommand(dev, UniversalActionType.SET_CUSTOM_DP, intParam = dpId, strParam = value, confirmHighRisk = confirmHighRisk, authenticatedUnlock = authenticatedUnlock)
    }

    private fun sendCommand(
        device: SmartDevice,
        action: UniversalActionType,
        intParam: Int? = null,
        boolParam: Boolean? = null,
        strParam: String? = null,
        confirmHighRisk: Boolean = false,
        authenticatedUnlock: Boolean = false,
    ) {
        viewModelScope.launch {
            busyAndResult.value = true to busyAndResult.value.second
            val res = dispatcher.dispatch(
                UniversalCommand(
                    requestId = "uiot-${UUID.randomUUID()}",
                    targetUniversalId = device.universalId,
                    action = action,
                    source = CommandSource.MANUAL_UI,
                    intParam = intParam,
                    boolParam = boolParam,
                    strParam = strParam,
                    confirmHighRisk = confirmHighRisk,
                    authenticatedUnlock = authenticatedUnlock,
                ),
            )
            busyAndResult.value = false to res
        }
    }

    private fun parseDynamicDps(rawJson: String?): Map<String, String> {
        if (rawJson.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(rawJson)
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.opt(k)?.toString().orEmpty()
            }
            map
        }.getOrDefault(emptyMap())
    }
}
