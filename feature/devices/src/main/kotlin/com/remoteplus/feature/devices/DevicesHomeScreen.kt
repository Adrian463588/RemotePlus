package com.remoteplus.feature.devices

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.CategorySketch
import com.remoteplus.core.designsystem.EnergyHomeSketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteSketch
import com.remoteplus.core.designsystem.RobotSketch
import com.remoteplus.core.designsystem.SectionHeader
import com.remoteplus.core.designsystem.TabularNumeralStyle
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import com.remoteplus.core.nativebridge.NativeBridgeStatus

@Composable
fun DevicesHomeRoute(
    viewModel: DevicesHomeViewModel,
    onAddDevice: () -> Unit,
    onOpenRemote: (Long) -> Unit,
    onOpenSmartPlug: (Long) -> Unit = {},
    onOpenSmartBulb: (Long) -> Unit = {},
    onOpenGroup: (Long) -> Unit = {},
    onOpenEnergy: () -> Unit = {},
    onOpenSmart: () -> Unit = {},
    onCreateAutomation: () -> Unit = {},
    onCreateTapToRun: () -> Unit = {},
    onScanQrCode: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onRequestAuth: (reason: String, onVerified: () -> Unit) -> Unit = { _, cb -> cb() },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DevicesHomeScreen(
        state = state,
        onRefreshHardware = viewModel::refreshHardware,
        onAddDevice = onAddDevice,
        onOpenRemote = onOpenRemote,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onSelectRoom = viewModel::onSelectRoom,
        onSelectHomeTab = viewModel::selectHomeTab,
        onClearFilters = viewModel::clearFilters,
        onRequestDelete = viewModel::requestDelete,
        onCancelDelete = viewModel::cancelDelete,
        onConfirmDelete = viewModel::confirmDelete,
        onToggleFavorite = viewModel::toggleFavorite,
        onToggleIotFavorite = viewModel::toggleIotFavorite,
        onRequestRename = viewModel::requestRename,
        onRenameNameChange = viewModel::onRenameNameChange,
        onRenameRoomChange = viewModel::onRenameRoomChange,
        onCancelRename = viewModel::cancelRename,
        onConfirmRename = viewModel::confirmRename,
        onDuplicate = viewModel::duplicateDevice,
        onOpenSmartPlug = onOpenSmartPlug,
        onOpenSmartBulb = onOpenSmartBulb,
        onOpenGroup = onOpenGroup,
        onOpenEnergy = onOpenEnergy,
        onOpenSmart = onOpenSmart,
        onCreateAutomation = onCreateAutomation,
        onCreateTapToRun = onCreateTapToRun,
        onScanQrCode = onScanQrCode,
        onOpenAssistant = onOpenAssistant,
        onUpdateDashboardCards = viewModel::updateDashboardCards,
        onSelectHome = viewModel::selectHome,
        onCreateHome = viewModel::createHome,
        onCreateRoomGroup = viewModel::createRoomGroup,
        onQuickToggleIot = { dev ->
            if (dev.appChildLock) {
                onRequestAuth("Authenticate to switch Child-Locked '${dev.name}'") {
                    viewModel.quickToggleIot(dev, authenticatedUnlock = true)
                }
            } else {
                viewModel.quickToggleIot(dev, authenticatedUnlock = false)
            }
        },
        onConfirmHighRiskToggleIot = { dev ->
            if (dev.appChildLock) {
                onRequestAuth("Authenticate to switch High-Risk '${dev.name}'") {
                    viewModel.quickToggleIot(dev, authenticatedUnlock = true)
                }
            } else {
                viewModel.quickToggleIot(dev, authenticatedUnlock = true)
            }
        },
        onRequestDeleteIot = viewModel::requestDeleteIot,
        onCancelDeleteIot = viewModel::cancelDeleteIot,
        onConfirmDeleteIot = viewModel::confirmDeleteIot,
        onRunScene = viewModel::runQuickScene,
        onDismissSmartBanner = viewModel::dismissSmartBanner,
    )
}

@Composable
fun DevicesHomeScreen(
    state: DevicesHomeUiState,
    onRefreshHardware: () -> Unit,
    onAddDevice: () -> Unit,
    onOpenRemote: (Long) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectRoom: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onRequestDelete: (PairedDevice) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onToggleFavorite: (PairedDevice) -> Unit = {},
    onToggleIotFavorite: (SmartDevice) -> Unit = {},
    onSelectHomeTab: (HomeTab) -> Unit = {},
    onRequestRename: (PairedDevice) -> Unit = {},
    onRenameNameChange: (String) -> Unit = {},
    onRenameRoomChange: (String) -> Unit = {},
    onCancelRename: () -> Unit = {},
    onConfirmRename: () -> Unit = {},
    onDuplicate: (PairedDevice) -> Unit = {},
    onOpenSmartPlug: (Long) -> Unit = {},
    onOpenSmartBulb: (Long) -> Unit = {},
    onOpenGroup: (Long) -> Unit = {},
    onOpenEnergy: () -> Unit = {},
    onOpenSmart: () -> Unit = {},
    onCreateAutomation: () -> Unit = {},
    onCreateTapToRun: () -> Unit = {},
    onScanQrCode: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onUpdateDashboardCards: (Boolean, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onSelectHome: (Long) -> Unit = {},
    onCreateHome: (String) -> Unit = {},
    onCreateRoomGroup: (String, String, List<String>) -> Unit = { _, _, _ -> },
    onQuickToggleIot: (SmartDevice) -> Unit = {},
    onConfirmHighRiskToggleIot: (SmartDevice) -> Unit = {},
    onRequestDeleteIot: (SmartDevice) -> Unit = {},
    onCancelDeleteIot: () -> Unit = {},
    onConfirmDeleteIot: () -> Unit = {},
    onRunScene: (Long) -> Unit = {},
    onDismissSmartBanner: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val result = state.hardwareStatus as? HardwareStatusState.Result

    var showHomeDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var pendingHighRiskToggle by remember { mutableStateOf<SmartDevice?>(null) }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            val useInlineSketch = maxWidth >= Layout.maxContentWidth && maxHeight < Layout.shortWindowHeight
            val gridColumns = if (maxWidth >= Layout.maxContentWidth) 3 else 2
            Column(
                modifier = Modifier
                    .widthIn(max = Layout.maxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Layout.screenPadding, vertical = Layout.space12),
                verticalArrangement = Arrangement.spacedBy(Layout.space12),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = Layout.minTouch)
                            .clickable { showHomeDialog = true },
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.devices_brand),
                            style = typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                        )
                        Text(
                            text = "${state.activeHome.name} ▾",
                            style = typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    Box {
                        Surface(
                            onClick = { showAddMenu = true },
                            modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                            shape = MaterialTheme.shapes.large,
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space10),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+ Add",
                                    style = typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showAddMenu,
                            onDismissRequest = { showAddMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Add Device") },
                                onClick = {
                                    showAddMenu = false
                                    onAddDevice()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Create Automation") },
                                onClick = {
                                    showAddMenu = false
                                    onCreateAutomation()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Create Tap-to-Run") },
                                onClick = {
                                    showAddMenu = false
                                    onCreateTapToRun()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Add Card") },
                                onClick = {
                                    showAddMenu = false
                                    showAddCardDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Scan QR Code") },
                                onClick = {
                                    showAddMenu = false
                                    onScanQrCode()
                                },
                            )
                        }
                    }
                }

                // Home View Tabs (Favorites / All / Unassigned)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    HomeTab.entries.forEach { tab ->
                        FilterChip(
                            selected = state.selectedHomeTab == tab,
                            onClick = { onSelectHomeTab(tab) },
                            label = { Text(tab.labelEn) },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        )
                    }
                }

                state.smartBanner?.let { banner ->
                    ReceiptBanner(
                        title = "Smart Home",
                        detail = banner,
                        isPositive = !banner.contains("locked", ignoreCase = true) && !banner.contains("failed", ignoreCase = true),
                    )
                    TextButton(
                        onClick = onDismissSmartBanner,
                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                    ) {
                        Text("Dismiss")
                    }
                }

                if (state.showEnergyCard) {
                    Surface(
                        onClick = onOpenEnergy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.primaryContainer,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Today's energy", style = typography.labelMedium, color = colors.onPrimaryContainer)
                                Text(
                                    text = "${"%.2f".format(state.todayEnergyKwh)} kWh",
                                    style = typography.headlineMedium.merge(TabularNumeralStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onPrimaryContainer,
                                )
                                Text(
                                    text = "Current load: ${"%.1f".format(state.currentLoadWatts)} W · Energy dashboard >",
                                    style = typography.bodySmall.merge(TabularNumeralStyle),
                                    color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                            EnergyHomeSketch(modifier = Modifier.size(44.dp))
                        }
                    }
                }

                if (state.showIndoorEnvCard) {
                    val hasLocalSensor = state.indoorTempC != null || state.indoorHumidityPct != null
                    Surface(
                        onClick = { if (!hasLocalSensor) onAddDevice() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surfaceVariant,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space10),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Indoor Environment", style = typography.labelMedium, color = colors.onSurfaceVariant)
                                if (hasLocalSensor) {
                                    val metrics = buildList {
                                        state.indoorTempC?.let { add("${"%.1f".format(it)} °C") }
                                        state.indoorHumidityPct?.let { add("${"%.0f".format(it)}% RH") }
                                    }.joinToString(" · ")
                                    Text(
                                        text = metrics,
                                        style = typography.titleMedium.merge(TabularNumeralStyle),
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${state.indoorSensorName ?: "Local Sensor"} · Offline telemetry",
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                } else {
                                    Text(
                                        text = "No local sensor paired",
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Pair a local sensor to view live indoor readings.",
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                            TextButton(
                                onClick = { showAddCardDialog = true },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Cards")
                            }
                        }
                    }
                }

                // Quick Local AI Assistant shortcut bar
                Surface(
                    onClick = onOpenAssistant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Layout.minTouch),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Layout.space12, vertical = Layout.space10),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space10),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RobotSketch(modifier = Modifier.size(30.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ask Local AI", style = typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.primary)
                            Text(
                                text = "Control AC, bulbs, plugs, or scenes offline",
                                style = typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text("Ask >", style = typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.primary)
                    }
                }

                // Quick Scenes & Room Groups strip
                if (state.showQuickScenesCard && (state.quickScenes.isNotEmpty() || state.deviceGroups.isNotEmpty() || state.allIotDevices.isNotEmpty() || state.allDevices.isNotEmpty())) {
                    SectionHeader(
                        title = "Groups & Quick Scenes",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space4)) {
                                TextButton(
                                    onClick = { showGroupDialog = true },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("+ Group")
                                }
                                TextButton(
                                    onClick = onOpenSmart,
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Edit")
                                }
                            }
                        },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        state.deviceGroups.forEach { grp ->
                            FilterChip(
                                selected = false,
                                onClick = { onOpenGroup(grp.id) },
                                label = { Text("${grp.name} (${grp.memberDeviceIds.size})") },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            )
                        }
                        state.quickScenes.forEach { scene ->
                            OutlinedButton(
                                onClick = { onRunScene(scene.id) },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("▶ ${scene.name}")
                            }
                        }
                    }
                }

                // Smart IoT Devices Grid
                if (state.allIotDevices.isNotEmpty()) {
                    SectionHeader(title = "Smart Home Devices (${state.filteredIotDevices.size})")
                    if (state.filteredIotDevices.isEmpty()) {
                        Text(
                            text = "No smart devices in ${state.selectedHomeTab.labelEn}.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    state.filteredIotDevices.chunked(gridColumns).forEach { rowDevs ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            rowDevs.forEach { dev ->
                                val st = state.iotStates[dev.id]
                                val isOn = st?.powerOn == true
                                val statusBadge = resolveIotStatusBadge(st)
                                val isHighRisk = dev.isHighRiskLoad || dev.category == DeviceCategory.SMART_PUMP
                                var iotMenuExpanded by remember { mutableStateOf(false) }
                                Surface(
                                    onClick = {
                                        when (dev.category) {
                                            DeviceCategory.SMART_BULB, DeviceCategory.LIGHTING ->
                                                onOpenSmartBulb(dev.id)
                                            else -> onOpenSmartPlug(dev.id)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (isOn) colors.secondaryContainer.copy(alpha = 0.85f) else colors.surface,
                                    border = BorderStroke(1.dp, if (isOn) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(Layout.space12),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CategorySketch(
                                                category = dev.category,
                                                modifier = Modifier.size(32.dp),
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = { onToggleIotFavorite(dev) },
                                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                                ) {
                                                    Icon(
                                                        imageVector = if (dev.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                                                        contentDescription = "Favorite ${dev.name}",
                                                        tint = if (dev.isFavorite) Color(0xFFD99A1E) else colors.onSurfaceVariant,
                                                    )
                                                }
                                                Box {
                                                    IconButton(
                                                        onClick = { iotMenuExpanded = true },
                                                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.MoreVert,
                                                            contentDescription = stringResource(R.string.devices_more_actions),
                                                        )
                                                    }
                                                    DropdownMenu(
                                                        expanded = iotMenuExpanded,
                                                        onDismissRequest = { iotMenuExpanded = false },
                                                    ) {
                                                        DropdownMenuItem(
                                                            text = { Text("Open details") },
                                                            onClick = {
                                                                iotMenuExpanded = false
                                                                when (dev.category) {
                                                                    DeviceCategory.SMART_BULB, DeviceCategory.LIGHTING ->
                                                                        onOpenSmartBulb(dev.id)
                                                                    else -> onOpenSmartPlug(dev.id)
                                                                }
                                                            },
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(R.string.devices_remove), color = colors.error) },
                                                            onClick = {
                                                                iotMenuExpanded = false
                                                                onRequestDeleteIot(dev)
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Text(
                                            text = dev.name,
                                            style = typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val detailLine = buildString {
                                            append(dev.room.ifBlank { "Unassigned" })
                                            append(" · ")
                                            append(statusBadge)
                                            st?.activePowerW?.let { append(" · ${"%.1f".format(it)} W") }
                                            st?.brightnessPct?.let { append(" · $it%") }
                                        }
                                        Text(
                                            text = detailLine,
                                            style = typography.bodySmall.merge(TabularNumeralStyle),
                                            color = if (statusBadge == "Online") colors.primary else colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            val flagsLine = buildList {
                                                if (isHighRisk) add("High-Risk")
                                                if (dev.appChildLock || dev.physicalChildLock) add("Child Lock")
                                                if ((st?.faultCode ?: 0) != 0) add("Fault #${st?.faultCode}")
                                            }.joinToString(" · ")
                                            Text(
                                                text = flagsLine,
                                                style = typography.labelSmall,
                                                color = if ((st?.faultCode ?: 0) != 0) colors.error else colors.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Surface(
                                                onClick = {
                                                    if (isHighRisk && !isOn) {
                                                        pendingHighRiskToggle = dev
                                                    } else {
                                                        onQuickToggleIot(dev)
                                                    }
                                                },
                                                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                                shape = MaterialTheme.shapes.small,
                                                color = if (isOn) colors.primary else colors.surfaceVariant,
                                                contentColor = if (isOn) colors.onPrimary else colors.onSurface,
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = Layout.space10),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = if (isOn) "ON" else "OFF",
                                                        style = typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(gridColumns - rowDevs.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                SavedDevicesSection(
                    state = state,
                    onAddDevice = onAddDevice,
                    onOpenRemote = onOpenRemote,
                    onSearchQueryChange = onSearchQueryChange,
                    onSelectRoom = onSelectRoom,
                    onClearFilters = onClearFilters,
                    onRequestDelete = onRequestDelete,
                    onToggleFavorite = onToggleFavorite,
                    onRequestRename = onRequestRename,
                    onDuplicate = onDuplicate,
                )

                InfraredHardwarePanel(
                    capabilities = result?.infrared,
                    previousWorkPending = result?.previousWorkPending == true,
                    inlineSketch = useInlineSketch,
                    onRefresh = onRefreshHardware,
                )

                LocalBridgePanel(result?.nativeBridge)
            }
        }
    }

    val pendingDelete = state.pendingDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = onCancelDelete,
            title = { Text(stringResource(R.string.devices_remove_title, pendingDelete.name)) },
            text = { Text(stringResource(R.string.devices_remove_body)) },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDelete,
                    enabled = !state.isDeleting,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text(
                        text = stringResource(R.string.devices_remove_confirm),
                        color = colors.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelDelete,
                    enabled = !state.isDeleting,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.devices_remove_cancel))
                }
            },
        )
    }

    if (state.pendingRename != null) {
        AlertDialog(
            onDismissRequest = onCancelRename,
            title = { Text(stringResource(R.string.devices_rename_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    OutlinedTextField(
                        value = state.renameNameDraft,
                        onValueChange = onRenameNameChange,
                        singleLine = true,
                        label = { Text(stringResource(R.string.pair_name_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state.renameRoomDraft,
                        onValueChange = onRenameRoomChange,
                        singleLine = true,
                        label = { Text(stringResource(R.string.pair_room_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmRename,
                    enabled = state.renameNameDraft.isNotBlank() && state.renameRoomDraft.isNotBlank(),
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.devices_rename_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelRename,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.devices_remove_cancel))
                }
            },
        )
    }

    state.pendingDeleteIot?.let { iotTarget ->
        AlertDialog(
            onDismissRequest = onCancelDeleteIot,
            title = { Text("Remove ${iotTarget.name}?") },
            text = { Text("Removes this local smart device and clears its Keystore key reference.") },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDeleteIot,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text("Remove", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelDeleteIot,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showHomeDialog) {
        var newHomeName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showHomeDialog = false },
            title = { Text("Homes & Spaces") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    state.homes.forEach { home ->
                        FilterChip(
                            selected = home.id == state.activeHome.id,
                            onClick = {
                                onSelectHome(home.id)
                                showHomeDialog = false
                            },
                            label = { Text(home.name) },
                        )
                    }
                    OutlinedTextField(
                        value = newHomeName,
                        onValueChange = { newHomeName = it },
                        label = { Text("New home name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newHomeName.isNotBlank()) onCreateHome(newHomeName)
                        showHomeDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Add Home")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showHomeDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Close")
                }
            },
        )
    }

    if (showGroupDialog) {
        var grpName by remember { mutableStateOf("") }
        var grpRoom by remember { mutableStateOf("Living Room") }
        val checkedIds = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            title = { Text("Create Room Device Group") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    OutlinedTextField(
                        value = grpName,
                        onValueChange = { grpName = it },
                        label = { Text("Group name (e.g. Lampu Ruang Tengah)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = grpRoom,
                        onValueChange = { grpRoom = it },
                        label = { Text("Room name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Select devices to control together:", style = typography.labelLarge)
                    state.allIotDevices.forEach { dev ->
                        val checked = dev.universalId in checkedIds
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) checkedIds.add(dev.universalId) else checkedIds.remove(dev.universalId)
                                },
                            )
                            Text("${dev.name} (${dev.room})")
                        }
                    }
                    state.allDevices.forEach { ir ->
                        val uid = "ir:${ir.id}"
                        val checked = uid in checkedIds
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) checkedIds.add(uid) else checkedIds.remove(uid)
                                },
                            )
                            Text("${ir.name} (${ir.room} · IR)")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreateRoomGroup(grpName, grpRoom, checkedIds.toList())
                        showGroupDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showGroupDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAddCardDialog) {
        var draftEnergy by remember(state.showEnergyCard) { mutableStateOf(state.showEnergyCard) }
        var draftIndoor by remember(state.showIndoorEnvCard) { mutableStateOf(state.showIndoorEnvCard) }
        var draftScenes by remember(state.showQuickScenesCard) { mutableStateOf(state.showQuickScenesCard) }
        AlertDialog(
            onDismissRequest = { showAddCardDialog = false },
            title = { Text("Customize Dashboard Cards") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = draftEnergy, onCheckedChange = { draftEnergy = it })
                        Text("Today's Energy Summary")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = draftIndoor, onCheckedChange = { draftIndoor = it })
                        Text("Indoor Environment (Local Sensor)")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = draftScenes, onCheckedChange = { draftScenes = it })
                        Text("Groups & Quick Scenes")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateDashboardCards(draftEnergy, draftIndoor, draftScenes)
                        showAddCardDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddCardDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    pendingHighRiskToggle?.let { pumpDev ->
        AlertDialog(
            onDismissRequest = { pendingHighRiskToggle = null },
            title = { Text("High-Risk Load Warning") },
            text = {
                Text("'${pumpDev.name}' is marked as a high-risk load / water pump. Confirm that the connected equipment is safe to energize before switching ON.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = pumpDev
                        pendingHighRiskToggle = null
                        onConfirmHighRiskToggleIot(target)
                    },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Confirm Turn ON", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingHighRiskToggle = null },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

private fun resolveIotStatusBadge(state: SmartDeviceState?): String = when {
    state?.connecting == true -> "Connecting..."
    state?.online == true -> "Online"
    state != null && !state.lastError.isNullOrBlank() -> "Unavailable"
    else -> "Offline"
}

@Composable
private fun SavedDevicesSection(
    state: DevicesHomeUiState,
    onAddDevice: () -> Unit,
    onOpenRemote: (Long) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectRoom: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onRequestDelete: (PairedDevice) -> Unit,
    onToggleFavorite: (PairedDevice) -> Unit,
    onRequestRename: (PairedDevice) -> Unit,
    onDuplicate: (PairedDevice) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(Layout.space12)) {
        Text(
            text = stringResource(R.string.devices_saved_heading),
            style = typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )

        if (state.deleteFailed) {
            ReceiptBanner(
                title = stringResource(R.string.devices_remove),
                detail = stringResource(R.string.devices_delete_failed),
                isPositive = false,
            )
        }

        if (state.allDevices.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outline),
            ) {
                Column(
                    modifier = Modifier.padding(Layout.space16),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    Text(
                        text = stringResource(R.string.devices_empty_saved),
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.devices_empty_saved_help),
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                label = { Text(stringResource(R.string.devices_search_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.rooms.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    FilterChip(
                        selected = state.selectedRoom == null,
                        onClick = { onSelectRoom(null) },
                        label = { Text(stringResource(R.string.devices_filter_all)) },
                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                    )
                    state.rooms.forEach { room ->
                        FilterChip(
                            selected = state.selectedRoom == room,
                            onClick = { onSelectRoom(room) },
                            label = { Text(room) },
                            modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                        )
                    }
                }
            }

            if (state.filteredDevices.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space16),
                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        Text(stringResource(R.string.devices_no_search_match), style = typography.bodyMedium)
                        OutlinedButton(
                            onClick = onClearFilters,
                            modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                        ) {
                            Text(stringResource(R.string.devices_clear_filter))
                        }
                    }
                }
            } else {
                state.filteredDevices.chunked(2).forEach { rowDevices ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        rowDevices.forEach { device ->
                            SavedDeviceCard(
                                device = device,
                                modifier = Modifier.weight(1f),
                                onOpen = { onOpenRemote(device.id) },
                                onDelete = { onRequestDelete(device) },
                                onToggleFavorite = { onToggleFavorite(device) },
                                onRename = { onRequestRename(device) },
                                onDuplicate = { onDuplicate(device) },
                            )
                        }
                        if (rowDevices.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Button(
            onClick = onAddDevice,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Layout.minTouch),
        ) {
            Text(stringResource(R.string.devices_add_tv))
        }
    }
}

@Composable
private fun SavedDeviceCard(
    device: PairedDevice,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        onClick = onOpen,
        modifier = modifier.heightIn(min = 112.dp),
        shape = MaterialTheme.shapes.medium,
        color = colors.secondaryContainer.copy(alpha = 0.72f),
        contentColor = colors.onSecondaryContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space12),
            verticalArrangement = Arrangement.spacedBy(Layout.space8),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategorySketch(
                    category = device.category,
                    modifier = Modifier.size(36.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                    ) {
                        Icon(
                            imageVector = if (device.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                            contentDescription = stringResource(R.string.devices_favorite_toggle),
                            tint = if (device.isFavorite) Color(0xFFD99A1E) else colors.onSecondaryContainer.copy(alpha = 0.65f),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = stringResource(R.string.devices_more_actions),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.devices_open_remote)) },
                                onClick = {
                                    menuExpanded = false
                                    onOpen()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.devices_rename)) },
                                onClick = {
                                    menuExpanded = false
                                    onRename()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.devices_duplicate)) },
                                onClick = {
                                    menuExpanded = false
                                    onDuplicate()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (device.isFavorite) R.string.devices_favorite_on else R.string.devices_favorite_off,
                                        ),
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleFavorite()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.devices_remove), color = colors.error) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
            Text(
                text = device.name,
                style = typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${device.brand} · ${device.room}",
                style = typography.bodySmall,
                color = colors.onSecondaryContainer.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = device.category.labelEn,
                style = typography.labelSmall,
                color = colors.onSecondaryContainer.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun InfraredHardwarePanel(
    capabilities: IrCapabilities?,
    previousWorkPending: Boolean,
    inlineSketch: Boolean,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val ready = capabilities as? IrCapabilities.Ready
    val checking = capabilities == null
    val title = when (capabilities) {
        null -> R.string.ir_checking
        IrCapabilities.NoEmitter -> R.string.ir_absent
        is IrCapabilities.Ready -> R.string.ir_ready
        is IrCapabilities.Unavailable -> if (capabilities.reason == IrCapabilityFailure.TIMED_OUT) {
            R.string.ir_timeout
        } else {
            R.string.ir_error
        }
    }
    val detail = when (capabilities) {
        null -> R.string.ir_checking_help
        IrCapabilities.NoEmitter -> R.string.ir_absent_help
        is IrCapabilities.Ready -> R.string.ir_ranges
        is IrCapabilities.Unavailable -> capabilities.reason.descriptionId
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceVariant,
        contentColor = colors.onSurfaceVariant,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space10),
        ) {
            if (!inlineSketch) RemoteSketch(modifier = Modifier.size(60.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space12)) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    Text(stringResource(R.string.ir_hardware), style = typography.titleSmall)
                    Text(
                        text = stringResource(title),
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                        Text(stringResource(detail), style = typography.bodySmall)
                        ready?.carrierRanges?.forEach { range ->
                            val label = if (range.minHz == range.maxHz) {
                                stringResource(R.string.ir_single_frequency, range.minHz)
                            } else {
                                stringResource(R.string.ir_range, range.minHz, range.maxHz)
                            }
                            Text(label, style = typography.bodySmall, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (inlineSketch) RemoteSketch(modifier = Modifier.size(60.dp))
            }
            if (checking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (previousWorkPending) Text(stringResource(R.string.previous_check_pending), style = typography.bodyMedium)
            val buttonLabel = when {
                checking -> R.string.refreshing
                previousWorkPending -> R.string.refresh_wait
                else -> R.string.refresh
            }
            OutlinedButton(
                onClick = onRefresh,
                enabled = !checking && !previousWorkPending,
                border = BorderStroke(1.dp, colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.surface,
                    contentColor = colors.onSurface,
                ),
                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
            ) {
                Text(stringResource(buttonLabel))
            }
        }
    }
}

@get:StringRes
private val IrCapabilityFailure.descriptionId: Int
    get() = when (this) {
        IrCapabilityFailure.SERVICE_UNAVAILABLE -> R.string.ir_error_service
        IrCapabilityFailure.CARRIER_RANGES_UNAVAILABLE -> R.string.ir_error_ranges
        IrCapabilityFailure.ACCESS_DENIED -> R.string.ir_error_access
        IrCapabilityFailure.PLATFORM_ERROR -> R.string.ir_error_platform
        IrCapabilityFailure.TIMED_OUT -> R.string.ir_timeout_detail
    }

@Composable
private fun LocalBridgePanel(status: NativeBridgeStatus?) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val detail = when (status) {
        null -> stringResource(R.string.engine_checking)
        is NativeBridgeStatus.Ready -> stringResource(R.string.engine_ready, status.abiVersion)
        NativeBridgeStatus.LibraryUnavailable -> stringResource(R.string.engine_library_error)
        NativeBridgeStatus.SymbolUnavailable -> stringResource(R.string.engine_symbol_error)
        is NativeBridgeStatus.IncompatibleAbi -> stringResource(R.string.engine_abi_error, status.actualVersion)
        NativeBridgeStatus.AccessDenied -> stringResource(R.string.engine_access_error)
        NativeBridgeStatus.CheckTimedOut -> stringResource(R.string.engine_timeout)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space4),
        ) {
            Text(stringResource(R.string.engine_heading), style = typography.titleSmall)
            Text(detail, style = typography.bodyMedium)
        }
    }
}

@Preview
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DevicesHomePopulatedPreview() {
    RemotePlusTheme {
        DevicesHomeScreen(
            state = DevicesHomeUiState(
                hardwareStatus = HardwareStatusState.Result(
                    infrared = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000))),
                    nativeBridge = NativeBridgeStatus.Ready(1),
                ),
                allDevices = listOf(
                    PairedDevice(
                        id = 1L,
                        pairingId = "p1",
                        profileId = "tv-sanyo-ds32224",
                        brand = "Sanyo",
                        model = "DS32224",
                        name = "Bedroom TV",
                        room = "Bedroom",
                        createdAtEpochMs = 1L,
                    ),
                ),
                filteredDevices = listOf(
                    PairedDevice(
                        id = 1L,
                        pairingId = "p1",
                        profileId = "tv-sanyo-ds32224",
                        brand = "Sanyo",
                        model = "DS32224",
                        name = "Bedroom TV",
                        room = "Bedroom",
                        createdAtEpochMs = 1L,
                    ),
                ),
                rooms = listOf("Bedroom"),
            ),
            onRefreshHardware = {},
            onAddDevice = {},
            onOpenRemote = {},
            onSearchQueryChange = {},
            onSelectRoom = {},
            onClearFilters = {},
            onRequestDelete = {},
            onCancelDelete = {},
            onConfirmDelete = {},
        )
    }
}
