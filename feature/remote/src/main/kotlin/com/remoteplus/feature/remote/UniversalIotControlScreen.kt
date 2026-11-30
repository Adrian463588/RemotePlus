package com.remoteplus.feature.remote

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.CategorySketch
import com.remoteplus.core.designsystem.CurtainPreviewSketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.designsystem.TabularNumeralStyle
import com.remoteplus.core.iot.catalog.IotEntitySchema
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.UniversalActionType
import com.remoteplus.core.model.UniversalDispatchStatus
import kotlin.math.roundToInt

@Composable
fun UniversalIotControlRoute(
    viewModel: UniversalIotControlViewModel,
    onBack: () -> Unit,
    onRequestAuth: (reason: String, onVerified: () -> Unit) -> Unit = { _, cb -> cb() },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingHighRiskAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun dispatchWithGuards(label: String, isRisky: Boolean, block: (confirmHighRisk: Boolean, auth: Boolean) -> Unit) {
        val dev = state.device ?: return
        val runAuthed: (Boolean) -> Unit = { confirmedRisk ->
            if (dev.appChildLock) {
                onRequestAuth("Authenticate to control '${dev.name}'") {
                    block(confirmedRisk, true)
                }
            } else {
                block(confirmedRisk, false)
            }
        }
        if (isRisky) {
            pendingHighRiskAction = label to { runAuthed(true) }
        } else {
            runAuthed(false)
        }
    }

    UniversalIotControlScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refreshState,
        onTogglePower = {
            val dev = state.device ?: return@UniversalIotControlScreen
            val risk = (dev.isHighRiskLoad || dev.requiresHighRiskConfirm || dev.category.isHighRisk) && state.state?.powerOn != true
            dispatchWithGuards("Turn ON high-risk device '${dev.name}'", risk) { hr, auth ->
                viewModel.togglePower(confirmHighRisk = hr, authenticatedUnlock = auth)
            }
        },
        onCoverAction = { action, pos ->
            val dev = state.device ?: return@UniversalIotControlScreen
            val risk = dev.isHighRiskLoad || dev.requiresHighRiskConfirm || dev.category.isHighRisk
            dispatchWithGuards("${action.name} on '${dev.name}'", risk) { hr, auth ->
                viewModel.sendCoverAction(action, pos, confirmHighRisk = hr, authenticatedUnlock = auth)
            }
        },
        onLockAction = { unlock ->
            val dev = state.device ?: return@UniversalIotControlScreen
            dispatchWithGuards(if (unlock) "Unlock '${dev.name}'" else "Lock '${dev.name}'", unlock) { hr, auth ->
                viewModel.sendLockAction(unlock, confirmHighRisk = hr, authenticatedUnlock = auth)
            }
        },
        onVacuumAction = viewModel::sendVacuumAction,
        onDpBool = { dpId, v ->
            val dev = state.device ?: return@UniversalIotControlScreen
            val risk = dev.isHighRiskLoad || dev.requiresHighRiskConfirm || dev.category.isHighRisk
            dispatchWithGuards("Set DP #$dpId=$v on '${dev.name}'", risk) { hr, auth ->
                viewModel.sendCustomDpBoolean(dpId, v, confirmHighRisk = hr, authenticatedUnlock = auth)
            }
        },
        onDpInt = { dpId, rawInt ->
            val dev = state.device ?: return@UniversalIotControlScreen
            val risk = dev.isHighRiskLoad || dev.requiresHighRiskConfirm || dev.category.isHighRisk
            dispatchWithGuards("Adjust DP #$dpId=$rawInt on '${dev.name}'", risk) { hr, auth ->
                viewModel.sendCustomDpInt(dpId, rawInt, confirmHighRisk = hr, authenticatedUnlock = auth)
            }
        },
        onDpEnum = { dpId, v ->
            val dev = state.device ?: return@UniversalIotControlScreen
            val risk = dev.isHighRiskLoad || dev.requiresHighRiskConfirm || dev.category.isHighRisk
            dispatchWithGuards("Set DP #$dpId='$v' on '${dev.name}'", risk) { hr, auth ->
                viewModel.sendCustomDpEnum(dpId, v, confirmHighRisk = hr, authenticatedUnlock = auth)
            }
        },
    )

    pendingHighRiskAction?.let { (actionLabel, proceed) ->
        AlertDialog(
            onDismissRequest = { pendingHighRiskAction = null },
            title = { Text("High-Risk Safety Confirmation") },
            text = {
                Text("Confirm action: $actionLabel. Physical access interlock is enforced; verify surroundings are safe before executing.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingHighRiskAction = null
                        proceed()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Confirm & Execute", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingHighRiskAction = null },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniversalIotControlScreen(
    state: UniversalIotControlUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onTogglePower: () -> Unit = {},
    onCoverAction: (UniversalActionType, Int?) -> Unit = { _, _ -> },
    onLockAction: (unlock: Boolean) -> Unit = {},
    onVacuumAction: (UniversalActionType) -> Unit = {},
    onDpBool: (dpId: Int, value: Boolean) -> Unit = { _, _ -> },
    onDpInt: (dpId: Int, rawScaledInt: Int) -> Unit = { _, _ -> },
    onDpEnum: (dpId: Int, value: String) -> Unit = { _, _ -> },
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val device = state.device
    val devState = state.state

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
                    .padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                verticalArrangement = Arrangement.spacedBy(Layout.space12),
            ) {
                if (state.isLoading || device == null) {
                    RemoteTopBar(
                        title = if (state.isLoading) "Loading Smart Device…" else "Smart device not found.",
                        onBack = onBack,
                        backContentDescription = "Back",
                    )
                    if (state.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    return@BoxWithConstraints
                }

                val subtitle = buildString {
                    append(device.room.ifBlank { "Home" })
                    append(" · ")
                    append(device.transportType.label)
                    if (device.ipAddress.isNotBlank()) append(" · ${device.ipAddress}")
                    if (device.category.isHighRisk || device.requiresHighRiskConfirm || device.isHighRiskLoad) {
                        append(" · Safety Interlock")
                    }
                }
                RemoteTopBar(
                    title = device.name,
                    subtitle = subtitle,
                    onBack = onBack,
                    backContentDescription = "Back",
                    actions = { CategorySketch(device.category, modifier = Modifier.size(36.dp)) },
                )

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

                // Curtain / Cover / Garage Door visual card
                if (device.category == DeviceCategory.SMART_CURTAIN ||
                    device.category == DeviceCategory.SMART_GARAGE_DOOR ||
                    DeviceCapability.CURTAIN_POSITION in device.capabilities
                ) {
                    val currentPos = (devState?.coverPositionPct ?: 50).coerceIn(0, 100)
                    var sliderPos by remember(devState?.coverPositionPct) { mutableFloatStateOf(currentPos.toFloat()) }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.25.dp, colors.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Layout.space12),
                        ) {
                            CurtainPreviewSketch(openPct = sliderPos.roundToInt())
                            Text(
                                text = "${sliderPos.roundToInt()}% Open",
                                style = typography.titleLarge.merge(TabularNumeralStyle),
                                fontWeight = FontWeight.Bold,
                            )
                            Slider(
                                value = sliderPos,
                                onValueChange = { sliderPos = it },
                                onValueChangeFinished = {
                                    onCoverAction(UniversalActionType.SET_CURTAIN_POSITION, sliderPos.roundToInt())
                                },
                                valueRange = 0f..100f,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                listOf(
                                    Triple("Open", Icons.Outlined.KeyboardArrowUp, UniversalActionType.OPEN_COVER),
                                    Triple("Stop", Icons.Outlined.Stop, UniversalActionType.STOP_COVER),
                                    Triple("Close", Icons.Outlined.KeyboardArrowDown, UniversalActionType.CLOSE_COVER),
                                ).forEach { (label, icon, action) ->
                                    OutlinedButton(
                                        onClick = { onCoverAction(action, null) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                                    ) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Door Lock dedicated card
                if (device.category == DeviceCategory.SMART_DOOR_LOCK) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.errorContainer.copy(alpha = 0.28f),
                        border = BorderStroke(1.25.dp, colors.error.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space10),
                        ) {
                            Text("Smart Lock Interlock", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Unlock requires explicit confirmation and biometric/PIN verification if Child Lock is enabled.",
                                style = typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                Button(
                                    onClick = { onLockAction(false) },
                                    modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                ) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Lock")
                                }
                                OutlinedButton(
                                    onClick = { onLockAction(true) },
                                    modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                ) {
                                    Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Unlock")
                                }
                            }
                        }
                    }
                }

                // Robot Vacuum dedicated card
                if (device.category == DeviceCategory.ROBOT_VACUUM) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space10),
                        ) {
                            Text("Robot Vacuum Controls", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                Button(
                                    onClick = { onVacuumAction(UniversalActionType.VACUUM_START) },
                                    modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                ) { Text("Clean") }
                                OutlinedButton(
                                    onClick = { onVacuumAction(UniversalActionType.VACUUM_PAUSE) },
                                    modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                ) { Text("Pause") }
                                OutlinedButton(
                                    onClick = { onVacuumAction(UniversalActionType.VACUUM_DOCK) },
                                    modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                ) { Text("Dock") }
                            }
                        }
                    }
                }

                // Standard Power & Live Telemetry Card (for Switches / Thermostat / Sensors / Misc)
                val stale = devState?.isStale(System.currentTimeMillis(), RemoteTimeouts.TELEMETRY_STALE_MS) != false
                val statusLabel = when (devState?.confirmationSource) {
                    StateConfirmationSource.READBACK_CONFIRMED -> if (stale) "Confirmed (Stale)" else "Confirmed Readback"
                    StateConfirmationSource.ACKNOWLEDGED -> "Acknowledged"
                    StateConfirmationSource.SENT_UNVERIFIED -> "Sent (Unverified)"
                    StateConfirmationSource.STALE -> "Stale Readout"
                    else -> "Offline / No Live Readback"
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space16),
                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when (devState?.powerOn) {
                                    true -> "State: ON"
                                    false -> "State: OFF"
                                    null -> "State: Unknown"
                                },
                                style = typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(statusLabel, style = typography.labelSmall, color = colors.onSurfaceVariant)
                        }
                        val sensorSummaries = buildList {
                            devState?.temperatureC?.let { add("Temp: ${"%.1f".format(it)} °C") }
                            devState?.humidityPct?.let { add("Humidity: ${"%.0f".format(it)}%") }
                            devState?.activePowerW?.let { add("Power: ${"%.1f".format(it)} W") }
                            devState?.voltageV?.let { add("Voltage: ${"%.0f".format(it)} V") }
                            devState?.motionDetected?.let { add("Motion: ${if (it) "Detected" else "Clear"}") }
                            devState?.contactOpen?.let { add("Contact: ${if (it) "Open" else "Closed"}") }
                        }
                        Text(
                            text = if (sensorSummaries.isEmpty()) "No live sensor reading received yet." else sensorSummaries.joinToString(" · "),
                            style = typography.bodyMedium.merge(TabularNumeralStyle),
                            color = colors.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            if (DeviceCapability.POWER in device.capabilities) {
                                Button(
                                    onClick = onTogglePower,
                                    enabled = !state.isBusy,
                                    modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                ) {
                                    Text(if (devState?.powerOn == true) "Turn OFF" else "Turn ON")
                                }
                            }
                            OutlinedButton(
                                onClick = onRefresh,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                            ) {
                                Text("Refresh")
                            }
                        }
                    }
                }

                // Dynamic Schema-Driven Entity Controls & Telemetry Readouts (Zero Simulated Data)
                if (state.schemaEntities.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space10),
                        ) {
                            Text(
                                text = "Device Capabilities (${state.schemaEntities.size} Entities)",
                                style = typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            state.schemaEntities.forEach { entity ->
                                val dpKey = entity.dpId?.toString() ?: entity.entityKey
                                val rawVal = state.dynamicDpValues[dpKey]
                                if (entity.accessMode == "ro") {
                                    val displayVal = formatEntityReadout(entity, rawVal)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${entity.entityKey.replace('_', ' ')}${entity.dpId?.let { " (DP $it)" }.orEmpty()}",
                                            style = typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = displayVal,
                                            style = typography.bodyMedium.merge(TabularNumeralStyle),
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (rawVal == null) colors.onSurfaceVariant else colors.primary,
                                        )
                                    }
                                } else if (entity.dpId != null) {
                                    when {
                                        entity.dataType == "boolean" -> {
                                            val curBool = rawVal?.toBooleanStrictOrNull() == true
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "${entity.entityKey.replace('_', ' ')} (DP ${entity.dpId})",
                                                    style = typography.bodyMedium,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Switch(
                                                    checked = curBool,
                                                    onCheckedChange = { onDpBool(entity.dpId!!, it) },
                                                )
                                            }
                                        }
                                        entity.enumValues.isNotEmpty() -> {
                                            Text(
                                                text = "${entity.entityKey.replace('_', ' ')} (DP ${entity.dpId})",
                                                style = typography.labelLarge,
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                            ) {
                                                entity.enumValues.take(8).forEach { opt ->
                                                    FilterChip(
                                                        selected = rawVal.equals(opt, ignoreCase = true),
                                                        onClick = { onDpEnum(entity.dpId!!, opt) },
                                                        label = { Text(opt) },
                                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                                    )
                                                }
                                            }
                                        }
                                        entity.minValue != null && entity.maxValue != null -> {
                                            val lo = entity.minValue!!.toFloat()
                                            val hi = entity.maxValue!!.toFloat().coerceAtLeast(lo + 1f)
                                            val curScaled = rawVal?.toDoubleOrNull()?.let {
                                                if (entity.scaleFactor > 0.0 && entity.scaleFactor != 1.0) (it / entity.scaleFactor).toFloat() else it.toFloat()
                                            } ?: lo
                                            var draft by remember(rawVal, entity.dpId) { mutableFloatStateOf(curScaled.coerceIn(lo, hi)) }
                                            Text(
                                                text = "${entity.entityKey.replace('_', ' ')}: ${draft.roundToInt()} ${entity.unit}",
                                                style = typography.labelLarge.merge(TabularNumeralStyle),
                                            )
                                            Slider(
                                                value = draft,
                                                onValueChange = { draft = it },
                                                onValueChangeFinished = {
                                                    val encodedInt = (draft * entity.scaleFactor).roundToInt()
                                                    onDpInt(entity.dpId!!, encodedInt)
                                                },
                                                valueRange = lo..hi,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatEntityReadout(entity: IotEntitySchema, rawVal: String?): String {
    if (rawVal.isNullOrBlank()) return "No live reading"
    val num = rawVal.toDoubleOrNull()
    if (num != null) {
        val scaled = if (entity.scaleFactor > 0.0 && entity.scaleFactor != 1.0) num / entity.scaleFactor else num
        val formatted = if (scaled % 1.0 == 0.0) scaled.toInt().toString() else "%.1f".format(scaled)
        return if (entity.unit.isNotBlank()) "$formatted ${entity.unit}" else formatted
    }
    return if (entity.unit.isNotBlank()) "$rawVal ${entity.unit}" else rawVal
}

@Preview(showBackground = true)
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun UniversalIotCurtainPreview() {
    RemotePlusTheme {
        UniversalIotControlScreen(
            state = UniversalIotControlUiState(
                isLoading = false,
                device = SmartDevice(
                    id = 1L,
                    externalId = "curtain_01",
                    name = "Bedroom Curtain",
                    room = "Bedroom",
                    brand = "MOES",
                    model = "MS-108",
                    category = DeviceCategory.SMART_CURTAIN,
                    transportType = TransportType.TUYA_LAN,
                    capabilities = setOf(DeviceCapability.CURTAIN_POSITION),
                ),
                state = SmartDeviceState(
                    deviceId = 1L,
                    online = true,
                    coverPositionPct = 60,
                    confirmationSource = StateConfirmationSource.READBACK_CONFIRMED,
                ),
            ),
            onBack = {},
            onRefresh = {},
        )
    }
}
