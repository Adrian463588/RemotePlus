package com.remoteplus.feature.remote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DeviceGroup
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

data class GroupMemberItem(
    val universalId: String,
    val displayName: String,
    val powerOn: Boolean?,
    val online: Boolean,
    val locked: Boolean,
)

data class DeviceGroupDetailUiState(
    val isLoading: Boolean = true,
    val group: DeviceGroup? = null,
    val members: List<GroupMemberItem> = emptyList(),
    val isBusy: Boolean = false,
    val lastResult: UniversalDispatchResult? = null,
)

class DeviceGroupDetailViewModel(
    private val groupId: Long,
    private val smartRepo: SmartHomeRepository,
    private val deviceRepo: DeviceRepository,
    private val dispatcher: UniversalDeviceDispatcher,
) : ViewModel() {
    private val busyAndResult = MutableStateFlow<Pair<Boolean, UniversalDispatchResult?>>(false to null)

    val uiState: StateFlow<DeviceGroupDetailUiState> = combine(
        smartRepo.observeDeviceGroups(1L),
        smartRepo.observeIotDevices(),
        smartRepo.observeIotDeviceStates(),
        deviceRepo.observeDevices(),
        busyAndResult,
    ) { groups, iotDevices, states, irDevices, (busy, res) ->
        val targetGroup = groups.firstOrNull { it.id == groupId }
            ?: smartRepo.getDeviceGroup(groupId)
        val iotById = iotDevices.associateBy { it.universalId }
        val irById = irDevices.associateBy { "ir:${it.id}" }
        val stateById = states.associateBy { it.deviceId }

        val members = targetGroup?.memberDeviceIds.orEmpty().map { uid ->
            val iot: SmartDevice? = iotById[uid]
            if (iot != null) {
                val st: SmartDeviceState? = stateById[iot.id]
                GroupMemberItem(
                    universalId = uid,
                    displayName = iot.name,
                    powerOn = st?.powerOn,
                    online = st?.online == true,
                    locked = iot.appChildLock,
                )
            } else {
                val ir = irById[uid]
                GroupMemberItem(
                    universalId = uid,
                    displayName = ir?.name ?: uid,
                    powerOn = null,
                    online = ir != null,
                    locked = false,
                )
            }
        }
        DeviceGroupDetailUiState(
            isLoading = false,
            group = targetGroup,
            members = members,
            isBusy = busy,
            lastResult = res,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DeviceGroupDetailUiState(),
    )

    fun setAllPower(turnOn: Boolean) {
        val action = if (turnOn) UniversalActionType.POWER_ON else UniversalActionType.POWER_OFF
        dispatchGroup(action)
    }

    fun setAllBrightness(pct: Int) {
        dispatchGroup(UniversalActionType.SET_BRIGHTNESS, intParam = pct.coerceIn(1, 100))
    }

    fun deleteGroup(onDeleted: () -> Unit) {
        viewModelScope.launch {
            if (smartRepo.deleteDeviceGroup(groupId)) {
                onDeleted()
            }
        }
    }

    private fun dispatchGroup(action: UniversalActionType, intParam: Int? = null) {
        val g = uiState.value.group ?: return
        viewModelScope.launch {
            busyAndResult.value = true to busyAndResult.value.second
            val res = dispatcher.dispatch(
                UniversalCommand(
                    requestId = "grp-${UUID.randomUUID()}",
                    targetUniversalId = "group:${g.id}",
                    action = action,
                    source = CommandSource.MANUAL_UI,
                    intParam = intParam,
                ),
            )
            busyAndResult.value = false to res
        }
    }
}
