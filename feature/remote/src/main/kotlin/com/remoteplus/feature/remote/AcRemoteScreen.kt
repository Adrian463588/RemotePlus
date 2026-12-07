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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EnergySavingsLeaf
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import com.remoteplus.core.remote.UniversalDeviceCatalog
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
        onSetEcoLevel = viewModel::setEcoLevel,
        onToggleQuiet = viewModel::toggleQuiet,
        onToggleDisplayLed = viewModel::toggleDisplayLed,
        onToggleFavorite = viewModel::toggleFavorite,
        onRenameDevice = viewModel::renameDevice,
        onSwitchProfileVariant = viewModel::switchProfileVariant,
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
    onSetEcoLevel: (Int) -> Unit = {},
    onToggleQuiet: () -> Unit = {},
    onToggleDisplayLed: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onRenameDevice: (String, String) -> Unit = { _, _ -> },
    onSwitchProfileVariant: (String, String, String) -> Unit = { _, _, _ -> },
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
        Box(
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
                    val localeLang = LocalConfiguration.current.locales.let {
                        if (it.isEmpty) "" else it[0].language.lowercase()
                    }
                    val isId = localeLang == "in" || localeLang == "id"
                    val onText = stringResource(R.string.ac_on)
                    val offText = stringResource(R.string.ac_off)
                    val modeText = if (isId) d.mode.labelId else d.mode.labelEn
                    val fanText = if (isId) d.fanSpeed.labelId else d.fanSpeed.labelEn
                    val brandVariants = remember(state.device.brand) {
                        UniversalDeviceCatalog.NATIVE_AC_ENTRIES.filter {
                            it.brand.equals(state.device.brand, ignoreCase = true)
                        }
                    }
                    var showVariantPicker by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .widthIn(max = Layout.maxContentWidth)
                            .fillMaxSize(),
                    ) {
                        RemoteTopBar(
                            title = state.device.name,
                            subtitle = listOfNotNull(
                                state.device.room.takeIf { it.isNotBlank() },
                                state.device.brand.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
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
                                        if (brandVariants.size > 1) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.ac_try_other_profile)) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showVariantPicker = true
                                                    showMoreSheet = true
                                                },
                                            )
                                        }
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
                        // Clean Crayon Function-First Hero Display (zero technical jargon)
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
                                        text = stringResource(R.string.ac_last_setting),
                                        style = typography.labelSmall,
                                        color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                    AcSketch(modifier = Modifier.size(52.dp, 34.dp))
                                }

                                val tempText = if (d.powerOn) "${d.temperatureC}°C" else offText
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
                                            fontSize = 54.sp,
                                            lineHeight = 58.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }

                                val fanPrefix = stringResource(R.string.ac_speed)
                                val summaryText = if (d.powerOn) {
                                    "$modeText · $fanPrefix $fanText"
                                } else {
                                    stringResource(R.string.ac_last_summary, d.temperatureC, modeText)
                                }
                                Text(
                                    text = summaryText,
                                    style = typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onPrimaryContainer.copy(alpha = 0.9f),
                                )

                                val badges = buildList {
                                    if (d.ecoMode) {
                                        add(
                                            if (d.protocol == AcProtocol.LG_ESAVER_28BIT) {
                                                stringResource(R.string.ac_eco)
                                            } else {
                                                "${stringResource(R.string.ac_eco)} ${d.ecoLevelPct}%"
                                            },
                                        )
                                    }
                                    if (d.swing) add(stringResource(R.string.ac_swing))
                                    if (d.horizontalSwing) add(stringResource(R.string.ac_horizontal_swing))
                                    if (d.sleepMode) add(stringResource(R.string.ac_sleep))
                                    if (d.turboMode) add(stringResource(R.string.ac_turbo))
                                    if (d.quietMode) add(stringResource(R.string.ac_quiet))
                                    if (d.timerMinutes > 0) add("${d.timerMinutes}m")
                                    if (!d.displayLedOn) add("LED $offText")
                                }
                                if (badges.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space4),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                    ) {
                                        badges.forEach { badge ->
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = colors.surface.copy(alpha = 0.78f),
                                                contentColor = colors.onSurface,
                                            ) {
                                                Text(
                                                    text = badge,
                                                    style = typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Primary Row 1: Mi Remote ergonomic cluster [ − ]  (Power)  [ + ]
                        val minusDesc = stringResource(R.string.ac_decrease_temp)
                        val plusDesc = stringResource(R.string.ac_increase_temp)
                        val powerDesc = stringResource(R.string.ac_power_toggle)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Layout.space4),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space16, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val minusInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onStepTemp(-1)
                                },
                                enabled = !state.isSending && d.temperatureC > d.protocol.minTempC,
                                interactionSource = minusInteraction,
                                shape = CircleShape,
                                color = colors.surface,
                                contentColor = colors.onSurface,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier
                                    .size(width = 76.dp, height = 56.dp)
                                    .tactilePressScale(minusInteraction, !state.isSending)
                                    .semantics { contentDescription = minusDesc },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("−", fontSize = 24.sp, fontWeight = FontWeight.Medium)
                                }
                            }

                            val powerInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPowerToggle(!d.powerOn)
                                },
                                enabled = !state.isSending,
                                interactionSource = powerInteraction,
                                shape = CircleShape,
                                color = if (d.powerOn) colors.primary else colors.surfaceVariant,
                                contentColor = if (d.powerOn) colors.onPrimary else colors.onSurface,
                                border = BorderStroke(1.dp, if (d.powerOn) colors.primary else colors.outline),
                                modifier = Modifier
                                    .size(68.dp)
                                    .tactilePressScale(powerInteraction, !state.isSending)
                                    .semantics { contentDescription = powerDesc },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.PowerSettingsNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }

                            val plusInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onStepTemp(+1)
                                },
                                enabled = !state.isSending && d.temperatureC < d.protocol.maxTempC,
                                interactionSource = plusInteraction,
                                shape = CircleShape,
                                color = colors.surface,
                                contentColor = colors.onSurface,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier
                                    .size(width = 76.dp, height = 56.dp)
                                    .tactilePressScale(plusInteraction, !state.isSending)
                                    .semantics { contentDescription = plusDesc },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("+", fontSize = 24.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        // Row 2: Mode | Fan | Swing (clean 3-column bar)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            AcGridCell(
                                label = stringResource(R.string.ac_mode),
                                subtitle = modeText,
                                active = d.powerOn,
                                enabled = !state.isSending,
                                onClick = onCycleMode,
                                modifier = Modifier.weight(1f),
                            )
                            AcGridCell(
                                label = stringResource(R.string.ac_speed),
                                subtitle = fanText,
                                active = d.powerOn,
                                enabled = !state.isSending,
                                onClick = onCycleFan,
                                modifier = Modifier.weight(1f),
                            )
                            if (caps.supportsVerticalSwing) {
                                AcGridCell(
                                    label = stringResource(R.string.ac_swing),
                                    subtitle = if (d.swing) onText else offText,
                                    active = d.swing && d.powerOn,
                                    enabled = !state.isSending,
                                    onClick = onToggleSwing,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // Row 3: Eco | More controls (clean 2-column action bar, zero disabled N/A clutter)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            if (caps.supportsEco) {
                                val ecoSubtitle = when {
                                    !d.ecoMode -> offText
                                    d.protocol == AcProtocol.LG_ESAVER_28BIT -> onText
                                    else -> stringResource(R.string.ac_eco_active, d.ecoLevelPct)
                                }
                                AcGridCell(
                                    label = stringResource(R.string.ac_eco),
                                    subtitle = ecoSubtitle,
                                    active = d.ecoMode && d.powerOn,
                                    enabled = !state.isSending,
                                    onClick = onToggleEco,
                                    modifier = Modifier.weight(1f),
                                    inlineLeadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.EnergySavingsLeaf,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            }
                            AcGridCell(
                                label = stringResource(R.string.ac_more),
                                subtitle = stringResource(R.string.ac_more_subtitle),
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

                        if (state.errorBanner != null) {
                            ReceiptBanner(title = state.device.name, detail = state.errorBanner, isPositive = false)
                        } else if (state.lastReceipt != null && state.lastReceipt.receipt.isTransmitted) {
                            Text(
                                text = stringResource(R.string.ac_signal_sent),
                                style = typography.labelMedium,
                                color = colors.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                            )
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
                                onDismissRequest = {
                                    showMoreSheet = false
                                    showVariantPicker = false
                                },
                                sheetState = moreSheetState,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = Layout.space20, vertical = Layout.space12),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                                ) {
                                    Text(
                                        text = stringResource(R.string.ac_more_sheet_title),
                                        style = typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )

                                    if (caps.supportsEco && d.protocol != AcProtocol.LG_ESAVER_28BIT) {
                                        Text(
                                            text = stringResource(R.string.ac_eco_levels_title),
                                            style = typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onSurfaceVariant,
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                        ) {
                                            val levels = listOf(0 to offText, 80 to "80%", 60 to "60%", 40 to "40%")
                                            levels.forEach { (lvl, label) ->
                                                val selected = if (lvl == 0) !d.ecoMode else (d.ecoMode && d.ecoLevelPct == lvl)
                                                Surface(
                                                    onClick = { onSetEcoLevel(lvl) },
                                                    enabled = !state.isSending,
                                                    shape = MaterialTheme.shapes.medium,
                                                    color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                                                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                                    border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = Layout.minTouch),
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = label,
                                                            style = typography.labelLarge,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Supported extra features arranged cleanly in balanced 2-column rows (no N/A clutter)
                                    val extraActions = buildList {
                                        if (caps.supportsTurbo) {
                                            add(Triple(stringResource(R.string.ac_turbo), if (d.turboMode) onText else offText, d.turboMode to onToggleTurbo))
                                        }
                                        if (caps.supportsSleep) {
                                            add(Triple(stringResource(R.string.ac_sleep), if (d.sleepMode) onText else offText, d.sleepMode to onToggleSleep))
                                        }
                                        if (caps.supportsQuiet) {
                                            add(Triple(stringResource(R.string.ac_quiet), if (d.quietMode) onText else offText, d.quietMode to onToggleQuiet))
                                        }
                                        if (caps.supportsHorizontalSwing) {
                                            add(Triple(stringResource(R.string.ac_horizontal_swing), if (d.horizontalSwing) onText else offText, d.horizontalSwing to onToggleHorizontalSwing))
                                        }
                                        if (caps.supportsAirflowDirection) {
                                            val dirTxt = if (isId) d.airflowDirection.labelId else d.airflowDirection.labelEn
                                            add(Triple(stringResource(R.string.ac_direction), dirTxt, true to onCycleDirection))
                                        }
                                        if (caps.supportsDisplayLed) {
                                            add(Triple(stringResource(R.string.ac_display_led), if (d.displayLedOn) onText else offText, d.displayLedOn to onToggleDisplayLed))
                                        }
                                        if (caps.supportsTimer) {
                                            val timerSub = if (d.timerMinutes > 0) "${d.timerMinutes}m" else offText
                                            add(Triple(stringResource(R.string.ac_timer), timerSub, (d.timerMinutes > 0) to { showMoreSheet = false; showTimerSheet = true }))
                                        }
                                    }

                                    if (extraActions.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.ac_extra_features),
                                            style = typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onSurfaceVariant,
                                        )
                                        extraActions.chunked(2).forEach { pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                            ) {
                                                pair.forEach { (title, sub, activeAndAction) ->
                                                    AcGridCell(
                                                        label = title,
                                                        subtitle = sub,
                                                        active = activeAndAction.first,
                                                        enabled = !state.isSending,
                                                        onClick = activeAndAction.second,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                if (pair.size == 1) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }

                                    // Compact quick-pick selectors inside More sheet (keeps main screen uncluttered)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                    ) {
                                        AcMode.entries.filter { it in caps.supportedModes }.forEach { mode ->
                                            FilterChip(
                                                selected = d.mode == mode && d.powerOn,
                                                enabled = !state.isSending,
                                                onClick = { onSelectMode(mode) },
                                                label = { Text(if (isId) mode.labelId else mode.labelEn) },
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
                                                label = { Text(if (isId) fan.labelId else fan.labelEn) },
                                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                            )
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.ac_discrete_power),
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                    ) {
                                        Button(
                                            onClick = { onPowerToggle(true) },
                                            enabled = !state.isSending,
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text(stringResource(R.string.ac_turn_on))
                                        }
                                        OutlinedButton(
                                            onClick = { onPowerToggle(false) },
                                            enabled = !state.isSending,
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text(stringResource(R.string.ac_turn_off))
                                        }
                                    }

                                    if (brandVariants.size > 1) {
                                        Surface(
                                            onClick = { showVariantPicker = !showVariantPicker },
                                            shape = MaterialTheme.shapes.medium,
                                            color = colors.surfaceVariant,
                                            border = BorderStroke(1.dp, colors.outlineVariant),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(Layout.space12),
                                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.ac_try_other_profile),
                                                    style = typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.primary,
                                                )
                                                Text(
                                                    text = stringResource(R.string.ac_try_other_profile_hint),
                                                    style = typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                )
                                                if (showVariantPicker) {
                                                    Spacer(modifier = Modifier.height(Layout.space4))
                                                    brandVariants.forEach { entry ->
                                                        val isCurrent = entry.id == state.device.profileId
                                                        OutlinedButton(
                                                            onClick = {
                                                                onSwitchProfileVariant(entry.id, entry.model, entry.protocol.label)
                                                                showVariantPicker = false
                                                            },
                                                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                                                        ) {
                                                            Text(
                                                                text = if (isCurrent) "${entry.model} ✓" else entry.model,
                                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                            )
                                                        }
                                                    }
                                                }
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

                    // Docked Clean Crayon Assistant action bar (anchored cleanly at bottom, eliminating empty void)
                    Surface(
                        onClick = onOpenAssistant,
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Layout.screenPadding, vertical = Layout.space12)
                            .defaultMinSize(minHeight = 56.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Layout.space12),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.ac_ask_assistant),
                                    style = typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.ac_ask_assistant_hint, state.device.name),
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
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
