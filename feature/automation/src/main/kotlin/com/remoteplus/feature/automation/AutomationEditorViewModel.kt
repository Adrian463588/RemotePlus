package com.remoteplus.feature.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationCondition
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.ConditionLogic
import com.remoteplus.core.model.ExecutionOwner
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SolarEvent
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
    val availableScenes: List<Scene> = emptyList(),
    val existingRules: List<AutomationRule> = emptyList(),
    val existingRule: AutomationRule? = null,
    val existingScene: Scene? = null,
    val templatePreset: AutomationRule? = null,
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
    private val templateKey: String? = null,
    private val automationEngine: AutomationEngine? = null,
) : ViewModel() {
    private val savedState = MutableStateFlow<Pair<Boolean, String?>>(false to null)

    private val catalogFlow = combine(
        smartRepo.observeIotDevices(),
        smartRepo.observeDeviceGroups(1L),
        deviceRepo.observeDevices(),
        smartRepo.observeScenes(),
        smartRepo.observeAutomationRules(),
    ) { iotList, groups, irList, scenes, rules ->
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
        EditorCatalogSnapshot(targets, scenes, rules)
    }

    private data class EditorCatalogSnapshot(
        val targets: List<SelectableTarget>,
        val scenes: List<Scene>,
        val rules: List<AutomationRule>,
    )

    val uiState: StateFlow<EditorUiState> = combine(
        catalogFlow,
        savedState,
    ) { snap, (done, err) ->
        val rule = if (!isSceneMode && editId != null && editId > 0L) smartRepo.getAutomationRule(editId) else null
        val scene = if (isSceneMode && editId != null && editId > 0L) smartRepo.getScene(editId) else null
        val preset = if (rule == null && !isSceneMode) buildTemplatePreset(templateKey, snap.targets) else null
        EditorUiState(
            isLoading = false,
            availableTargets = snap.targets,
            availableScenes = snap.scenes,
            existingRules = snap.rules,
            existingRule = rule,
            existingScene = scene,
            templatePreset = preset,
            savedDone = done,
            error = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = EditorUiState(),
    )

    fun initialTargetId(): String? = preselectedTargetId

    fun checkConflicts(candidate: AutomationRule): List<String> =
        automationEngine?.detectRuleConflicts(candidate, uiState.value.existingRules).orEmpty()

    fun saveFullRule(ruleInput: AutomationRule) {
        if (ruleInput.name.isBlank()) {
            savedState.value = false to "Enter an automation rule name."
            return
        }
        if (ruleInput.actions.isEmpty()) {
            savedState.value = false to "Add at least one action in THEN Actions."
            return
        }
        viewModelScope.launch {
            val base = uiState.value.existingRule
            val rule = ruleInput.copy(
                id = base?.id ?: 0L,
                homeId = 1L,
                name = ruleInput.name.trim(),
                enabled = true,
                hour = ruleInput.hour.coerceIn(0, 23),
                minute = ruleInput.minute.coerceIn(0, 59),
                endHour = ruleInput.endHour.coerceIn(0, 23),
                endMinute = ruleInput.endMinute.coerceIn(0, 59),
                daysOfWeekMask = ruleInput.daysOfWeekMask.coerceIn(1, 127),
                durationMinutes = ruleInput.durationMinutes.coerceAtLeast(0),
                circulateOnMinutes = ruleInput.circulateOnMinutes.coerceIn(1, 240),
                circulateOffMinutes = ruleInput.circulateOffMinutes.coerceIn(1, 240),
                inchingSeconds = ruleInput.inchingSeconds.coerceIn(2, 86_400),
                solarOffsetMinutes = ruleInput.solarOffsetMinutes.coerceIn(-120, 120),
                timezoneId = ZoneId.systemDefault().id,
                executionOwner = ExecutionOwner.ANDROID_ALARM,
            )
            smartRepo.saveAutomationRule(rule)
            scheduler?.syncSchedules(smartRepo.listAutomationRules())
            savedState.value = true to null
        }
    }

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
        endHour: Int = 23,
        endMinute: Int = 0,
        solarEvent: SolarEvent? = null,
        solarOffsetMinutes: Int = 0,
        circulateOnMinutes: Int = 15,
        circulateOffMinutes: Int = 15,
        inchingSeconds: Int = 60,
        conditionLogic: ConditionLogic = ConditionLogic.ALL_AND,
        conditions: List<AutomationCondition> = emptyList(),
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
                endHour = endHour.coerceIn(0, 23),
                endMinute = endMinute.coerceIn(0, 59),
                daysOfWeekMask = daysMask.coerceIn(1, 127),
                durationMinutes = durationMinutes.coerceAtLeast(0),
                thresholdWatts = thresholdWatts,
                belowWattsDurationMinutes = 40,
                solarEvent = solarEvent,
                solarOffsetMinutes = solarOffsetMinutes.coerceIn(-120, 120),
                circulateOnMinutes = circulateOnMinutes.coerceIn(1, 240),
                circulateOffMinutes = circulateOffMinutes.coerceIn(1, 240),
                inchingSeconds = inchingSeconds.coerceIn(2, 86_400),
                conditionLogic = conditionLogic,
                conditions = conditions,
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

    private fun buildTemplatePreset(key: String?, targets: List<SelectableTarget>): AutomationRule? {
        if (key.isNullOrBlank()) return null
        val defaultTarget = targets.firstOrNull()
        return when (key) {
            "evening_lights" -> AutomationRule(
                name = "Evening Living Room Lights",
                ruleType = AutomationRuleType.SCHEDULE,
                hour = 18,
                minute = 0,
                actions = listOfNotNull(
                    defaultTarget?.let { AutomationAction(it.universalId, it.label, UniversalActionType.POWER_ON) },
                ),
            )
            "sunset_porch" -> AutomationRule(
                name = "Sunset Lamp",
                ruleType = AutomationRuleType.ASTRONOMICAL,
                solarEvent = SolarEvent.SUNSET,
                solarOffsetMinutes = 0,
                actions = listOfNotNull(
                    defaultTarget?.let { AutomationAction(it.universalId, it.label, UniversalActionType.POWER_ON) },
                ),
            )
            "charger_cutoff" -> AutomationRule(
                name = "Charger Overcharge Cutoff",
                ruleType = AutomationRuleType.OVERCHARGE_CUTOFF,
                thresholdWatts = 3.0,
                belowWattsDurationMinutes = 40,
                actions = listOfNotNull(
                    defaultTarget?.let { AutomationAction(it.universalId, it.label, UniversalActionType.POWER_OFF) },
                ),
            )
            "pump_safety" -> AutomationRule(
                name = "Safe Water Pump Timer",
                ruleType = AutomationRuleType.AUTO_OFF,
                durationMinutes = 15,
                inchingSeconds = 900,
                actions = listOfNotNull(
                    defaultTarget?.let { AutomationAction(it.universalId, it.label, UniversalActionType.POWER_OFF) },
                ),
            )
            else -> null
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
