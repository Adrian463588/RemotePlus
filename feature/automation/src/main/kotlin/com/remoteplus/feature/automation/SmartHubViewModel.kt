package com.remoteplus.feature.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationEngine
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.Scene
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SmartHubUiState(
    val isLoading: Boolean = true,
    val scenes: List<Scene> = emptyList(),
    val rules: List<AutomationRule> = emptyList(),
    val logs: List<ExecutionLog> = emptyList(),
    val canScheduleExactAlarms: Boolean = true,
    val bannerMessage: String? = null,
)

class SmartHubViewModel(
    private val smartRepo: SmartHomeRepository,
    private val automationEngine: AutomationEngine,
    private val scheduler: AutomationScheduler? = null,
) : ViewModel() {
    private val banner = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SmartHubUiState> = combine(
        smartRepo.observeScenes(),
        smartRepo.observeAutomationRules(),
        smartRepo.observeExecutionLogs(40),
        banner,
    ) { scenes, rules, logs, msg ->
        SmartHubUiState(
            isLoading = false,
            scenes = scenes,
            rules = rules,
            logs = logs,
            canScheduleExactAlarms = scheduler?.canScheduleExactAlarms() ?: true,
            bannerMessage = msg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SmartHubUiState(),
    )

    fun runScene(sceneId: Long) {
        viewModelScope.launch {
            val outcomes = automationEngine.runScene(sceneId)
            banner.value = "Scene executed: ${outcomes.joinToString("; ")}"
        }
    }

    fun toggleRule(rule: AutomationRule, enabled: Boolean) {
        viewModelScope.launch {
            smartRepo.saveAutomationRule(rule.copy(enabled = enabled))
            scheduler?.syncSchedules(smartRepo.listAutomationRules())
            banner.value = "'${rule.name}' ${if (enabled) "enabled" else "paused"}."
        }
    }

    fun deleteRule(ruleId: Long) {
        viewModelScope.launch {
            smartRepo.deleteAutomationRule(ruleId)
            scheduler?.syncSchedules(smartRepo.listAutomationRules())
        }
    }

    fun deleteScene(sceneId: Long) {
        viewModelScope.launch {
            smartRepo.deleteScene(sceneId)
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            smartRepo.clearExecutionLogs()
            banner.value = "Automation execution history cleared."
        }
    }

    fun dismissBanner() {
        banner.value = null
    }
}
