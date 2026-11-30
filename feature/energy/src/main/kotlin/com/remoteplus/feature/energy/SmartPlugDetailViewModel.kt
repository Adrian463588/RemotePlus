package com.remoteplus.feature.energy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.iot.energy.EnergyCsvExporter
import com.remoteplus.core.iot.energy.EnergyEngine
import com.remoteplus.core.iot.transport.UniversalDeviceDispatcher
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.CommandSource
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.EnergyDashboardSummary
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.ExecutionOwner
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SmartPlugDetailUiState(
    val isLoading: Boolean = true,
    val device: SmartDevice? = null,
    val state: SmartDeviceState? = null,
    val selectedPeriod: EnergyPeriod = EnergyPeriod.DAY,
    val tariffIdrPerKwh: Double = 1444.70,
    val energySummary: EnergyDashboardSummary? = null,
    val activeOverchargeRule: AutomationRule? = null,
    val activeOverloadRule: AutomationRule? = null,
    val lastResult: UniversalDispatchResult? = null,
    val isBusy: Boolean = false,
    val statusNote: String? = null,
)

class SmartPlugDetailViewModel(
    private val deviceId: Long,
    private val smartRepo: SmartHomeRepository,
    private val preferencesRepo: AppPreferencesRepository,
    private val dispatcher: UniversalDeviceDispatcher,
    private val energyEngine: EnergyEngine,
    private val scheduler: AutomationScheduler? = null,
) : ViewModel() {
    private val selectedPeriod = MutableStateFlow(EnergyPeriod.DAY)
    private val busyAndFeedback = MutableStateFlow<Pair<Boolean, UniversalDispatchResult?>>(false to null)
    private val statusNote = MutableStateFlow<String?>(null)

    private val dbFlow = combine(
        smartRepo.observeIotDevice(deviceId),
        smartRepo.observeIotDeviceState(deviceId),
        smartRepo.observeAutomationRules(),
        preferencesRepo.preferences,
    ) { dev, devState, rules, prefs ->
        Triple(dev to devState, rules, prefs.tariffIdrPerKwh)
    }

    val uiState: StateFlow<SmartPlugDetailUiState> = combine(
        dbFlow,
        selectedPeriod,
        busyAndFeedback,
        statusNote,
    ) { (devPair, rules, tariff), period, (busy, dispatchRes), note ->
        val (dev, devState) = devPair
        val summary = if (dev != null) {
            energyEngine.computeDeviceSummary(dev.id, period, tariff, ZoneId.systemDefault())
        } else {
            null
        }
        val uid = dev?.universalId.orEmpty()
        val devRules = rules.filter { r -> r.actions.any { it.targetUniversalId == uid } }
        SmartPlugDetailUiState(
            isLoading = false,
            device = dev,
            state = devState,
            selectedPeriod = period,
            tariffIdrPerKwh = tariff,
            energySummary = summary,
            activeOverchargeRule = devRules.firstOrNull { it.ruleType == AutomationRuleType.OVERCHARGE_CUTOFF },
            activeOverloadRule = devRules.firstOrNull { it.ruleType == AutomationRuleType.POWER_THRESHOLD },
            lastResult = dispatchRes,
            isBusy = busy,
            statusNote = note,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SmartPlugDetailUiState(),
    )

    fun selectPeriod(period: EnergyPeriod) {
        selectedPeriod.value = period
    }

    fun togglePower(authenticatedUnlock: Boolean = false, confirmHighRisk: Boolean = false) {
        val dev = uiState.value.device ?: return
        val currentlyOn = uiState.value.state?.powerOn == true
        val targetAction = if (currentlyOn) UniversalActionType.POWER_OFF else UniversalActionType.POWER_ON
        dispatchPlugCommand(dev, targetAction, authenticatedUnlock = authenticatedUnlock, confirmHighRisk = confirmHighRisk)
    }

    fun refreshState() {
        viewModelScope.launch {
            busyAndFeedback.value = true to busyAndFeedback.value.second
            val res = dispatcher.refreshIotDeviceState(deviceId)
            busyAndFeedback.value = false to res
        }
    }

    fun enableAppChildLock() {
        val dev = uiState.value.device ?: return
        viewModelScope.launch {
            smartRepo.saveIotDevice(dev.copy(appChildLock = true))
            statusNote.value = "App Child Lock enabled. Unlocking or switching requires PIN/Biometric."
        }
    }

    fun disableAppChildLockAfterAuth() {
        val dev = uiState.value.device ?: return
        viewModelScope.launch {
            smartRepo.saveIotDevice(dev.copy(appChildLock = false))
            statusNote.value = "App Child Lock disabled after local verification."
        }
    }

    fun setPhysicalChildLock(enabled: Boolean) {
        val dev = uiState.value.device ?: return
        if (DeviceCapability.PHYSICAL_CHILD_LOCK !in dev.capabilities) {
            statusNote.value = "Physical hardware button lock (DP 41) is unsupported by this plug model."
            return
        }
        dispatchPlugCommand(dev, UniversalActionType.SET_PHYSICAL_CHILD_LOCK, boolParam = enabled, authenticatedUnlock = true)
    }

    fun updateCooldownSeconds(seconds: Int) {
        val dev = uiState.value.device ?: return
        val clampedMs = seconds.coerceIn(0, 60) * 1000L
        viewModelScope.launch {
            smartRepo.saveIotDevice(dev.copy(cooldownMs = clampedMs))
            statusNote.value = "Anti Rapid-Tap cooldown set to ${seconds.coerceIn(0, 60)}s."
        }
    }

    fun updateRelayRestoreMode(mode: RelayRestoreMode) {
        val dev = uiState.value.device ?: return
        viewModelScope.launch {
            smartRepo.saveIotDevice(dev.copy(relayRestoreMode = mode))
            dispatchPlugCommand(dev, UniversalActionType.SET_RELAY_RESTORE, strParam = mode.wireValue, authenticatedUnlock = true)
        }
    }

    fun updateLedMode(mode: LedIndicatorMode) {
        val dev = uiState.value.device ?: return
        viewModelScope.launch {
            smartRepo.saveIotDevice(dev.copy(ledMode = mode))
            dispatchPlugCommand(dev, UniversalActionType.SET_LED_MODE, strParam = mode.wireValue, authenticatedUnlock = true)
        }
    }

    fun startCountdown(minutes: Int) {
        val dev = uiState.value.device ?: return
        val safeMinutes = minutes.coerceIn(1, 1440)
        viewModelScope.launch {
            val targetAction = if (uiState.value.state?.powerOn == true) {
                UniversalActionType.POWER_OFF
            } else {
                UniversalActionType.POWER_ON
            }
            val rule = AutomationRule(
                homeId = dev.homeId,
                name = "${dev.name} Countdown (${safeMinutes}m)",
                ruleType = AutomationRuleType.COUNTDOWN,
                enabled = true,
                durationMinutes = safeMinutes,
                timezoneId = ZoneId.systemDefault().id,
                executionOwner = ExecutionOwner.ANDROID_ALARM,
                actions = listOf(AutomationAction(dev.universalId, dev.name, targetAction)),
            )
            smartRepo.saveAutomationRule(rule)
            scheduler?.syncSchedules(smartRepo.listAutomationRules())
            if (DeviceCapability.NATIVE_COUNTDOWN in dev.capabilities) {
                dispatchPlugCommand(dev, UniversalActionType.SET_COUNTDOWN, intParam = safeMinutes * 60, authenticatedUnlock = true)
            }
            statusNote.value = "Countdown set: ${dev.name} -> ${if (targetAction == UniversalActionType.POWER_OFF) "OFF" else "ON"} in ${safeMinutes}m."
        }
    }

    fun saveOverchargeCutoff(enabled: Boolean, watts: Double = 3.0, minutes: Int = 40) {
        val dev = uiState.value.device ?: return
        viewModelScope.launch {
            smartRepo.saveIotDevice(
                dev.copy(
                    overchargeCutoffWatts = if (enabled) watts.coerceIn(0.5, 50.0) else null,
                    overchargeCutoffMinutes = if (enabled) minutes.coerceIn(5, 240) else null,
                ),
            )
            val existing = uiState.value.activeOverchargeRule
            val rule = (existing ?: AutomationRule(
                homeId = dev.homeId,
                name = "${dev.name} Overcharge Cutoff",
                ruleType = AutomationRuleType.OVERCHARGE_CUTOFF,
                actions = listOf(AutomationAction(dev.universalId, dev.name, UniversalActionType.POWER_OFF)),
            )).copy(
                enabled = enabled,
                thresholdWatts = watts.coerceIn(0.5, 50.0),
                belowWattsDurationMinutes = minutes.coerceIn(5, 240),
            )
            smartRepo.saveAutomationRule(rule)
            statusNote.value = if (enabled) {
                "Overcharge Cutoff enabled (< ${"%.1f".format(watts)}W for ${minutes}m -> OFF)."
            } else {
                "Overcharge Cutoff disabled."
            }
        }
    }

    fun saveOverloadThreshold(watts: Double?) {
        val dev = uiState.value.device ?: return
        val cleanWatts = watts?.coerceIn(50.0, 4000.0)
        viewModelScope.launch {
            smartRepo.saveIotDevice(dev.copy(overloadThresholdWatts = cleanWatts))
            val existing = uiState.value.activeOverloadRule
            if (cleanWatts != null) {
                val rule = (existing ?: AutomationRule(
                    homeId = dev.homeId,
                    name = "${dev.name} Power Overload Guard",
                    ruleType = AutomationRuleType.POWER_THRESHOLD,
                    actions = listOf(AutomationAction(dev.universalId, dev.name, UniversalActionType.POWER_OFF)),
                )).copy(enabled = true, thresholdWatts = cleanWatts)
                smartRepo.saveAutomationRule(rule)
                statusNote.value = "Overload guard set to ${"%.0f".format(cleanWatts)} W (software alert/cutoff)."
            } else if (existing != null) {
                smartRepo.saveAutomationRule(existing.copy(enabled = false))
                statusNote.value = "Overload guard disabled."
            }
        }
    }

    suspend fun buildDeviceCsv(): String {
        val dev = uiState.value.device ?: return ""
        return EnergyCsvExporter.toCsv(dev.name, smartRepo.listEnergySamples(dev.id), ZoneId.systemDefault())
    }

    fun dismissNote() {
        statusNote.value = null
    }

    private fun dispatchPlugCommand(
        dev: SmartDevice,
        action: UniversalActionType,
        intParam: Int? = null,
        boolParam: Boolean? = null,
        strParam: String? = null,
        authenticatedUnlock: Boolean = false,
        confirmHighRisk: Boolean = false,
    ) {
        viewModelScope.launch {
            busyAndFeedback.value = true to busyAndFeedback.value.second
            val res = dispatcher.dispatch(
                UniversalCommand(
                    requestId = "ui-${UUID.randomUUID()}",
                    targetUniversalId = dev.universalId,
                    action = action,
                    source = CommandSource.MANUAL_UI,
                    intParam = intParam,
                    boolParam = boolParam,
                    strParam = strParam,
                    authenticatedUnlock = authenticatedUnlock,
                    confirmHighRisk = confirmHighRisk,
                ),
            )
            busyAndFeedback.value = false to res
        }
    }
}
