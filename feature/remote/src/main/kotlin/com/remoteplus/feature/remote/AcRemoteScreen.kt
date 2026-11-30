package com.remoteplus.feature.remote

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.AcSketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusMotion
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.designsystem.TabularNumeralStyle
import com.remoteplus.core.designsystem.tactilePressScale
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.detailResId
import com.remoteplus.core.remote.isTransmitted
import com.remoteplus.core.remote.titleResId

@Composable
fun AcRemoteRoute(
    viewModel: AcRemoteViewModel,
    onBack: () -> Unit,
    onOpenAssistant: () -> Unit,
    onDeleted: () -> Unit = onBack,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.deletedEvents.collect {
            onDeleted()
        }
    }
    AcRemoteScreen(
        state = state,
        onBack = onBack,
        onPowerToggle = viewModel::togglePower,
        onStepTemp = viewModel::stepTemperature,
        onSelectMode = viewModel::selectMode,
        onCycleMode = viewModel::cycleMode,
        onSelectFan = viewModel::selectFanSpeed,
        onCycleFan = viewModel::cycleFanSpeed,
        onToggleSwing = viewModel::toggleSwing,
        onToggleHorizontalSwing = viewModel::toggleHorizontalSwing,
        onCycleDirection = viewModel::cycleAirflowDirection,
        onSetTimerMinutes = viewModel::setTimerMinutes,
        onToggleSleep = viewModel::toggleSleep,
        onToggleTurbo = viewModel::toggleTurbo,
        onToggleEco = viewModel::toggleEco,
        onToggleQuiet = viewModel::toggleQuiet,
        onToggleDisplayLed = viewModel::toggleDisplayLed,
        onToggleFavorite = viewModel::toggleFavorite,
        onRenameDevice = viewModel::renameDevice,
        onDuplicateDevice = viewModel::duplicateDevice,
        onDeleteDevice = viewModel::deleteDevice,
        onOpenAssistant = onOpenAssistant,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AcRemoteScreen(
    state: AcRemoteUiState,
    onBack: () -> Unit,
    onPowerToggle: (Boolean) -> Unit,
    onStepTemp: (Int) -> Unit,
    onSelectMode: (AcMode) -> Unit,
    onSelectFan: (AcFanSpeed) -> Unit,
    onToggleSwing: () -> Unit,
    onOpenAssistant: () -> Unit,
    onCycleMode: () -> Unit = {},
    onCycleFan: () -> Unit = {},
    onToggleHorizontalSwing: () -> Unit = {},
    onCycleDirection: () -> Unit = {},
    onSetTimerMinutes: (Int) -> Unit = {},
    onToggleSleep: () -> Unit = {},
    onToggleTurbo: () -> Unit = {},
    onToggleEco: () -> Unit = {},
    onToggleQuiet: () -> Unit = {},
    onToggleDisplayLed: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onRenameDevice: (String, String) -> Unit = { _, _ -> },
    onDuplicateDevice: () -> Unit = {},
    onDeleteDevice: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var showTimerSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var renameName by remember { mutableStateOf("") }
    var renameRoom by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val readyReceipt = (state as? AcRemoteUiState.Ready)?.lastReceipt
    val receiptLabel = readyReceipt?.let { rec ->
        "${rec.signalName} · ${stringResource(rec.receipt.titleResId)}"
    }
    LaunchedEffect(readyReceipt) {
        if (receiptLabel != null) {
            snackbarHostState.showSnackbar(receiptLabel)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            val haptics = LocalHapticFeedback.current
            val reducedMotion = RemotePlusMotion.isReducedMotionEnabled()
            when (state) {
                AcRemoteUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .widthIn(max = Layout.maxContentWidth)
                            .fillMaxSize(),
                    ) {
                        RemoteTopBar(
                            title = stringResource(R.string.remote_loading),
                            onBack = onBack,
                            backContentDescription = stringResource(R.string.remote_back),
                            modifier = Modifier.padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Layout.screenPadding),
                        )
                    }
                }
                AcRemoteUiState.MissingDevice -> {
                    Column(
                        modifier = Modifier
                            .widthIn(max = Layout.maxContentWidth)
                            .fillMaxSize(),
                    ) {
                        RemoteTopBar(
                            title = stringResource(R.string.remote_back),
                            onBack = onBack,
                            backContentDescription = stringResource(R.string.remote_back),
                            modifier = Modifier.padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                        )
                        Box(modifier = Modifier.padding(horizontal = Layout.screenPadding, vertical = Layout.space8)) {
                            ReceiptBanner(
                                title = stringResource(R.string.remote_back),
                                detail = stringResource(R.string.remote_missing_device),
                                isPositive = false,
                            )
                        }
                    }
                }
                is AcRemoteUiState.Ready -> {
                    val d = state.desired
                    val caps = d.protocol.capabilities
                    Column(
                        modifier = Modifier
                            .widthIn(max = Layout.maxContentWidth)
                            .fillMaxSize(),
                    ) {
                        RemoteTopBar(
                            title = state.device.name,
                            subtitle = "${state.device.brand} · ${d.protocol.label}",
                            onBack = onBack,
                            backContentDescription = stringResource(R.string.remote_back),
                            modifier = Modifier.padding(
                                start = Layout.screenPadding,
                                end = Layout.screenPadding,
                                top = Layout.space4,
                                bottom = Layout.space4,
                            ),
                            actions = {
                                IconButton(
                                    onClick = onToggleFavorite,
                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                ) {
                                    Icon(
                                        imageVector = if (state.device.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                                        contentDescription = stringResource(R.string.remote_menu_favorite),
                                        tint = if (state.device.isFavorite) Color(0xFFD99A1E) else colors.onSurfaceVariant,
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.MoreVert,
                                            contentDescription = stringResource(R.string.remote_more_actions),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.remote_menu_rename)) },
                                            onClick = {
                                                showOverflowMenu = false
                                                renameName = state.device.name
                                                renameRoom = state.device.room
                                                showRenameDialog = true
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.remote_menu_favorite)) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onToggleFavorite()
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.remote_menu_duplicate)) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onDuplicateDevice()
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.remote_menu_delete), color = colors.error) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showDeleteDialog = true
                                            },
                                        )
                                    }
                                }
                            },
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = Layout.screenPadding, vertical = Layout.space4),
                            verticalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                        // Compact Mi Remote-style Hero Display Surface (keeps full keypad in 1 portrait viewport)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Desired · IR state unverified",
                                        style = typography.labelSmall,
                                        color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                    AcSketch(modifier = Modifier.size(54.dp, 36.dp))
                                }

                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(Layout.space10),
                                ) {
                                    val tempText = if (d.powerOn) "${d.temperatureC}°C" else "OFF"
                                    AnimatedContent(
                                        targetState = tempText,
                                        transitionSpec = {
                                            if (reducedMotion) {
                                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            } else {
                                                (fadeIn(tween(RemotePlusMotion.fastMs)) + slideInVertically(tween(RemotePlusMotion.fastMs)) { it / 4 }) togetherWith
                                                    (fadeOut(tween(RemotePlusMotion.fastMs)) + slideOutVertically(tween(RemotePlusMotion.fastMs)) { -it / 4 })
                                            }
                                        },
                                        label = "acTempDisplay",
                                    ) { value ->
                                        Text(
                                            text = value,
                                            style = TabularNumeralStyle.copy(
                                                fontSize = 48.sp,
                                                lineHeight = 52.sp,
                                                fontWeight = FontWeight.Normal,
                                            ),
                                        )
                                    }
                                    Text(
                                        text = when (d.mode) {
                                            AcMode.COOL -> "Cooling"
                                            AcMode.HEAT -> "Heating"
                                            AcMode.DRY -> "Dry"
                                            AcMode.AUTO -> "Auto"
                                            AcMode.FAN -> "Fan"
                                        },
                                        style = typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.ac_speed)}: ${d.fanSpeed.labelEn}",
                                        style = typography.labelSmall,
                                    )
                                    if (caps.supportsAirflowDirection) {
                                        Text(
                                            text = "${stringResource(R.string.ac_direction)}: ${d.airflowDirection.labelEn}",
                                            style = typography.labelSmall,
                                        )
                                    }
                                    if (caps.supportsVerticalSwing) {
                                        Text(
                                            text = if (d.swing) "Swinging" else "Swing Fixed",
                                            style = typography.labelSmall,
                                        )
                                    }
                                }

                                val badges = buildList {
                                    if (d.horizontalSwing) add("H-Swing ON")
                                    if (d.timerMinutes > 0) add("Timer ${d.timerMinutes}m")
                                    if (d.sleepMode) add("Sleep ON")
                                    if (d.turboMode) add("Turbo ON")
                                    if (d.ecoMode) add("Eco ON")
                                    if (d.quietMode) add("Quiet ON")
                                    if (!d.displayLedOn) add("LED OFF")
                                }
                                if (badges.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space4),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                    ) {
                                        badges.forEach { badge ->
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = colors.surface.copy(alpha = 0.72f),
                                                contentColor = colors.onSurface,
                                            ) {
                                                Text(
                                                    text = badge,
                                                    style = typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Row 1: Power | Mode (2 columns, uniform height)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            AcGridCell(
                                label = if (d.powerOn) "Power (ON)" else "Power (OFF)",
                                subtitle = if (d.powerOn) "Turn OFF" else "Turn ON",
                                active = d.powerOn,
                                enabled = !state.isSending,
                                onClick = { onPowerToggle(!d.powerOn) },
                                modifier = Modifier.weight(1f),
                                inlineLeadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.PowerSettingsNew,
                                        contentDescription = null,
                                        tint = if (d.powerOn) colors.primary else colors.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                            AcGridCell(
                                label = stringResource(R.string.ac_mode),
                                subtitle = d.mode.labelEn,
                                active = d.powerOn,
                                enabled = !state.isSending,
                                onClick = onCycleMode,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Row 2: Speed | Direction | Swing (3 equal columns)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            AcGridCell(
                                label = stringResource(R.string.ac_speed),
                                subtitle = d.fanSpeed.labelEn,
                                active = d.powerOn,
                                enabled = !state.isSending,
                                onClick = onCycleFan,
                                modifier = Modifier.weight(1f),
                            )
                            AcGridCell(
                                label = stringResource(R.string.ac_direction),
                                subtitle = if (caps.supportsAirflowDirection) d.airflowDirection.labelEn else "N/A",
                                active = caps.supportsAirflowDirection && d.powerOn,
                                enabled = !state.isSending && caps.supportsAirflowDirection,
                                onClick = onCycleDirection,
                                modifier = Modifier.weight(1f),
                            )
                            AcGridCell(
                                label = stringResource(R.string.ac_swing),
                                subtitle = if (caps.supportsVerticalSwing) (if (d.swing) "ON" else "OFF") else "N/A",
                                active = caps.supportsVerticalSwing && d.swing && d.powerOn,
                                enabled = !state.isSending && caps.supportsVerticalSwing,
                                onClick = onToggleSwing,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Row 3: [ - ]  Temp  [ + ] prominent tactile rocker
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val minusInteraction = remember { MutableInteractionSource() }
                                TextButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onStepTemp(-1)
                                    },
                                    enabled = !state.isSending && d.temperatureC > d.protocol.minTempC,
                                    interactionSource = minusInteraction,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .tactilePressScale(minusInteraction, !state.isSending),
                                ) {
                                    Text("−", fontSize = 24.sp, fontWeight = FontWeight.Medium)
                                }
                                Column(
                                    modifier = Modifier.weight(1.2f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = stringResource(R.string.ac_temp),
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${d.protocol.minTempC}–${d.protocol.maxTempC}°C",
                                        style = typography.labelSmall.merge(TabularNumeralStyle),
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                val plusInteraction = remember { MutableInteractionSource() }
                                TextButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onStepTemp(+1)
                                    },
                                    enabled = !state.isSending && d.temperatureC < d.protocol.maxTempC,
                                    interactionSource = plusInteraction,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .tactilePressScale(plusInteraction, !state.isSending),
                                ) {
                                    Text("+", fontSize = 24.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        // Row 4: Timer | Sleep | ••• More (3 equal columns)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            AcGridCell(
                                label = stringResource(R.string.ac_timer),
                                subtitle = when {
                                    !caps.supportsTimer -> "N/A"
                                    d.timerMinutes > 0 -> "${d.timerMinutes}m"
                                    else -> "Off"
                                },
                                active = caps.supportsTimer && d.timerMinutes > 0,
                                enabled = !state.isSending && caps.supportsTimer,
                                onClick = { showTimerSheet = true },
                                modifier = Modifier.weight(1f),
                            )
                            AcGridCell(
                                label = stringResource(R.string.ac_sleep),
                                subtitle = if (caps.supportsSleep) (if (d.sleepMode) "ON" else "OFF") else "N/A",
                                active = caps.supportsSleep && d.sleepMode,
                                enabled = !state.isSending && caps.supportsSleep,
                                onClick = onToggleSleep,
                                modifier = Modifier.weight(1f),
                            )
                            AcGridCell(
                                label = stringResource(R.string.ac_more),
                                subtitle = "Turbo / Spec",
                                active = false,
                                enabled = !state.isSending,
                                onClick = { showMoreSheet = true },
                                modifier = Modifier.weight(1f),
                                inlineLeadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }

                        state.errorBanner?.let { err ->
                            ReceiptBanner(title = state.device.name, detail = err, isPositive = false)
                        }

                        FilledTonalButton(
                            onClick = onOpenAssistant,
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = Layout.space16, vertical = Layout.space10),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Ask AI Assistant", fontWeight = FontWeight.SemiBold)
                        }

                        // Direct Mode & Speed selector strips for fast 1-tap switching below fold
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                        ) {
                            AcMode.entries.filter { it in caps.supportedModes }.forEach { mode ->
                                FilterChip(
                                    selected = d.mode == mode && d.powerOn,
                                    enabled = !state.isSending,
                                    onClick = { onSelectMode(mode) },
                                    label = { Text(mode.labelEn) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                        ) {
                            AcFanSpeed.entries.filter { it in caps.supportedFans }.forEach { fan ->
                                FilterChip(
                                    selected = d.fanSpeed == fan && d.powerOn,
                                    enabled = !state.isSending,
                                    onClick = { onSelectFan(fan) },
                                    label = { Text("Fan: ${fan.labelEn}") },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }

                        // Sheets
                        if (showTimerSheet) {
                            val timerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                            ModalBottomSheet(
                                onDismissRequest = { showTimerSheet = false },
                                sheetState = timerSheetState,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(Layout.space20),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                                ) {
                                    Text(
                                        text = stringResource(R.string.ac_timer_sheet_title),
                                        style = typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                    ) {
                                        listOf(0 to "Off", 30 to "30 min", 60 to "1 hr", 120 to "2 hr", 240 to "4 hr", 480 to "8 hr").forEach { (mins, lbl) ->
                                            FilterChip(
                                                selected = d.timerMinutes == mins,
                                                onClick = {
                                                    showTimerSheet = false
                                                    onSetTimerMinutes(mins)
                                                },
                                                label = { Text(lbl) },
                                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(Layout.space20))
                                }
                            }
                        }

                        if (showMoreSheet) {
                            val moreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                            ModalBottomSheet(
                                onDismissRequest = { showMoreSheet = false },
                                sheetState = moreSheetState,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .verticalScroll(rememberScrollState())
                                        .padding(Layout.space20),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                                ) {
                                    Text(
                                        text = stringResource(R.string.ac_more_sheet_title),
                                        style = typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                    ) {
                                        FilterChip(
                                            selected = caps.supportsHorizontalSwing && d.horizontalSwing,
                                            enabled = caps.supportsHorizontalSwing && !state.isSending,
                                            onClick = onToggleHorizontalSwing,
                                            label = { Text(stringResource(R.string.ac_horizontal_swing) + if (!caps.supportsHorizontalSwing) " (N/A)" else "") },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
                                        FilterChip(
                                            selected = caps.supportsTurbo && d.turboMode,
                                            enabled = caps.supportsTurbo && !state.isSending,
                                            onClick = onToggleTurbo,
                                            label = { Text(stringResource(R.string.ac_turbo) + if (!caps.supportsTurbo) " (N/A)" else "") },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
                                        FilterChip(
                                            selected = caps.supportsEco && d.ecoMode,
                                            enabled = caps.supportsEco && !state.isSending,
                                            onClick = onToggleEco,
                                            label = { Text(stringResource(R.string.ac_eco) + if (!caps.supportsEco) " (N/A)" else "") },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
                                        FilterChip(
                                            selected = caps.supportsQuiet && d.quietMode,
                                            enabled = caps.supportsQuiet && !state.isSending,
                                            onClick = onToggleQuiet,
                                            label = { Text(stringResource(R.string.ac_quiet) + if (!caps.supportsQuiet) " (N/A)" else "") },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
                                        FilterChip(
                                            selected = caps.supportsDisplayLed && d.displayLedOn,
                                            enabled = caps.supportsDisplayLed && !state.isSending,
                                            onClick = onToggleDisplayLed,
                                            label = { Text(stringResource(R.string.ac_display_led) + if (!caps.supportsDisplayLed) " (N/A)" else "") },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
                                    }

                                    Text(stringResource(R.string.ac_discrete_power), style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                    ) {
                                        Button(
                                            onClick = { onPowerToggle(true) },
                                            enabled = !state.isSending,
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text("Power ON")
                                        }
                                        OutlinedButton(
                                            onClick = { onPowerToggle(false) },
                                            enabled = !state.isSending,
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text("Power OFF")
                                        }
                                    }

                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        color = colors.surfaceVariant,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(Layout.space12),
                                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                        ) {
                                            Text(stringResource(R.string.ac_protocol_info), style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "Protocol: ${d.protocol.label} · 38,000 Hz carrier",
                                                style = typography.bodySmall,
                                            )
                                            Text(
                                                text = "Checksum / word: ${state.lastPacketHex ?: "computed on dispatch"}",
                                                style = typography.bodySmall,
                                            )
                                            val missingFeatures = buildList {
                                                if (!caps.supportsTimer) add("Timer")
                                                if (!caps.supportsSleep) add("Sleep")
                                                if (!caps.supportsEco) add("Eco")
                                                if (!caps.supportsQuiet) add("Quiet")
                                                if (!caps.supportsAirflowDirection) add("Direction")
                                                if (!caps.supportsDisplayLed) add("Display LED")
                                            }
                                            if (missingFeatures.isNotEmpty()) {
                                                Text(
                                                    text = stringResource(R.string.ac_not_supported_by_protocol, d.protocol.label) + ": ${missingFeatures.joinToString()}",
                                                    style = typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(Layout.space20))
                                }
                            }
                        }

                        if (showRenameDialog) {
                            AlertDialog(
                                onDismissRequest = { showRenameDialog = false },
                                title = { Text(stringResource(R.string.remote_menu_rename)) },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                        OutlinedTextField(
                                            value = renameName,
                                            onValueChange = { renameName = it },
                                            label = { Text("Device name") },
                                            singleLine = true,
                                        )
                                        OutlinedTextField(
                                            value = renameRoom,
                                            onValueChange = { renameRoom = it },
                                            label = { Text("Room") },
                                            singleLine = true,
                                        )
                                    }
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        showRenameDialog = false
                                        onRenameDevice(renameName, renameRoom)
                                    }) {
                                        Text("Save")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showRenameDialog = false }) {
                                        Text(stringResource(R.string.remote_cancel))
                                    }
                                },
                            )
                        }

                        if (showDeleteDialog) {
                            AlertDialog(
                                onDismissRequest = { showDeleteDialog = false },
                                title = { Text(stringResource(R.string.remote_menu_delete)) },
                                text = { Text("Remove ${state.device.name} from saved remotes?") },
                                confirmButton = {
                                    Button(onClick = {
                                        showDeleteDialog = false
                                        onDeleteDevice()
                                    }) {
                                        Text(stringResource(R.string.remote_menu_delete))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showDeleteDialog = false }) {
                                        Text(stringResource(R.string.remote_cancel))
                                    }
                                },
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun AcGridCell(
    label: String,
    subtitle: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inlineLeadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = 56.dp)
            .tactilePressScale(interactionSource, enabled),
        shape = MaterialTheme.shapes.medium,
        color = if (active) colors.primaryContainer.copy(alpha = 0.72f) else colors.surface,
        contentColor = if (!enabled) colors.onSurfaceVariant.copy(alpha = 0.5f) else colors.onSurface,
        border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Layout.space8, vertical = Layout.space8),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Layout.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                inlineLeadingIcon?.invoke()
                Text(
                    text = label,
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = subtitle,
                style = typography.labelSmall,
                color = if (!enabled) colors.onSurfaceVariant.copy(alpha = 0.5f) else colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AcRemoteScreenPreview() {
    RemotePlusTheme {
        AcRemoteScreen(
            state = AcRemoteUiState.Ready(
                device = PairedDevice(
                    id = 1L,
                    pairingId = "p1",
                    profileId = "ac-lg-standard-28",
                    brand = "LG",
                    model = "Dual Inverter",
                    name = "LG AC",
                    room = "Bedroom",
                    createdAtEpochMs = 1L,
                    category = DeviceCategory.AC,
                    isFavorite = true,
                ),
                desired = DesiredAcState(
                    deviceId = 1L,
                    protocol = AcProtocol.LG_28BIT,
                    powerOn = true,
                    temperatureC = 18,
                    mode = AcMode.COOL,
                    fanSpeed = AcFanSpeed.AUTO,
                    swing = true,
                ),
                lastReceipt = RemoteSessionReceipt("Temp 18°C", IrSendReceipt.SENT_UNVERIFIED),
                lastPacketHex = "0x880034F",
            ),
            onBack = {},
            onPowerToggle = {},
            onStepTemp = {},
            onSelectMode = {},
            onSelectFan = {},
            onToggleSwing = {},
            onOpenAssistant = {},
        )
    }
}
