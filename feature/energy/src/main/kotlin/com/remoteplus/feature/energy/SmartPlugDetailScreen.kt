package com.remoteplus.feature.energy

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.EnergyBarChart
import com.remoteplus.core.designsystem.PlugSketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.TelemetryTrendChart
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SolarEvent
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalDispatchStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun SmartPlugDetailRoute(
    viewModel: SmartPlugDetailViewModel,
    onBack: () -> Unit,
    onRequestAuth: (reason: String, onVerified: () -> Unit) -> Unit,
    onOpenAutomationEditor: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val csv = viewModel.buildDeviceCsv()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    SmartPlugDetailScreen(
        state = state,
        onBack = onBack,
        onTogglePower = {
            val dev = state.device
            if (dev?.appChildLock == true) {
                onRequestAuth("Authenticate to switch Child-Locked plug '${dev.name}'") {
                    viewModel.togglePower(authenticatedUnlock = true)
                }
            } else {
                viewModel.togglePower(authenticatedUnlock = false)
            }
        },
        onRefreshState = viewModel::refreshState,
        onSelectPeriod = viewModel::selectPeriod,
        onToggleAppChildLock = { enable ->
            if (enable) {
                viewModel.enableAppChildLock()
            } else {
                onRequestAuth("Authenticate to disable App Child Lock") {
                    viewModel.disableAppChildLockAfterAuth()
                }
            }
        },
        onTogglePhysicalChildLock = { enable -> viewModel.setPhysicalChildLock(enable) },
        onSetCooldownSec = viewModel::updateCooldownSeconds,
        onSelectRelayRestore = viewModel::updateRelayRestoreMode,
        onSelectLedMode = viewModel::updateLedMode,
        onStartCountdown = viewModel::startCountdown,
        onSaveOvercharge = viewModel::saveOverchargeCutoff,
        onSaveOverload = viewModel::saveOverloadThreshold,
        onExportCsv = {
            val slug = (state.device?.name ?: "plug").lowercase().replace(Regex("[^a-z0-9]+"), "-")
            exportLauncher.launch("remoteplus-$slug.csv")
        },
        onOpenSchedule = {
            state.device?.let { onOpenAutomationEditor(it.universalId) }
        },
        onSelectTab = viewModel::selectTab,
        onSelectElectricitySubTab = viewModel::selectElectricitySubTab,
        onPreviousPeriod = viewModel::previousPeriod,
        onNextPeriod = viewModel::nextPeriod,
        onCreateTimerRule = viewModel::createTimerRule,
        onToggleTimer = viewModel::toggleTimer,
        onDeleteTimer = viewModel::deleteTimer,
        onSaveSolarCoordinates = viewModel::saveSolarCoordinates,
        onClearLocalEnergyData = viewModel::clearLocalEnergyData,
        onConfirmHighRiskPower = {
            val dev = state.device
            if (dev?.appChildLock == true) {
                onRequestAuth("Authenticate to turn ON high-risk '${dev.name}'") {
                    viewModel.togglePower(authenticatedUnlock = true, confirmHighRisk = true)
                }
            } else {
                viewModel.togglePower(authenticatedUnlock = false, confirmHighRisk = true)
            }
        },
    )
}

@Composable
fun SmartPlugDetailScreen(
    state: SmartPlugDetailUiState,
    onBack: () -> Unit,
    onTogglePower: () -> Unit,
    onRefreshState: () -> Unit,
    onSelectPeriod: (EnergyPeriod) -> Unit,
    onToggleAppChildLock: (Boolean) -> Unit,
    onTogglePhysicalChildLock: (Boolean) -> Unit,
    onSetCooldownSec: (Int) -> Unit,
    onSelectRelayRestore: (RelayRestoreMode) -> Unit,
    onSelectLedMode: (LedIndicatorMode) -> Unit,
    onStartCountdown: (Int) -> Unit,
    onSaveOvercharge: (Boolean, Double, Int) -> Unit,
    onSaveOverload: (Double?) -> Unit,
    onExportCsv: () -> Unit,
    onOpenSchedule: () -> Unit,
    onSelectTab: (PlugDetailTab) -> Unit = {},
    onSelectElectricitySubTab: (ElectricitySubTab) -> Unit = {},
    onPreviousPeriod: () -> Unit = {},
    onNextPeriod: () -> Unit = {},
    onCreateTimerRule: (
        type: AutomationRuleType,
        turnOn: Boolean,
        hour: Int,
        minute: Int,
        endHour: Int,
        endMinute: Int,
        durationMinutes: Int,
        circulateOnMinutes: Int,
        circulateOffMinutes: Int,
        inchingSeconds: Int,
        solarEvent: SolarEvent,
        solarOffsetMinutes: Int,
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onToggleTimer: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteTimer: (Long) -> Unit = {},
    onSaveSolarCoordinates: (Double, Double) -> Unit = { _, _ -> },
    onClearLocalEnergyData: (Boolean) -> Unit = {},
    onConfirmHighRiskPower: () -> Unit = onTogglePower,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val device = state.device
    val devState = state.state

    var showHighRiskDialog by remember { mutableStateOf(false) }
    var showClearEnergyDialog by remember { mutableStateOf(false) }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Layout.maxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(Layout.space24),
                verticalArrangement = Arrangement.spacedBy(Layout.space16),
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text("Back")
                }

                if (state.isLoading || device == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(if (state.isLoading) "Loading smart plug…" else "Smart device not found.")
                    return@Column
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.name,
                            style = typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        val highRiskTag = if (device.isHighRiskLoad || device.category == DeviceCategory.SMART_PUMP) {
                            " · High-Risk Load"
                        } else {
                            ""
                        }
                        Text(
                            text = "${device.room} · ${device.transportType.label} · ${device.ipAddress}:${device.port}$highRiskTag",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    PlugSketch(modifier = Modifier.size(64.dp))
                }

                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                state.lastResult?.let { res ->
                    ReceiptBanner(
                        title = "Dispatch: ${res.status.name}",
                        detail = res.message,
                        isPositive = res.status == UniversalDispatchStatus.CONFIRMED || res.status == UniversalDispatchStatus.ACKNOWLEDGED,
                    )
                }

                state.statusNote?.let { note ->
                    ReceiptBanner(title = "Smart Plug Settings", detail = note, isPositive = true)
                }

                // Tuya-parity 4-Tab Bar: Power | Timer | Electricity | Settings
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    PlugDetailTab.entries.forEach { tab ->
                        FilterChip(
                            selected = state.selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            label = { Text(tab.labelEn) },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        )
                    }
                }

                when (state.selectedTab) {
                    PlugDetailTab.POWER -> PlugPowerTab(
                        state = state,
                        onPowerTap = {
                            val isOn = devState?.powerOn == true
                            val isHighRisk = device.isHighRiskLoad || device.category == DeviceCategory.SMART_PUMP
                            if (isHighRisk && !isOn) {
                                showHighRiskDialog = true
                            } else {
                                onTogglePower()
                            }
                        },
                        onRefreshState = onRefreshState,
                        onJumpTimer = { onSelectTab(PlugDetailTab.TIMER) },
                        onJumpElectricity = { onSelectTab(PlugDetailTab.ELECTRICITY) },
                    )
                    PlugDetailTab.TIMER -> PlugTimerTab(
                        state = state,
                        onStartCountdown = onStartCountdown,
                        onCreateTimerRule = onCreateTimerRule,
                        onToggleTimer = onToggleTimer,
                        onDeleteTimer = onDeleteTimer,
                        onSaveSolarCoordinates = onSaveSolarCoordinates,
                        onOpenSchedule = onOpenSchedule,
                    )
                    PlugDetailTab.ELECTRICITY -> PlugElectricityTab(
                        state = state,
                        onSelectSubTab = onSelectElectricitySubTab,
                        onSelectPeriod = onSelectPeriod,
                        onPreviousPeriod = onPreviousPeriod,
                        onNextPeriod = onNextPeriod,
                        onExportCsv = onExportCsv,
                    )
                    PlugDetailTab.SETTINGS -> PlugSettingsTab(
                        state = state,
                        onToggleAppChildLock = onToggleAppChildLock,
                        onTogglePhysicalChildLock = onTogglePhysicalChildLock,
                        onSetCooldownSec = onSetCooldownSec,
                        onSelectRelayRestore = onSelectRelayRestore,
                        onSelectLedMode = onSelectLedMode,
                        onSaveOvercharge = onSaveOvercharge,
                        onSaveOverload = onSaveOverload,
                        onOpenClearDialog = { showClearEnergyDialog = true },
                    )
                }
                Spacer(modifier = Modifier.height(Layout.space16))
            }
        }
    }

    if (showHighRiskDialog && device != null) {
        AlertDialog(
            onDismissRequest = { showHighRiskDialog = false },
            title = { Text("High-Risk Pump / Load Confirmation") },
            text = {
                Text("'${device.name}' is flagged as a high-risk load. Verify water pump or connected appliance safety before turning power ON.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showHighRiskDialog = false
                        onConfirmHighRiskPower()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Confirm Turn ON", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showHighRiskDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showClearEnergyDialog && device != null) {
        val supportsHardwareClear = DeviceCapability.ENERGY_CLEAR_HARDWARE in device.capabilities
        var alsoHardware by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showClearEnergyDialog = false },
            title = { Text("Clear Power Data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    Text("Deletes all recorded Room energy history samples for '${device.name}'. This cannot be undone.")
                    if (supportsHardwareClear) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = alsoHardware, onCheckedChange = { alsoHardware = it })
                            Text("Also attempt DP 25 hardware meter reset over LAN")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearEnergyDialog = false
                        onClearLocalEnergyData(alsoHardware)
                    },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Clear Data", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearEnergyDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun PlugPowerTab(
    state: SmartPlugDetailUiState,
    onPowerTap: () -> Unit,
    onRefreshState: () -> Unit,
    onJumpTimer: () -> Unit,
    onJumpElectricity: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val devState = state.state
    val isOn = devState?.powerOn == true
    val stale = devState?.isStale(System.currentTimeMillis(), RemoteTimeouts.TELEMETRY_STALE_MS) != false
    val badge = when (devState?.confirmationSource) {
        StateConfirmationSource.READBACK_CONFIRMED -> if (stale) "Confirmed (Stale)" else "Confirmed Readback"
        StateConfirmationSource.ACKNOWLEDGED -> "Acknowledged"
        StateConfirmationSource.SENT_UNVERIFIED -> "Sent (Unverified)"
        StateConfirmationSource.STALE -> "Stale Readout"
        else -> "Offline / Unreachable"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (isOn) colors.primaryContainer else colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space20),
            verticalArrangement = Arrangement.spacedBy(Layout.space12),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = when (devState?.powerOn) {
                        true -> "Power: ON"
                        false -> "Power: OFF"
                        null -> "Power: Unknown"
                    },
                    style = typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(text = badge, style = typography.labelMedium)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PlugMetric("Power", devState?.activePowerW?.let { "${"%.1f".format(it)} W" } ?: "—")
                PlugMetric("Voltage", devState?.voltageV?.let { "${"%.1f".format(it)} V" } ?: "—")
                PlugMetric("Current", devState?.currentMa?.let { "${"%.0f".format(it)} mA" } ?: "—")
                PlugMetric("PF", state.operationStats.powerFactor?.let { "%.2f".format(it) } ?: "—")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PlugMetric("Today kWh", "%.3f".format(state.todayKwh))
                PlugMetric("Month kWh", "%.3f".format(state.monthKwh))
                PlugMetric("Total", devState?.cumulativeKwh?.let { "${"%.2f".format(it)} kWh" } ?: "—")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                Button(
                    onClick = onPowerTap,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(if (isOn) "Turn OFF" else "Turn ON")
                }
                OutlinedButton(
                    onClick = onRefreshState,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Refresh")
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                OutlinedButton(
                    onClick = onJumpTimer,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Timers & Solar")
                }
                OutlinedButton(
                    onClick = onJumpElectricity,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Electricity Stats")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlugTimerTab(
    state: SmartPlugDetailUiState,
    onStartCountdown: (Int) -> Unit,
    onCreateTimerRule: (
        type: AutomationRuleType,
        turnOn: Boolean,
        hour: Int,
        minute: Int,
        endHour: Int,
        endMinute: Int,
        durationMinutes: Int,
        circulateOnMinutes: Int,
        circulateOffMinutes: Int,
        inchingSeconds: Int,
        solarEvent: SolarEvent,
        solarOffsetMinutes: Int,
    ) -> Unit,
    onToggleTimer: (Long, Boolean) -> Unit,
    onDeleteTimer: (Long) -> Unit,
    onSaveSolarCoordinates: (Double, Double) -> Unit,
    onOpenSchedule: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var timerMode by remember { mutableStateOf(AutomationRuleType.COUNTDOWN) }
    var turnOn by remember { mutableStateOf(true) }
    var hourText by remember { mutableStateOf("18") }
    var minuteText by remember { mutableStateOf("0") }
    var endHourText by remember { mutableStateOf("22") }
    var endMinuteText by remember { mutableStateOf("0") }
    var countdownMinText by remember { mutableStateOf("60") }
    var circOnText by remember { mutableStateOf("15") }
    var circOffText by remember { mutableStateOf("15") }
    var inchingSecText by remember { mutableStateOf("60") }
    var solarEvent by remember { mutableStateOf(SolarEvent.SUNSET) }
    var solarOffsetText by remember { mutableStateOf("0") }
    var latText by remember(state.solarLatitude) { mutableStateOf(state.solarLatitude.toString()) }
    var lonText by remember(state.solarLongitude) { mutableStateOf(state.solarLongitude.toString()) }

    val supportedTimerModes = listOf(
        AutomationRuleType.COUNTDOWN to "Countdown",
        AutomationRuleType.SCHEDULE to "Schedule",
        AutomationRuleType.CIRCULATE to "Circulate",
        AutomationRuleType.RANDOM to "Random",
        AutomationRuleType.AUTO_OFF to "Inching",
        AutomationRuleType.ASTRONOMICAL to "Astronomical",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(modifier = Modifier.padding(Layout.space16), verticalArrangement = Arrangement.spacedBy(Layout.space12)) {
            Text("6-Mode Plug Timers", style = typography.titleMedium, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                supportedTimerModes.forEach { (mode, label) ->
                    FilterChip(
                        selected = timerMode == mode,
                        onClick = { timerMode = mode },
                        label = { Text(label) },
                    )
                }
            }
            if (timerMode != AutomationRuleType.COUNTDOWN && timerMode != AutomationRuleType.AUTO_OFF) {
                Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    FilterChip(selected = turnOn, onClick = { turnOn = true }, label = { Text("Turn ON") })
                    FilterChip(selected = !turnOn, onClick = { turnOn = false }, label = { Text("Turn OFF") })
                }
            }
            when (timerMode) {
                AutomationRuleType.COUNTDOWN -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = countdownMinText,
                            onValueChange = { countdownMinText = it.filter(Char::isDigit) },
                            label = { Text("Countdown (minutes)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { onStartCountdown(countdownMinText.toIntOrNull() ?: 60) },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Start")
                        }
                    }
                }
                AutomationRuleType.SCHEDULE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Hour (0–23)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = minuteText,
                            onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Minute (0–59)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                AutomationRuleType.CIRCULATE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Start Hr") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = endHourText,
                            onValueChange = { endHourText = it.filter(Char::isDigit).take(2) },
                            label = { Text("End Hr") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedTextField(
                            value = circOnText,
                            onValueChange = { circOnText = it.filter(Char::isDigit) },
                            label = { Text("ON (min)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = circOffText,
                            onValueChange = { circOffText = it.filter(Char::isDigit) },
                            label = { Text("OFF (min)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                AutomationRuleType.RANDOM -> {
                    Text(
                        text = "Applies deterministic random start jitter within the selected window.",
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Window Start Hr") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = endHourText,
                            onValueChange = { endHourText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Window End Hr") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                AutomationRuleType.AUTO_OFF -> {
                    OutlinedTextField(
                        value = inchingSecText,
                        onValueChange = { inchingSecText = it.filter(Char::isDigit) },
                        label = { Text("Auto-OFF after every switch-ON (seconds)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AutomationRuleType.ASTRONOMICAL -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        SolarEvent.entries.forEach { ev ->
                            val preview = if (ev == SolarEvent.SUNRISE) state.sunrisePreview else state.sunsetPreview
                            FilterChip(
                                selected = solarEvent == ev,
                                onClick = { solarEvent = ev },
                                label = { Text("${ev.labelEn} ($preview)") },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = solarOffsetText,
                        onValueChange = { v -> solarOffsetText = v.filter { it.isDigit() || it == '-' } },
                        label = { Text("Solar Offset (minutes, e.g. -15 or +30)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = latText,
                            onValueChange = { latText = it },
                            label = { Text("Latitude") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = lonText,
                            onValueChange = { lonText = it },
                            label = { Text("Longitude") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                val lat = latText.toDoubleOrNull()
                                val lon = lonText.toDoubleOrNull()
                                if (lat != null && lon != null) onSaveSolarCoordinates(lat, lon)
                            },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Set")
                        }
                    }
                }
                else -> Unit
            }
            if (timerMode != AutomationRuleType.COUNTDOWN) {
                Button(
                    onClick = {
                        onCreateTimerRule(
                            timerMode,
                            if (timerMode == AutomationRuleType.AUTO_OFF) false else turnOn,
                            hourText.toIntOrNull() ?: 18,
                            minuteText.toIntOrNull() ?: 0,
                            endHourText.toIntOrNull() ?: 22,
                            endMinuteText.toIntOrNull() ?: 0,
                            countdownMinText.toIntOrNull() ?: 30,
                            circOnText.toIntOrNull() ?: 15,
                            circOffText.toIntOrNull() ?: 15,
                            inchingSecText.toIntOrNull() ?: 60,
                            solarEvent,
                            solarOffsetText.toIntOrNull() ?: 0,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Save ${timerMode.labelEn}")
                }
            }
            OutlinedButton(
                onClick = onOpenSchedule,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
            ) {
                Text("Open Full Automation Editor")
            }
        }
    }

    Text("Active Timers (${state.deviceTimers.size})", style = typography.titleMedium, fontWeight = FontWeight.Bold)
    if (state.deviceTimers.isEmpty()) {
        Text("No active timers on this plug yet.", style = typography.bodySmall, color = colors.onSurfaceVariant)
    } else {
        state.deviceTimers.forEach { rule ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outline),
            ) {
                Row(
                    modifier = Modifier.padding(Layout.space12),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rule.name, style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        val actionTxt = rule.actions.firstOrNull()?.action?.let {
                            if (it == UniversalActionType.POWER_ON) "ON" else "OFF"
                        } ?: "Action"
                        Text(
                            text = "${rule.ruleType.labelEn} · $actionTxt · ${rule.lastOutcome}",
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { onToggleTimer(rule.id, it) },
                    )
                    TextButton(
                        onClick = { onDeleteTimer(rule.id) },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Del", color = colors.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlugElectricityTab(
    state: SmartPlugDetailUiState,
    onSelectSubTab: (ElectricitySubTab) -> Unit,
    onSelectPeriod: (EnergyPeriod) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onExportCsv: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var selectedBucketIndex by remember(state.selectedPeriod, state.periodOffset) { mutableStateOf<Int?>(null) }

    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
        ElectricitySubTab.entries.forEach { sub ->
            FilterChip(
                selected = state.electricitySubTab == sub,
                onClick = { onSelectSubTab(sub) },
                label = { Text(sub.labelEn) },
                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
            )
        }
    }

    when (state.electricitySubTab) {
        ElectricitySubTab.STATISTICS -> {
            state.energySummary?.let { summary ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(modifier = Modifier.padding(Layout.space16), verticalArrangement = Arrangement.spacedBy(Layout.space12)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            PlugMetric("Today", "${"%.3f".format(state.todayKwh)} kWh")
                            PlugMetric("This Month", "${"%.3f".format(state.monthKwh)} kWh")
                            TextButton(onClick = onExportCsv, modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch)) {
                                Text("Export CSV")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            EnergyPeriod.entries.forEach { p ->
                                FilterChip(
                                    selected = state.selectedPeriod == p,
                                    onClick = { onSelectPeriod(p) },
                                    label = { Text(p.labelEn) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onPreviousPeriod, modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch)) {
                                Text("< Prev")
                            }
                            Text(state.periodLabel, style = typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextButton(
                                onClick = onNextPeriod,
                                enabled = state.periodOffset < 0,
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Next >")
                            }
                        }
                        Text(
                            text = "${"%.3f".format(summary.totalKwh)} kWh · Rp${"%.0f".format(summary.estimatedCostIdr)}",
                            style = typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        EnergyBarChart(
                            buckets = summary.buckets,
                            emptyMessage = "No recorded samples in ${state.periodLabel}.",
                            selectedIndex = selectedBucketIndex,
                            onSelectBucket = { idx ->
                                selectedBucketIndex = if (selectedBucketIndex == idx) null else idx
                            },
                        )
                    }
                }
            }
        }
        ElectricitySubTab.MONITORING -> {
            val stats = state.operationStats
            val devState = state.state
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outline),
            ) {
                Column(modifier = Modifier.padding(Layout.space16), verticalArrangement = Arrangement.spacedBy(Layout.space12)) {
                    Text("24h Operation Monitoring", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        PlugMetric("Live W", devState?.activePowerW?.let { "${"%.1f".format(it)}" } ?: "—")
                        PlugMetric("Volts", devState?.voltageV?.let { "${"%.1f".format(it)}" } ?: "—")
                        PlugMetric("mA", devState?.currentMa?.let { "${"%.0f".format(it)}" } ?: "—")
                        PlugMetric("PF", stats.powerFactor?.let { "%.2f".format(it) } ?: "—")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        PlugMetric("Min W", "%.1f".format(stats.minWatts))
                        PlugMetric("Avg W", "%.1f".format(stats.avgWatts))
                        PlugMetric("Max W", "%.1f".format(stats.maxWatts))
                        PlugMetric("Active", "${stats.activeDurationMinutes}m")
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = if (stats.faultCode != 0) colors.errorContainer else colors.surfaceVariant,
                    ) {
                        Text(
                            text = if (stats.faultCode != 0) {
                                "Fault Status: Code #${stats.faultCode} reported via Tuya DP 26 — inspect load immediately."
                            } else {
                                "Fault Status: Normal (DP 26 = 0 · ${stats.sampleCount} samples analyzed)"
                            },
                            style = typography.bodySmall,
                            color = if (stats.faultCode != 0) colors.onErrorContainer else colors.onSurfaceVariant,
                            modifier = Modifier.padding(Layout.space12),
                        )
                    }
                    TelemetryTrendChart(
                        points = stats.trendPoints,
                        unit = "W",
                        emptyMessage = "No 24h power telemetry samples recorded yet.",
                    )
                }
            }
        }
    }
}

@Composable
private fun PlugSettingsTab(
    state: SmartPlugDetailUiState,
    onToggleAppChildLock: (Boolean) -> Unit,
    onTogglePhysicalChildLock: (Boolean) -> Unit,
    onSetCooldownSec: (Int) -> Unit,
    onSelectRelayRestore: (RelayRestoreMode) -> Unit,
    onSelectLedMode: (LedIndicatorMode) -> Unit,
    onSaveOvercharge: (Boolean, Double, Int) -> Unit,
    onSaveOverload: (Double?) -> Unit,
    onOpenClearDialog: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val device = state.device ?: return
    val devState = state.state
    var overloadDraft by remember(device.id, device.overloadThresholdWatts) {
        mutableStateOf(device.overloadThresholdWatts?.toInt()?.toString() ?: "")
    }

    // Section 1: Safety & Child Lock
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(modifier = Modifier.padding(Layout.space16), verticalArrangement = Arrangement.spacedBy(Layout.space12)) {
            Text("1. Child Lock & Anti Rapid-Tap", style = typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("App Child Lock (Biometric/PIN)", style = typography.bodyLarge)
                    Text("Blocks UI, AI, and normal scenes unless unlocked locally.", style = typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Switch(checked = device.appChildLock, onCheckedChange = onToggleAppChildLock)
            }
            if (DeviceCapability.PHYSICAL_CHILD_LOCK in device.capabilities) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Physical Button Lock (DP 41)", style = typography.bodyLarge)
                        Text("Disables physical relay toggle on the plug hardware.", style = typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Switch(checked = devState?.physicalChildLock ?: device.physicalChildLock, onCheckedChange = onTogglePhysicalChildLock)
                }
                Text(
                    text = "Hardware notice: Local firmware on many Tuya plugs still allows 4x physical presses or power cycling to override button lockouts.",
                    style = typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                Text("Physical Button Lock: Unsupported by this plug profile.", style = typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text("Anti Rapid-Tap Cooldown: ${device.cooldownMs / 1000L}s", style = typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                listOf(0, 2, 5, 10).forEach { sec ->
                    FilterChip(
                        selected = (device.cooldownMs / 1000L).toInt() == sec,
                        onClick = { onSetCooldownSec(sec) },
                        label = { Text(if (sec == 0) "Off" else "${sec}s") },
                    )
                }
            }
            if (state.recentLockLogs.isNotEmpty()) {
                Text("Recent Lock / Safety Events", style = typography.labelLarge)
                state.recentLockLogs.take(4).forEach { log ->
                    Text("${log.actionSummary} · ${log.detail}", style = typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }

    // Section 2 & 3: Relay Status & Light Mode
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(modifier = Modifier.padding(Layout.space16), verticalArrangement = Arrangement.spacedBy(Layout.space12)) {
            Text("2. Relay Restore Behavior (Power Loss)", style = typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                RelayRestoreMode.entries.forEach { mode ->
                    FilterChip(
                        selected = device.relayRestoreMode == mode,
                        onClick = { onSelectRelayRestore(mode) },
                        label = { Text(mode.labelEn) },
                    )
                }
            }
            Text("3. LED Indicator Light Mode", style = typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                LedIndicatorMode.entries.forEach { mode ->
                    FilterChip(
                        selected = device.ledMode == mode,
                        onClick = { onSelectLedMode(mode) },
                        label = { Text(mode.labelEn) },
                    )
                }
            }
        }
    }

    // Section 4: Overcharge & Overload
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(modifier = Modifier.padding(Layout.space16), verticalArrangement = Arrangement.spacedBy(Layout.space12)) {
            Text("4. Overcharge & Overload Guard", style = typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Overcharge Cutoff (< 3W for 40m)", style = typography.bodyLarge)
                    Text("Turns OFF relay after sustained low standby load.", style = typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Switch(
                    checked = state.activeOverchargeRule?.enabled == true,
                    onCheckedChange = { enabled -> onSaveOvercharge(enabled, 3.0, 40) },
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = overloadDraft,
                    onValueChange = { overloadDraft = it.filter(Char::isDigit) },
                    label = { Text("Overload Cutoff (Watts)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { onSaveOverload(overloadDraft.toDoubleOrNull()) },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Apply")
                }
            }
            Text(
                text = "Software monitoring notice: Android alerts/cutoff cannot replace certified hardware circuit breakers or fuses.",
                style = typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }

    // Section 5: Clear Power Data
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(modifier = Modifier.padding(Layout.space16), verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
            Text("5. Data Maintenance", style = typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedButton(
                onClick = onOpenClearDialog,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
            ) {
                Text("Clear Power Data", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PlugMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}
