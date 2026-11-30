package com.remoteplus.feature.energy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.database.SmartHomeRepository
import com.remoteplus.core.iot.automation.AutomationScheduler
import com.remoteplus.core.iot.automation.SolarCalculator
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
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.ExecutionOwner
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.OperationStats
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.SolarEvent
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalCommand
import com.remoteplus.core.model.UniversalDispatchResult
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PlugDetailTab(val labelEn: String) {
    POWER("Power"),
    TIMER("Timer"),
    ELECTRICITY("Electricity"),
    SETTINGS("Settings"),
}

enum class ElectricitySubTab(val labelEn: String) {
    STATISTICS("Statistics"),
    MONITORING("Operation Monitoring"),
}

data class SmartPlugDetailUiState(
    val isLoading: Boolean = true,
    val device: SmartDevice? = null,
    val state: SmartDeviceState? = null,
    val selectedPeriod: EnergyPeriod = EnergyPeriod.DAY,
    val periodOffset: Int = 0,
    val periodLabel: String = "Today",
    val selectedTab: PlugDetailTab = PlugDetailTab.POWER,
    val electricitySubTab: ElectricitySubTab = ElectricitySubTab.STATISTICS,
    val tariffIdrPerKwh: Double = 1444.70,
    val energySummary: EnergyDashboardSummary? = null,
    val todayKwh: Double = 0.0,
    val monthKwh: Double = 0.0,
    val operationStats: OperationStats = OperationStats(),
    val deviceTimers: List<AutomationRule> = emptyList(),
    val solarLatitude: Double = -6.2088,
    val solarLongitude: Double = 106.8456,
    val sunrisePreview: String = "--:--",
    val sunsetPreview: String = "--:--",
    val recentLockLogs: List<ExecutionLog> = emptyList(),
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
    private val periodOffset = MutableStateFlow(0)
    private val selectedTab = MutableStateFlow(PlugDetailTab.POWER)
    private val electricitySubTab = MutableStateFlow(ElectricitySubTab.STATISTICS)
    private val busyAndFeedback = MutableStateFlow<Pair<Boolean, UniversalDispatchResult?>>(false to null)
    private val statusNote = MutableStateFlow<String?>(null)
    private val energyTick = MutableStateFlow(0L)

    private val dbCoreFlow = combine(
        smartRepo.observeIotDevice(deviceId),
        smartRepo.observeIotDeviceState(deviceId),
        smartRepo.observeAutomationRules(),
        smartRepo.observeExecutionLogs(60),
        preferencesRepo.preferences,
    ) { dev, devState, rules, logs, prefs ->
        PlugDbSnapshot(dev, devState, rules, logs, prefs)
    }

    private data class PlugDbSnapshot(
        val dev: SmartDevice?,
        val devState: SmartDeviceState?,
        val rules: List<AutomationRule>,
        val logs: List<ExecutionLog>,
        val prefs: com.remoteplus.core.database.UserPreferences,
    )

    private data class PlugEnergySnapshot(
        val device: SmartDevice?,
        val state: SmartDeviceState?,
        val selectedPeriod: EnergyPeriod,
        val periodOffset: Int,
        val periodLabel: String,
        val tariffIdrPerKwh: Double,
        val energySummary: EnergyDashboardSummary?,
        val todayKwh: Double,
        val monthKwh: Double,
        val operationStats: OperationStats,
        val deviceTimers: List<AutomationRule>,
        val solarLatitude: Double,
        val solarLongitude: Double,
        val sunrisePreview: String,
        val sunsetPreview: String,
        val recentLockLogs: List<ExecutionLog>,
        val activeOverchargeRule: AutomationRule?,
        val activeOverloadRule: AutomationRule?,
    )

    private val energySnapshotFlow = combine(
        dbCoreFlow,
        selectedPeriod,
        periodOffset,
        smartRepo.observeEnergySamples(deviceId, 0L, Long.MAX_VALUE),
        energyTick,
    ) { db, period, offset, _, _ ->
        val dev = db.dev
        val zone = ZoneId.systemDefault()
        val tariff = db.prefs.tariffIdrPerKwh
        val summary = if (dev != null) {
            energyEngine.computeDeviceSummary(dev.id, period, tariff, zone, periodOffset = offset)
        } else {
            null
        }
        val todaySum = if (dev != null) {
            energyEngine.computeDeviceSummary(dev.id, EnergyPeriod.DAY, tariff, zone, periodOffset = 0)
        } else {
            null
        }
        val monthSum = if (dev != null) {
            energyEngine.computeDeviceSummary(dev.id, EnergyPeriod.MONTH, tariff, zone, periodOffset = 0)
        } else {
            null
        }
        val opStats = if (dev != null) {
            energyEngine.computeOperationStats(dev.id, windowHours = 24)
        } else {
            OperationStats()
        }
        val todayDate = LocalDate.now(zone)
        val sunrise = SolarCalculator.computeSolarTime(
            todayDate,
            db.prefs.solarLatitude,
            db.prefs.solarLongitude,
            zone,
            SolarEvent.SUNRISE,
        )?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "Unavailable (polar)"
        val sunset = SolarCalculator.computeSolarTime(
            todayDate,
            db.prefs.solarLatitude,
            db.prefs.solarLongitude,
            zone,
            SolarEvent.SUNSET,
        )?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "Unavailable (polar)"

        val uid = dev?.universalId.orEmpty()
        val devRules = db.rules.filter { r -> r.actions.any { it.targetUniversalId == uid } }
        val timerTypes = setOf(
            AutomationRuleType.COUNTDOWN,
            AutomationRuleType.SCHEDULE,
            AutomationRuleType.CIRCULATE,
            AutomationRuleType.AUTO_OFF,
            AutomationRuleType.RANDOM,
            AutomationRuleType.ASTRONOMICAL,
        )
        val lockLogs = db.logs.filter { log ->
            val targetMatch = uid.isNotEmpty() &&
                (log.targetSummary.contains(uid) || (dev != null && log.targetSummary.contains(dev.name, ignoreCase = true)))
            targetMatch && (
                log.status.contains("LOCK", ignoreCase = true) ||
                    log.actionSummary.contains("LOCK", ignoreCase = true) ||
                    log.detail.contains("lock", ignoreCase = true) ||
                    log.detail.contains("clear", ignoreCase = true)
                )
        }.take(10)

        PlugEnergySnapshot(
            device = dev,
            state = db.devState,
            selectedPeriod = period,
            periodOffset = offset,
            periodLabel = energyEngine.formatPeriodLabel(period, offset, zone),
            tariffIdrPerKwh = tariff,
            energySummary = summary,
            todayKwh = todaySum?.totalKwh ?: 0.0,
            monthKwh = monthSum?.totalKwh ?: 0.0,
            operationStats = opStats,
            deviceTimers = devRules.filter { it.ruleType in timerTypes },
            solarLatitude = db.prefs.solarLatitude,
            solarLongitude = db.prefs.solarLongitude,
            sunrisePreview = sunrise,
            sunsetPreview = sunset,
            recentLockLogs = lockLogs,
            activeOverchargeRule = devRules.firstOrNull { it.ruleType == AutomationRuleType.OVERCHARGE_CUTOFF },
            activeOverloadRule = devRules.firstOrNull { it.ruleType == AutomationRuleType.POWER_THRESHOLD },
        )
    }

    val uiState: StateFlow<SmartPlugDetailUiState> = combine(
        energySnapshotFlow,
        selectedTab,
        electricitySubTab,
        busyAndFeedback,
        statusNote,
    ) { snap, tab, subTab, busyPair, note ->
        SmartPlugDetailUiState(
            isLoading = false,
            device = snap.device,
            state = snap.state,
            selectedPeriod = snap.selectedPeriod,
            periodOffset = snap.periodOffset,
            periodLabel = snap.periodLabel,
            selectedTab = tab,
            electricitySubTab = subTab,
            tariffIdrPerKwh = snap.tariffIdrPerKwh,
            energySummary = snap.energySummary,
            todayKwh = snap.todayKwh,
            monthKwh = snap.monthKwh,
            operationStats = snap.operationStats,
            deviceTimers = snap.deviceTimers,
            solarLatitude = snap.solarLatitude,
            solarLongitude = snap.solarLongitude,
            sunrisePreview = snap.sunrisePreview,
            sunsetPreview = snap.sunsetPreview,
            recentLockLogs = snap.recentLockLogs,
            activeOverchargeRule = snap.activeOverchargeRule,
            activeOverloadRule = snap.activeOverloadRule,
            lastResult = busyPair.second,
            isBusy = busyPair.first,
            statusNote = note,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SmartPlugDetailUiState(),
    )

    fun selectTab(tab: PlugDetailTab) {
        selectedTab.value = tab
    }

    fun selectElectricitySubTab(subTab: ElectricitySubTab) {
        electricitySubTab.value = subTab
    }

    fun selectPeriod(period: EnergyPeriod) {
        selectedPeriod.value = period
        periodOffset.value = 0
    }

    fun previousPeriod() {
        periodOffset.value = periodOffset.value - 1
    }

    fun nextPeriod() {
        if (periodOffset.value < 0) {
            periodOffset.value = periodOffset.value + 1
        }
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
        val lat = uiState.value.solarLatitude
        val lon = uiState.value.solarLongitude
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
            scheduler?.syncSchedules(smartRepo.listAutomationRules(), latitude = lat, longitude = lon)
            if (DeviceCapability.NATIVE_COUNTDOWN in dev.capabilities) {
                dispatchPlugCommand(dev, UniversalActionType.SET_COUNTDOWN, intParam = safeMinutes * 60, authenticatedUnlock = true)
            }
            statusNote.value = "Countdown set: ${dev.name} -> ${if (targetAction == UniversalActionType.POWER_OFF) "OFF" else "ON"} in ${safeMinutes}m."
        }
    }

    fun createTimerRule(
        type: AutomationRuleType,
        turnOn: Boolean,
        hour: Int = 18,
        minute: Int = 0,
        endHour: Int = 22,
        endMinute: Int = 0,
        durationMinutes: Int = 30,
        circulateOnMinutes: Int = 15,
        circulateOffMinutes: Int = 15,
        inchingSeconds: Int = 60,
        solarEvent: SolarEvent = SolarEvent.SUNSET,
        solarOffsetMinutes: Int = 0,
    ) {
        val dev = uiState.value.device ?: return
        val current = uiState.value
        val targetAction = if (turnOn) UniversalActionType.POWER_ON else UniversalActionType.POWER_OFF
        val cleanName = when (type) {
            AutomationRuleType.COUNTDOWN -> "${dev.name} Countdown (${durationMinutes.coerceIn(1, 1440)}m)"
            AutomationRuleType.SCHEDULE -> "${dev.name} Schedule (${"%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))})"
            AutomationRuleType.CIRCULATE -> "${dev.name} Circulate (${circulateOnMinutes.coerceIn(1, 240)}/${circulateOffMinutes.coerceIn(1, 240)}m)"
            AutomationRuleType.RANDOM -> "${dev.name} Random (${"%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))}–${"%02d:%02d".format(endHour.coerceIn(0, 23), endMinute.coerceIn(0, 59))})"
            AutomationRuleType.AUTO_OFF -> "${dev.name} Inching (${inchingSeconds.coerceIn(2, 86_400)}s)"
            AutomationRuleType.ASTRONOMICAL -> "${dev.name} ${solarEvent.labelEn} (${if (solarOffsetMinutes >= 0) "+$solarOffsetMinutes" else solarOffsetMinutes}m)"
            else -> "${dev.name} ${type.labelEn}"
        }
        viewModelScope.launch {
            val safeDuration = durationMinutes.coerceIn(1, 1440)
            val safeInching = inchingSeconds.coerceIn(2, 86_400)
            val rule = AutomationRule(
                homeId = dev.homeId,
                name = cleanName,
                ruleType = type,
                enabled = true,
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                endHour = endHour.coerceIn(0, 23),
                endMinute = endMinute.coerceIn(0, 59),
                daysOfWeekMask = 127,
                durationMinutes = safeDuration,
                circulateOnMinutes = circulateOnMinutes.coerceIn(1, 240),
                circulateOffMinutes = circulateOffMinutes.coerceIn(1, 240),
                inchingSeconds = safeInching,
                solarEvent = if (type == AutomationRuleType.ASTRONOMICAL) solarEvent else null,
                solarOffsetMinutes = solarOffsetMinutes.coerceIn(-120, 120),
                timezoneId = ZoneId.systemDefault().id,
                executionOwner = ExecutionOwner.ANDROID_ALARM,
                actions = listOf(AutomationAction(dev.universalId, dev.name, targetAction)),
            )
            smartRepo.saveAutomationRule(rule)
            scheduler?.syncSchedules(
                rules = smartRepo.listAutomationRules(),
                latitude = current.solarLatitude,
                longitude = current.solarLongitude,
            )
            if (type == AutomationRuleType.COUNTDOWN && DeviceCapability.NATIVE_COUNTDOWN in dev.capabilities) {
                dispatchPlugCommand(dev, UniversalActionType.SET_COUNTDOWN, intParam = safeDuration * 60, authenticatedUnlock = true)
            } else if (type == AutomationRuleType.AUTO_OFF && DeviceCapability.INCHING in dev.capabilities) {
                dispatchPlugCommand(dev, UniversalActionType.SET_INCHING, boolParam = true, intParam = safeInching, authenticatedUnlock = true)
            }
            statusNote.value = "Saved timer: $cleanName."
        }
    }

    fun toggleTimer(ruleId: Long, enabled: Boolean) {
        val current = uiState.value
        viewModelScope.launch {
            val existing = smartRepo.getAutomationRule(ruleId) ?: return@launch
            smartRepo.saveAutomationRule(existing.copy(enabled = enabled))
            scheduler?.syncSchedules(
                rules = smartRepo.listAutomationRules(),
                latitude = current.solarLatitude,
                longitude = current.solarLongitude,
            )
            statusNote.value = "'${existing.name}' ${if (enabled) "enabled" else "paused"}."
        }
    }

    fun deleteTimer(ruleId: Long) {
        val current = uiState.value
        viewModelScope.launch {
            smartRepo.deleteAutomationRule(ruleId)
            scheduler?.syncSchedules(
                rules = smartRepo.listAutomationRules(),
                latitude = current.solarLatitude,
                longitude = current.solarLongitude,
            )
            statusNote.value = "Timer deleted."
        }
    }

    fun saveSolarCoordinates(latitude: Double, longitude: Double) {
        val safeLat = latitude.coerceIn(-90.0, 90.0)
        val safeLon = longitude.coerceIn(-180.0, 180.0)
        viewModelScope.launch {
            preferencesRepo.setSolarCoordinates(safeLat, safeLon)
            scheduler?.syncSchedules(
                rules = smartRepo.listAutomationRules(),
                latitude = safeLat,
                longitude = safeLon,
            )
            statusNote.value = "Saved offline solar coordinates (${"%.4f".format(safeLat)}, ${"%.4f".format(safeLon)})."
        }
    }

    fun clearLocalEnergyData(alsoAttemptHardwareReset: Boolean = false) {
        val dev = uiState.value.device ?: return
        viewModelScope.launch {
            val remaining = energyEngine.clearLocalEnergyAndVerify(dev.id)
            energyTick.value = System.currentTimeMillis()
            if (alsoAttemptHardwareReset && DeviceCapability.ENERGY_CLEAR_HARDWARE in dev.capabilities) {
                dispatchPlugCommand(
                    dev,
                    UniversalActionType.CLEAR_ENERGY_HARDWARE,
                    authenticatedUnlock = true,
                    confirmHighRisk = true,
                )
            }
            statusNote.value = "Cleared local Room energy history ($remaining samples remaining)."
        }
    }

    fun saveOverchargeCutoff(enabled: Boolean, watts: Double = 3.0, minutes: Int = 40, graceMinutes: Int = 2) {
        val dev = uiState.value.device ?: return
        val safeWatts = watts.coerceIn(0.5, 50.0)
        val safeMinutes = minutes.coerceIn(5, 240)
        val safeGrace = graceMinutes.coerceIn(0, 60)
        viewModelScope.launch {
            smartRepo.saveIotDevice(
                dev.copy(
                    overchargeCutoffWatts = if (enabled) safeWatts else null,
                    overchargeCutoffMinutes = if (enabled) safeMinutes else null,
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
                thresholdWatts = safeWatts,
                belowWattsDurationMinutes = safeMinutes,
                durationMinutes = safeGrace,
            )
            smartRepo.saveAutomationRule(rule)
            statusNote.value = if (enabled) {
                "Smart Off enabled (< ${"%.1f".format(safeWatts)} W for ${safeMinutes}m, grace ${safeGrace}m -> OFF)."
            } else {
                "Smart Off disabled."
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
