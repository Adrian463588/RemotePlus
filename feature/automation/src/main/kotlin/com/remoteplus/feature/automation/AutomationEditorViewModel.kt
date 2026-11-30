package com.remoteplus.feature.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.ExecutionOwner
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.UniversalActionType
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SelectableTarget(
    val universalId: String,
    val label: String,
    val subtitle: String,
)

data class EditorUiState(
    val isLoading: Boolean = true,
    val availableTargets: List<SelectableTarget> = emptyList(),
    val existingRule: AutomationRule? = null,
    val existingScene: Scene? = null,
    val savedDone: Boolean = false,
    val error: String? = null,
)

class AutomationEditorViewModel(
    private val editId: Long?,
    private val isSceneMode: Boolean,
    private val preselectedTargetId: String?,
    private val smartRepo: SmartHomeRepository,
    private val deviceRepo: DeviceRepository,
    private val scheduler: AutomationScheduler? = null,
) : ViewModel() {
    private val savedState = MutableStateFlow<Pair<Boolean, String?>>(false to null)

    val uiState: StateFlow<EditorUiState> = combine(
        smartRepo.observeIotDevices(),
        smartRepo.observeDeviceGroups(1L),
        deviceRepo.observeDevices(),
        savedState,
    ) { iotList, groups, irList, (done, err) ->
        val targets = buildList {
            groups.forEach { g ->
                add(SelectableTarget("group:${g.id}", "${g.name} (Group)", "${g.roomName} · ${g.memberDeviceIds.size} devices"))
            }
            iotList.forEach { d ->
                add(SelectableTarget(d.universalId, d.name, "${d.room} · ${d.transportType.label}"))
            }
            irList.forEach { ir ->
                add(SelectableTarget("ir:${ir.id}", ir.name, "${ir.room} · IR ${ir.category.labelEn}"))
            }
        }
        val rule = if (!isSceneMode && editId != null && editId > 0L) smartRepo.getAutomationRule(editId) else null
        val scene = if (isSceneMode && editId != null && editId > 0L) smartRepo.getScene(editId) else null
        EditorUiState(
            isLoading = false,
            availableTargets = targets,
            existingRule = rule,
            existingScene = scene,
            savedDone = done,
            error = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = EditorUiState(),
    )

    fun initialTargetId(): String? = preselectedTargetId

    fun saveRule(
        name: String,
        ruleType: AutomationRuleType,
        hour: Int,
        minute: Int,
        daysMask: Int,
        durationMinutes: Int,
        thresholdWatts: Double?,
        missedRunPolicy: MissedRunPolicy,
        actions: List<AutomationAction>,
    ) {
        if (name.isBlank()) {
            savedState.value = false to "Enter an automation rule name."
            return
        }
        if (actions.isEmpty()) {
            savedState.value = false to "Select at least one target device or room group action."
            return
        }
        viewModelScope.launch {
            val base = uiState.value.existingRule
            val rule = AutomationRule(
                id = base?.id ?: 0L,
                homeId = 1L,
                name = name.trim(),
                ruleType = ruleType,
                enabled = true,
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                daysOfWeekMask = daysMask.coerceIn(1, 127),
                durationMinutes = durationMinutes.coerceAtLeast(0),
                thresholdWatts = thresholdWatts,
                belowWattsDurationMinutes = 40,
                timezoneId = ZoneId.systemDefault().id,
                missedRunPolicy = missedRunPolicy,
                executionOwner = ExecutionOwner.ANDROID_ALARM,
                actions = actions,
            )
            smartRepo.saveAutomationRule(rule)
            scheduler?.syncSchedules(smartRepo.listAutomationRules())
            savedState.value = true to null
        }
    }

    fun saveScene(name: String, actions: List<AutomationAction>) {
        if (name.isBlank()) {
            savedState.value = false to "Enter a scene name."
            return
        }
        if (actions.isEmpty()) {
            savedState.value = false to "Add at least one device or group action."
            return
        }
        viewModelScope.launch {
            val base = uiState.value.existingScene
            val scene = Scene(
                id = base?.id ?: 0L,
                homeId = 1L,
                name = name.trim(),
                actions = actions,
                lastTriggeredEpochMs = base?.lastTriggeredEpochMs ?: 0L,
            )
            smartRepo.saveScene(scene)
            savedState.value = true to null
        }
    }

    fun buildDefaultActionForTarget(universalId: String): AutomationAction? {
        val target = uiState.value.availableTargets.firstOrNull { it.universalId == universalId } ?: return null
        return AutomationAction(
            targetUniversalId = target.universalId,
            targetDisplayName = target.label,
            action = UniversalActionType.POWER_ON,
        )
    }
}
