package com.remoteplus.feature.energy

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.LedIndicatorMode
import com.remoteplus.core.model.RelayRestoreMode
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.StateConfirmationSource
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
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val device = state.device
    val devState = state.state

    var countdownDraft by remember { mutableStateOf("60") }
    var overloadDraft by remember(device?.id, device?.overloadThresholdWatts) {
        mutableStateOf(device?.overloadThresholdWatts?.toInt()?.toString() ?: "")
    }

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
                        Text(
                            text = "${device.room} · ${device.transportType.label} · ${device.ipAddress}:${device.port}",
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

                // Master Power + Telemetry Card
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            PlugMetric(
                                label = "Power",
                                value = devState?.activePowerW?.let { "${"%.1f".format(it)} W" } ?: "—",
                            )
                            PlugMetric(
                                label = "Voltage",
                                value = devState?.voltageV?.let { "${"%.1f".format(it)} V" } ?: "—",
                            )
                            PlugMetric(
                                label = "Current",
                                value = devState?.currentMa?.let { "${"%.0f".format(it)} mA" } ?: "—",
                            )
                            PlugMetric(
                                label = "Total",
                                value = devState?.cumulativeKwh?.let { "${"%.2f".format(it)} kWh" } ?: "—",
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Button(
                                onClick = onTogglePower,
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
                    }
                }

                // Energy History Card
                state.energySummary?.let { summary ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space12),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${"%.3f".format(summary.totalKwh)} kWh · Rp${"%.0f".format(summary.estimatedCostIdr)}",
                                    style = typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                TextButton(
                                    onClick = onExportCsv,
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("CSV")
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
                            EnergyBarChart(
                                buckets = summary.buckets,
                                emptyMessage = "No recorded samples in ${state.selectedPeriod.labelEn.lowercase()} window.",
                            )
                        }
                    }
                }

                // Child Lock & Anti Rapid-Tap Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space16),
                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                    ) {
                        Text(
                            text = "Child Lock & Anti Rapid-Tap",
                            style = typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("App Child Lock (Biometric/PIN)", style = typography.bodyLarge)
                                Text(
                                    "Blocks UI, AI, and normal scenes unless unlocked locally.",
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = device.appChildLock,
                                onCheckedChange = onToggleAppChildLock,
                            )
                        }
                        if (DeviceCapability.PHYSICAL_CHILD_LOCK in device.capabilities) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Physical Button Lock (DP 41)", style = typography.bodyLarge)
                                    Text(
                                        "Disables physical button on the plug hardware.",
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = devState?.physicalChildLock ?: device.physicalChildLock,
                                    onCheckedChange = onTogglePhysicalChildLock,
                                )
                            }
                        } else {
                            Text(
                                text = "Physical Button Lock: Unsupported by this plug profile.",
                                style = typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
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
                    }
                }

                // Hardware Protection & Preferences Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space16),
                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                    ) {
                        Text(
                            text = "Power Safety & Preferences",
                            style = typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Overcharge Cutoff (< 3W for 40m)", style = typography.bodyLarge)
                                Text(
                                    "Turns OFF relay after sustained low standby load.",
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.activeOverchargeRule?.enabled == true,
                                onCheckedChange = { enabled -> onSaveOvercharge(enabled, 3.0, 40) },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = overloadDraft,
                                onValueChange = { overloadDraft = it.filter { ch -> ch.isDigit() } },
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

                        Text("Relay Restore on Power Loss", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            RelayRestoreMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = device.relayRestoreMode == mode,
                                    onClick = { onSelectRelayRestore(mode) },
                                    label = { Text(mode.labelEn) },
                                )
                            }
                        }

                        Text("LED Indicator Mode", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            LedIndicatorMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = device.ledMode == mode,
                                    onClick = { onSelectLedMode(mode) },
                                    label = { Text(mode.labelEn) },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = countdownDraft,
                                onValueChange = { countdownDraft = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Countdown (minutes)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = { onStartCountdown(countdownDraft.toIntOrNull() ?: 60) },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Start")
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenSchedule,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Create Repeat Schedule")
                        }
                    }
                }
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
