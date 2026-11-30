package com.remoteplus.feature.remote

import android.content.res.Configuration
import com.remoteplus.core.designsystem.rememberSafeLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.CategorySketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemoteKeyButton
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.detailResId
import com.remoteplus.core.remote.isTransmitted
import com.remoteplus.core.remote.titleResId

@Composable
fun TvRemoteRoute(
    viewModel: TvRemoteViewModel,
    onBack: () -> Unit,
    onDeleted: () -> Unit = onBack,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launchExport = rememberSafeLauncher(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val raw = viewModel.exportCustomProfileJson()
        if (uri != null && raw != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(raw.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.deletedEvents.collect {
            onDeleted()
        }
    }
    TvRemoteScreen(
        state = state,
        onBack = onBack,
        onSendSignal = viewModel::requestSendSignal,
        onConfirmPendingSignal = viewModel::confirmPendingSignal,
        onDismissPendingSignal = viewModel::dismissPendingSignal,
        onToggleFavorite = viewModel::toggleFavorite,
        onRenameDevice = viewModel::renameDevice,
        onDuplicateDevice = viewModel::duplicateDevice,
        onDeleteDevice = viewModel::deleteDevice,
        onAddCustomButton = viewModel::addCustomButton,
        onRenameCustomButton = viewModel::renameCustomButton,
        onMoveCustomButton = viewModel::moveCustomButton,
        onRemoveCustomButton = viewModel::removeCustomButton,
        onResetCustomLayout = viewModel::resetCustomLayout,
        onExportCustomJson = {
            val slug = (state as? TvRemoteUiState.Ready)?.device?.name?.lowercase()?.replace(Regex("[^a-z0-9]+"), "-") ?: "custom-remote"
            launchExport("$slug.json")
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvRemoteScreen(
    state: TvRemoteUiState,
    onBack: () -> Unit,
    onSendSignal: (TvSignal) -> Unit,
    onConfirmPendingSignal: () -> Unit = {},
    onDismissPendingSignal: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onRenameDevice: (String, String) -> Unit = { _, _ -> },
    onDuplicateDevice: () -> Unit = {},
    onDeleteDevice: () -> Unit = {},
    onAddCustomButton: (String, String?) -> Unit = { _, _ -> },
    onRenameCustomButton: (Int, String) -> Unit = { _, _ -> },
    onMoveCustomButton: (Int, Int) -> Unit = { _, _ -> },
    onRemoveCustomButton: (Int) -> Unit = {},
    onResetCustomLayout: () -> Unit = {},
    onExportCustomJson: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var showMoreKeysSheet by remember { mutableStateOf(false) }
    var showEditButtonsSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var renameName by remember { mutableStateOf("") }
    var renameRoom by remember { mutableStateOf("") }
    var newButtonDraft by remember { mutableStateOf("") }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (state) {
                TvRemoteUiState.Loading -> {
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
                TvRemoteUiState.MissingDevice -> {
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
                is TvRemoteUiState.ProfileError -> {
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
                                detail = stringResource(
                                    if (state.bridgeUnavailable) R.string.remote_bridge_error else R.string.remote_profile_error,
                                ),
                                isPositive = false,
                            )
                        }
                    }
                }
                is TvRemoteUiState.Ready -> {
                    val profile = state.profile
                    val device = state.device
                    val controlsEnabled = state.activeSignalName == null
                    Column(
                        modifier = Modifier
                            .widthIn(max = Layout.maxContentWidth)
                            .fillMaxSize(),
                    ) {
                        RemoteTopBar(
                            title = device.name,
                            subtitle = stringResource(
                                R.string.remote_subtitle,
                                device.brand,
                                device.model,
                                device.room,
                                profile.entry.protocolLabel,
                            ),
                            onBack = onBack,
                            backContentDescription = stringResource(R.string.remote_back),
                            modifier = Modifier.padding(
                                start = Layout.screenPadding,
                                end = Layout.screenPadding,
                                top = Layout.space8,
                                bottom = Layout.space4,
                            ),
                            actions = {
                                CategorySketch(
                                    category = device.category,
                                    modifier = Modifier.size(32.dp),
                                )
                                IconButton(
                                    onClick = onToggleFavorite,
                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                ) {
                                    Icon(
                                        imageVector = if (device.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                                        contentDescription = stringResource(R.string.remote_menu_favorite),
                                        tint = if (device.isFavorite) Color(0xFFD99A1E) else colors.onSurfaceVariant,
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
                                                renameName = device.name
                                                renameRoom = device.room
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
                                        if (state.isCustomProfile) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.remote_menu_edit_buttons)) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showEditButtonsSheet = true
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.remote_menu_export_json)) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    onExportCustomJson()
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
                                .padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space12),
                        ) {
                        if (device.category == DeviceCategory.WATER_HEATER) {
                            ReceiptBanner(
                                title = device.category.labelEn,
                                detail = stringResource(R.string.remote_heater_safety_notice),
                                isPositive = false,
                            )
                        }

                        state.activeSignalName?.let { sendingName ->
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = stringResource(R.string.remote_sending, sendingName),
                                style = typography.bodySmall,
                            )
                        }

                        val usedSignals = HashSet<String>()
                        when (device.category) {
                            DeviceCategory.FAN, DeviceCategory.AIR_PURIFIER -> {
                                ActionGroupSection(
                                    title = stringResource(R.string.remote_section_fan),
                                    profile = profile,
                                    actions = listOf(
                                        TvAction.POWER,
                                        TvAction.FAN_SPEED,
                                        TvAction.SPEED_UP,
                                        TvAction.SPEED_DOWN,
                                        TvAction.OSCILLATE,
                                        TvAction.MODE,
                                        TvAction.TIMER,
                                        TvAction.TIMER_UP,
                                        TvAction.TIMER_DOWN,
                                        TvAction.NIGHT_MODE,
                                        TvAction.AUTO_MODE,
                                    ),
                                    columns = 2,
                                    enabled = controlsEnabled,
                                    usedSignals = usedSignals,
                                    onSendSignal = onSendSignal,
                                )
                            }
                            DeviceCategory.CAMERA -> {
                                ActionGroupSection(
                                    title = stringResource(R.string.remote_section_camera),
                                    profile = profile,
                                    actions = listOf(
                                        TvAction.SHUTTER,
                                        TvAction.SHUTTER_DELAYED,
                                        TvAction.POWER,
                                        TvAction.RECORD,
                                    ),
                                    columns = 2,
                                    enabled = controlsEnabled,
                                    usedSignals = usedSignals,
                                    onSendSignal = onSendSignal,
                                )
                            }
                            DeviceCategory.LIGHTING -> {
                                ActionGroupSection(
                                    title = stringResource(R.string.remote_section_lighting),
                                    profile = profile,
                                    actions = listOf(
                                        TvAction.POWER,
                                        TvAction.BRIGHTNESS_UP,
                                        TvAction.BRIGHTNESS_DOWN,
                                        TvAction.COLOR,
                                        TvAction.LIGHT_MODE,
                                        TvAction.MODE,
                                        TvAction.TIMER,
                                    ),
                                    columns = 2,
                                    enabled = controlsEnabled,
                                    usedSignals = usedSignals,
                                    onSendSignal = onSendSignal,
                                )
                            }
                            DeviceCategory.WATER_HEATER -> {
                                ActionGroupSection(
                                    title = stringResource(R.string.remote_section_heater),
                                    profile = profile,
                                    actions = listOf(
                                        TvAction.POWER,
                                        TvAction.TEMP_DOWN,
                                        TvAction.TEMP_UP,
                                        TvAction.TIMER,
                                        TvAction.MODE,
                                        TvAction.OSCILLATE,
                                    ),
                                    columns = 2,
                                    enabled = controlsEnabled,
                                    usedSignals = usedSignals,
                                    onSendSignal = onSendSignal,
                                )
                            }
                            DeviceCategory.HDMI_SWITCH -> {
                                ActionGroupSection(
                                    title = stringResource(R.string.remote_section_ports),
                                    profile = profile,
                                    actions = listOf(TvAction.POWER, TvAction.INPUT, TvAction.NEXT, TvAction.PREVIOUS),
                                    columns = 2,
                                    enabled = controlsEnabled,
                                    usedSignals = usedSignals,
                                    onSendSignal = onSendSignal,
                                )
                                NumericKeypadSection(profile, controlsEnabled, usedSignals, onSendSignal)
                            }
                            else -> {
                                PrimaryRowSection(profile, controlsEnabled, usedSignals, onSendSignal)
                                VolumeChannelSection(profile, controlsEnabled, usedSignals, onSendSignal)
                                ActionGroupSection(
                                    title = stringResource(R.string.remote_section_playback),
                                    profile = profile,
                                    actions = listOf(
                                        TvAction.PREVIOUS,
                                        TvAction.REWIND,
                                        TvAction.PLAY_PAUSE,
                                        TvAction.PLAY,
                                        TvAction.PAUSE,
                                        TvAction.STOP,
                                        TvAction.FAST_FORWARD,
                                        TvAction.NEXT,
                                        TvAction.EJECT,
                                    ),
                                    columns = 3,
                                    enabled = controlsEnabled,
                                    usedSignals = usedSignals,
                                    onSendSignal = onSendSignal,
                                )
                                if (device.category in setOf(
                                        DeviceCategory.AV_RECEIVER,
                                        DeviceCategory.SOUNDBAR,
                                        DeviceCategory.HOME_THEATER,
                                    )
                                ) {
                                    ActionGroupSection(
                                        title = stringResource(R.string.remote_section_audio),
                                        profile = profile,
                                        actions = listOf(TvAction.SOUND_MODE, TvAction.EQ, TvAction.BASS),
                                        columns = 3,
                                        enabled = controlsEnabled,
                                        usedSignals = usedSignals,
                                        onSendSignal = onSendSignal,
                                    )
                                }
                                if (device.category == DeviceCategory.PROJECTOR) {
                                    ActionGroupSection(
                                        title = stringResource(R.string.remote_section_projector),
                                        profile = profile,
                                        actions = listOf(TvAction.FOCUS, TvAction.KEYSTONE_UP, TvAction.KEYSTONE_DOWN),
                                        columns = 3,
                                        enabled = controlsEnabled,
                                        usedSignals = usedSignals,
                                        onSendSignal = onSendSignal,
                                    )
                                }
                                if (device.category in setOf(
                                        DeviceCategory.SET_TOP_BOX,
                                        DeviceCategory.CHINESE_SATELLITE_TV,
                                        DeviceCategory.TV,
                                    )
                                ) {
                                    ActionGroupSection(
                                        title = stringResource(R.string.key_epg),
                                        profile = profile,
                                        actions = listOf(TvAction.EPG, TvAction.INFO, TvAction.V_GUIDE),
                                        columns = 3,
                                        enabled = controlsEnabled,
                                        usedSignals = usedSignals,
                                        onSendSignal = onSendSignal,
                                    )
                                }
                                DpadAndNavSection(profile, controlsEnabled, usedSignals, onSendSignal)
                                NumericKeypadSection(profile, controlsEnabled, usedSignals, onSendSignal)
                            }
                        }

                        val extras = profile.signals.filterNot { it.name in usedSignals }
                        if (extras.isNotEmpty()) {
                            SectionLabel(stringResource(R.string.remote_section_extra))
                            val inlineLimit = 6
                            SignalGridRows(
                                signals = extras.take(inlineLimit),
                                columns = 2,
                                enabled = controlsEnabled,
                                onSendSignal = onSendSignal,
                            )
                            if (extras.size > inlineLimit) {
                                OutlinedButton(
                                    onClick = { showMoreKeysSheet = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = Layout.minTouch),
                                ) {
                                    Text(stringResource(R.string.remote_more_keys, extras.size - inlineLimit))
                                }
                            }
                        }

                        val lastReceipt = state.lastReceipt
                        if (lastReceipt != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = Layout.space12, vertical = Layout.space8),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.remote_receipt_header,
                                            lastReceipt.signalName,
                                            stringResource(lastReceipt.receipt.titleResId),
                                        ),
                                        style = typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(lastReceipt.receipt.detailResId),
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (showMoreKeysSheet && extras.isNotEmpty()) {
                            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                            ModalBottomSheet(
                                onDismissRequest = { showMoreKeysSheet = false },
                                sheetState = sheetState,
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
                                        text = stringResource(R.string.remote_section_extra),
                                        style = typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    SignalGridRows(
                                        signals = extras,
                                        columns = 2,
                                        enabled = controlsEnabled,
                                        onSendSignal = { sig ->
                                            showMoreKeysSheet = false
                                            onSendSignal(sig)
                                        },
                                    )
                                    Spacer(modifier = Modifier.height(Layout.space20))
                                }
                            }
                        }

                        state.pendingConfirmSignal?.let { pending ->
                            AlertDialog(
                                onDismissRequest = onDismissPendingSignal,
                                title = { Text(stringResource(R.string.remote_heater_confirm_title)) },
                                text = {
                                    Text(
                                        stringResource(
                                            R.string.remote_heater_confirm_body,
                                            actionLabel(pending),
                                            device.name,
                                        ),
                                    )
                                },
                                confirmButton = {
                                    Button(onClick = onConfirmPendingSignal) {
                                        Text(stringResource(R.string.remote_heater_confirm_send))
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = onDismissPendingSignal) {
                                        Text(stringResource(R.string.remote_cancel))
                                    }
                                },
                            )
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

                        if (showEditButtonsSheet && state.isCustomProfile) {
                            ModalBottomSheet(
                                onDismissRequest = { showEditButtonsSheet = false },
                                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = Layout.screenPadding, vertical = Layout.space12)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space10),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Custom Button Layout Editor", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                                        TextButton(
                                            onClick = onResetCustomLayout,
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text("Reset layout")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OutlinedTextField(
                                            value = newButtonDraft,
                                            onValueChange = { newButtonDraft = it },
                                            singleLine = true,
                                            label = { Text("New button label") },
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = {
                                                onAddCustomButton(newButtonDraft, null)
                                                newButtonDraft = ""
                                            },
                                            enabled = newButtonDraft.isNotBlank(),
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text("Add")
                                        }
                                    }
                                    profile.signals.forEachIndexed { idx, sig ->
                                        var draftLabel by remember(sig.name, idx) { mutableStateOf(sig.name) }
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            color = colors.surfaceVariant.copy(alpha = 0.55f),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(Layout.space8),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(Layout.space4),
                                            ) {
                                                OutlinedTextField(
                                                    value = draftLabel,
                                                    onValueChange = { draftLabel = it },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                TextButton(
                                                    onClick = { onRenameCustomButton(idx, draftLabel) },
                                                    enabled = draftLabel.isNotBlank() && draftLabel != sig.name,
                                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                                ) { Text("Save") }
                                                IconButton(
                                                    onClick = { onMoveCustomButton(idx, -1) },
                                                    enabled = idx > 0,
                                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                                ) {
                                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up")
                                                }
                                                IconButton(
                                                    onClick = { onMoveCustomButton(idx, 1) },
                                                    enabled = idx < profile.signals.lastIndex,
                                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                                ) {
                                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down")
                                                }
                                                IconButton(
                                                    onClick = { onRemoveCustomButton(idx) },
                                                    enabled = profile.signals.size > 1,
                                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                                ) {
                                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove button")
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(Layout.space16))
                                }
                            }
                        }

                        if (showDeleteDialog) {
                            AlertDialog(
                                onDismissRequest = { showDeleteDialog = false },
                                title = { Text(stringResource(R.string.remote_menu_delete)) },
                                text = { Text("Remove ${device.name} from saved remotes?") },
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
private fun ActionGroupSection(
    title: String,
    profile: TvProfile,
    actions: List<TvAction>,
    columns: Int,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val signals = actions.mapNotNull { action ->
        profile.findSignal(action)?.also { usedSignals.add(it.name) }
    }
    if (signals.isEmpty()) return

    SectionLabel(title)
    SignalGridRows(
        signals = signals,
        columns = columns,
        enabled = enabled,
        onSendSignal = onSendSignal,
    )
}

@Composable
private fun PrimaryRowSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val actions = listOf(TvAction.POWER, TvAction.INPUT, TvAction.MUTE)
    val signals = actions.mapNotNull { action ->
        profile.findSignal(action)?.also { usedSignals.add(it.name) }
    }
    if (signals.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_primary))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
    ) {
        signals.forEach { signal ->
            val label = actionLabel(signal)
            RemoteKeyButton(
                label = label,
                emphasized = signal.action == TvAction.POWER,
                enabled = enabled,
                onClick = { onSendSignal(signal) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VolumeChannelSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val volUp = profile.findSignal(TvAction.VOL_UP)?.also { usedSignals.add(it.name) }
    val volDown = profile.findSignal(TvAction.VOL_DOWN)?.also { usedSignals.add(it.name) }
    val chUp = profile.findSignal(TvAction.CH_UP)?.also { usedSignals.add(it.name) }
    val chDown = profile.findSignal(TvAction.CH_DOWN)?.also { usedSignals.add(it.name) }

    val volButtons = listOfNotNull(volUp, volDown)
    val chButtons = listOfNotNull(chUp, chDown)
    if (volButtons.isEmpty() && chButtons.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_media))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Layout.space12),
    ) {
        if (volButtons.isNotEmpty()) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                volButtons.forEach { signal ->
                    RemoteKeyButton(
                        label = actionLabel(signal),
                        enabled = enabled,
                        onClick = { onSendSignal(signal) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (chButtons.isNotEmpty()) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                chButtons.forEach { signal ->
                    RemoteKeyButton(
                        label = actionLabel(signal),
                        enabled = enabled,
                        onClick = { onSendSignal(signal) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DpadAndNavSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val up = profile.findSignal(TvAction.UP)?.also { usedSignals.add(it.name) }
    val down = profile.findSignal(TvAction.DOWN)?.also { usedSignals.add(it.name) }
    val left = profile.findSignal(TvAction.LEFT)?.also { usedSignals.add(it.name) }
    val right = profile.findSignal(TvAction.RIGHT)?.also { usedSignals.add(it.name) }
    val ok = profile.findSignal(TvAction.OK)?.also { usedSignals.add(it.name) }

    val navActions = listOf(TvAction.MENU, TvAction.HOME, TvAction.EXIT, TvAction.SETTINGS)
    val navSignals = navActions.mapNotNull { action ->
        profile.findSignal(action)?.also { usedSignals.add(it.name) }
    }

    val hasDpad = listOfNotNull(up, down, left, right, ok).isNotEmpty()
    if (!hasDpad && navSignals.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_dpad))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space8),
        ) {
            if (hasDpad) {
                if (up != null) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        RemoteKeyButton(
                            label = actionLabel(up),
                            enabled = enabled,
                            onClick = { onSendSignal(up) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
                if (left != null || ok != null || right != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        DpadSlot(left, enabled, onSendSignal, Modifier.weight(1f))
                        DpadSlot(ok, enabled, onSendSignal, Modifier.weight(1f), emphasized = true)
                        DpadSlot(right, enabled, onSendSignal, Modifier.weight(1f))
                    }
                }
                if (down != null) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        RemoteKeyButton(
                            label = actionLabel(down),
                            enabled = enabled,
                            onClick = { onSendSignal(down) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (navSignals.isNotEmpty()) {
                SignalGridRows(
                    signals = navSignals,
                    columns = 2,
                    enabled = enabled,
                    onSendSignal = onSendSignal,
                )
            }
        }
    }
}

@Composable
private fun DpadSlot(
    signal: TvSignal?,
    enabled: Boolean,
    onSendSignal: (TvSignal) -> Unit,
    modifier: Modifier,
    emphasized: Boolean = false,
) {
    if (signal != null) {
        RemoteKeyButton(
            label = actionLabel(signal),
            emphasized = emphasized,
            enabled = enabled,
            onClick = { onSendSignal(signal) },
            modifier = modifier,
        )
    } else {
        Box(modifier)
    }
}

@Composable
private fun NumericKeypadSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val digitActions = listOf(
        TvAction.DIGIT_1, TvAction.DIGIT_2, TvAction.DIGIT_3,
        TvAction.DIGIT_4, TvAction.DIGIT_5, TvAction.DIGIT_6,
        TvAction.DIGIT_7, TvAction.DIGIT_8, TvAction.DIGIT_9,
        TvAction.DIGIT_0,
    )
    val digits = digitActions.mapNotNull { action ->
        profile.findSignal(action)?.also { usedSignals.add(it.name) }
    }
    if (digits.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_digits))
    val oneToNine = digits.filter { it.action != TvAction.DIGIT_0 }
    val zero = digits.firstOrNull { it.action == TvAction.DIGIT_0 }
    Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
        SignalGridRows(
            signals = oneToNine,
            columns = 3,
            enabled = enabled,
            onSendSignal = onSendSignal,
        )
        if (zero != null) {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                RemoteKeyButton(
                    label = actionLabel(zero),
                    enabled = enabled,
                    onClick = { onSendSignal(zero) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SignalGridRows(
    signals: List<TvSignal>,
    columns: Int,
    enabled: Boolean,
    onSendSignal: (TvSignal) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
        signals.chunked(columns).forEach { rowSignals ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                rowSignals.forEach { signal ->
                    RemoteKeyButton(
                        label = actionLabel(signal),
                        enabled = enabled,
                        onClick = { onSendSignal(signal) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowSignals.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun actionLabel(signal: TvSignal): String = when (signal.action) {
    TvAction.POWER -> stringResource(R.string.key_power)
    TvAction.INPUT -> stringResource(R.string.key_input)
    TvAction.MUTE -> stringResource(R.string.key_mute)
    TvAction.VOL_UP -> stringResource(R.string.key_vol_up)
    TvAction.VOL_DOWN -> stringResource(R.string.key_vol_down)
    TvAction.CH_UP -> stringResource(R.string.key_ch_up)
    TvAction.CH_DOWN -> stringResource(R.string.key_ch_down)
    TvAction.UP -> stringResource(R.string.key_up)
    TvAction.DOWN -> stringResource(R.string.key_down)
    TvAction.LEFT -> stringResource(R.string.key_left)
    TvAction.RIGHT -> stringResource(R.string.key_right)
    TvAction.OK -> stringResource(R.string.key_ok)
    TvAction.MENU -> stringResource(R.string.key_menu)
    TvAction.HOME -> stringResource(R.string.key_home)
    TvAction.EXIT -> stringResource(R.string.key_exit)
    TvAction.SETTINGS -> stringResource(R.string.key_settings)
    TvAction.SLEEP -> stringResource(R.string.key_sleep)
    TvAction.CAPTION -> stringResource(R.string.key_caption)
    TvAction.DISPLAY -> stringResource(R.string.key_display)
    TvAction.RECALL -> stringResource(R.string.key_recall)
    TvAction.RESET -> stringResource(R.string.key_reset)
    TvAction.V_GUIDE -> stringResource(R.string.key_v_guide)
    TvAction.APP_MENU -> stringResource(R.string.key_app_menu)
    TvAction.ACCOUNT -> stringResource(R.string.key_account)
    TvAction.RECORD -> stringResource(R.string.key_record)
    TvAction.USB -> stringResource(R.string.key_usb)
    TvAction.SATELLITE -> stringResource(R.string.key_satellite)
    TvAction.NETFLIX -> stringResource(R.string.key_netflix)
    TvAction.YOUTUBE -> stringResource(R.string.key_youtube)
    TvAction.PRIME_VIDEO -> stringResource(R.string.key_prime_video)
    TvAction.DISNEY_PLUS -> stringResource(R.string.key_disney_plus)
    TvAction.PAIR_REMOTE -> stringResource(R.string.key_pair_remote)
    TvAction.PLAY -> stringResource(R.string.key_play)
    TvAction.PAUSE -> stringResource(R.string.key_pause)
    TvAction.PLAY_PAUSE -> stringResource(R.string.key_play_pause)
    TvAction.STOP -> stringResource(R.string.key_stop)
    TvAction.EJECT -> stringResource(R.string.key_eject)
    TvAction.PREVIOUS -> stringResource(R.string.key_previous)
    TvAction.NEXT -> stringResource(R.string.key_next)
    TvAction.REWIND -> stringResource(R.string.key_rewind)
    TvAction.FAST_FORWARD -> stringResource(R.string.key_fast_forward)
    TvAction.EPG -> stringResource(R.string.key_epg)
    TvAction.INFO -> stringResource(R.string.key_info)
    TvAction.SPEED_UP -> stringResource(R.string.key_speed_up)
    TvAction.SPEED_DOWN -> stringResource(R.string.key_speed_down)
    TvAction.FAN_SPEED -> stringResource(R.string.key_fan_speed)
    TvAction.OSCILLATE -> stringResource(R.string.key_oscillate)
    TvAction.MODE -> stringResource(R.string.key_mode)
    TvAction.TIMER -> stringResource(R.string.key_timer)
    TvAction.TIMER_UP -> stringResource(R.string.key_timer_up)
    TvAction.TIMER_DOWN -> stringResource(R.string.key_timer_down)
    TvAction.TEMP_UP -> stringResource(R.string.key_temp_up)
    TvAction.TEMP_DOWN -> stringResource(R.string.key_temp_down)
    TvAction.NIGHT_MODE -> stringResource(R.string.key_night_mode)
    TvAction.AUTO_MODE -> stringResource(R.string.key_auto_mode)
    TvAction.SOUND_MODE -> stringResource(R.string.key_sound_mode)
    TvAction.EQ -> stringResource(R.string.key_eq)
    TvAction.BASS -> stringResource(R.string.key_bass)
    TvAction.FOCUS -> stringResource(R.string.key_focus)
    TvAction.KEYSTONE_UP -> stringResource(R.string.key_keystone_up)
    TvAction.KEYSTONE_DOWN -> stringResource(R.string.key_keystone_down)
    TvAction.SHUTTER -> stringResource(R.string.key_shutter)
    TvAction.SHUTTER_DELAYED -> stringResource(R.string.key_shutter_delayed)
    TvAction.BRIGHTNESS_UP -> stringResource(R.string.key_brightness_up)
    TvAction.BRIGHTNESS_DOWN -> stringResource(R.string.key_brightness_down)
    TvAction.COLOR -> stringResource(R.string.key_color)
    TvAction.LIGHT_MODE -> stringResource(R.string.key_light_mode)
    TvAction.DIGIT_0 -> "0"
    TvAction.DIGIT_1 -> "1"
    TvAction.DIGIT_2 -> "2"
    TvAction.DIGIT_3 -> "3"
    TvAction.DIGIT_4 -> "4"
    TvAction.DIGIT_5 -> "5"
    TvAction.DIGIT_6 -> "6"
    TvAction.DIGIT_7 -> "7"
    TvAction.DIGIT_8 -> "8"
    TvAction.DIGIT_9 -> "9"
    null -> signal.name.replace('_', ' ')
}

@Preview
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TvRemoteReadyPreview() {
    RemotePlusTheme {
        val sample = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))
        val entry = BundledTvCatalog.STARTER_ENTRIES.first()
        TvRemoteScreen(
            state = TvRemoteUiState.Ready(
                device = PairedDevice(
                    id = 1L,
                    pairingId = "p1",
                    profileId = entry.id,
                    brand = entry.brand,
                    model = entry.model,
                    name = "Living Room TV",
                    room = "Living Room",
                    createdAtEpochMs = 1L,
                ),
                profile = TvProfile(
                    entry = entry,
                    signals = listOf(
                        TvSignal("Power", TvAction.POWER, sample),
                        TvSignal("Input", TvAction.INPUT, sample),
                        TvSignal("Mute", TvAction.MUTE, sample),
                        TvSignal("Vol_up", TvAction.VOL_UP, sample),
                        TvSignal("Vol_dn", TvAction.VOL_DOWN, sample),
                        TvSignal("Ch_next", TvAction.CH_UP, sample),
                        TvSignal("Up", TvAction.UP, sample),
                        TvSignal("Down", TvAction.DOWN, sample),
                        TvSignal("Left", TvAction.LEFT, sample),
                        TvSignal("Right", TvAction.RIGHT, sample),
                        TvSignal("OK", TvAction.OK, sample),
                        TvSignal("Home", TvAction.HOME, sample),
                    ),
                ),
                lastReceipt = RemoteSessionReceipt("Vol_up", IrSendReceipt.SENT_UNVERIFIED),
            ),
            onBack = {},
            onSendSignal = {},
        )
    }
}
