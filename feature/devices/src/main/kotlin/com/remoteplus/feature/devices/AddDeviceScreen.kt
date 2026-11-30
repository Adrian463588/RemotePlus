package com.remoteplus.feature.devices

import android.Manifest
import android.content.res.Configuration
import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.CategorySketch
import com.remoteplus.core.designsystem.PermissionUiState
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.designsystem.SectionHeader
import com.remoteplus.core.designsystem.SegmentedToggle
import com.remoteplus.core.designsystem.hasCameraHardware
import com.remoteplus.core.designsystem.isBluetoothEnabled
import com.remoteplus.core.designsystem.isBluetoothHardwareAvailable
import com.remoteplus.core.designsystem.rememberMultiPermissionController
import com.remoteplus.core.designsystem.rememberPermissionController
import com.remoteplus.core.designsystem.rememberSafeLauncher
import com.remoteplus.core.designsystem.requiredBluetoothDiscoveryPermissions
import com.remoteplus.core.designsystem.requiredWifiDiscoveryPermissions
import com.remoteplus.core.iot.catalog.IotCatalogProfile
import com.remoteplus.core.iot.catalog.IotCategorySummary
import com.remoteplus.core.iot.catalog.IotManufacturerSummary
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.DiscoveredLanDevice
import com.remoteplus.core.model.TransportType
import com.remoteplus.core.model.TvCatalogEntry
import com.remoteplus.core.model.TuyaDpsProfile
import com.remoteplus.core.model.TuyaProtocolVersion
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.NativeAcCatalogEntry
import kotlinx.coroutines.launch

@Composable
fun AddDeviceRoute(
    viewModel: AddDeviceViewModel,
    onBack: () -> Unit,
    onProfileReady: (String) -> Unit,
    onOpenManualIrLab: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pickerError by remember { mutableStateOf<String?>(null) }
    val launchJsonPicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocument(),
        onLaunchError = { pickerError = it },
    ) { uri ->
        if (uri == null) return@rememberSafeLauncher
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrElse { err ->
            pickerError = err.message ?: "Unable to read selected JSON file."
            null
        }
        if (raw != null) {
            pickerError = null
            viewModel.importCredentialsJson(raw)
        }
    }
    val launchIrFilePicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocument(),
        onLaunchError = { pickerError = it },
    ) { uri ->
        if (uri == null) return@rememberSafeLauncher
        runCatching {
            val fileName = queryDocumentName(context, uri) ?: "imported.ir"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to open IR file.")
            pickerError = null
            viewModel.importCustomIrBytes(fileName, bytes)
        }.onFailure { err ->
            pickerError = err.message ?: "Unable to read IR file."
        }
    }
    val launchIotFilePicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocument(),
        onLaunchError = { pickerError = it },
    ) { uri ->
        if (uri == null) return@rememberSafeLauncher
        runCatching {
            val fileName = queryDocumentName(context, uri) ?: "device.yaml"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to open IoT template.")
            pickerError = null
            viewModel.importCustomIotBytes(fileName, bytes)
        }.onFailure { err ->
            pickerError = err.message ?: "Unable to read IoT template."
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.readyProfile.collect { profileId ->
            onProfileReady(profileId)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.smartDeviceSaved.collect {
            onBack()
        }
    }
    AddDeviceScreen(
        state = if (pickerError != null) {
            state.copy(smartStatusBanner = pickerError, isSmartStatusPositive = false)
        } else {
            state
        },
        onBack = onBack,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onIrBrandQueryChange = viewModel::onIrBrandQueryChange,
        onSelectProfile = viewModel::selectProfile,
        onLoadMoreIr = viewModel::loadMoreIrProfiles,
        onImportCustomIr = {
            pickerError = null
            launchIrFilePicker(arrayOf("*/*"))
        },
        onDismissError = viewModel::dismissError,
        onSelectCategory = viewModel::onSelectCategory,
        onSelectBrand = viewModel::onSelectBrand,
        onSelectAcProfile = viewModel::selectAcProfile,
        onOpenManualIrLab = onOpenManualIrLab,
        onSelectMode = viewModel::setMode,
        onStartLanScan = viewModel::startLanDiscovery,
        onPickDiscovered = viewModel::configureDiscoveredDevice,
        onSelectIotCategory = viewModel::selectIotCategory,
        onIotBrandQueryChange = viewModel::onIotBrandQueryChange,
        onSelectIotManufacturer = viewModel::selectIotManufacturer,
        onIotSearchChange = viewModel::onIotSearchQueryChange,
        onLoadMoreIot = viewModel::loadMoreIotProfiles,
        onSelectIotProfile = viewModel::selectIotCatalogProfile,
        onImportCustomIot = {
            pickerError = null
            launchIotFilePicker(arrayOf("*/*"))
        },
        onUpdateManualDraft = viewModel::updateManualDraft,
        onSaveManualSmart = viewModel::saveManualSmartDevice,
        onApplyQrPayload = viewModel::applyQrPayload,
        onPickImportJson = {
            pickerError = null
            launchJsonPicker(arrayOf("application/json", "text/*", "application/octet-stream"))
        },
        onDismissBanner = {
            pickerError = null
            viewModel.dismissBanner()
        },
    )
}

private fun queryDocumentName(context: android.content.Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddDeviceScreen(
    state: AddDeviceUiState,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onDismissError: () -> Unit,
    onSelectCategory: (DeviceCategory?) -> Unit = {},
    onSelectBrand: (String?) -> Unit = {},
    onIrBrandQueryChange: (String) -> Unit = {},
    onLoadMoreIr: () -> Unit = {},
    onImportCustomIr: () -> Unit = {},
    onSelectAcProfile: (String) -> Unit = {},
    onOpenManualIrLab: () -> Unit = {},
    onSelectMode: (AddDeviceMode) -> Unit = {},
    onStartLanScan: () -> Unit = {},
    onPickDiscovered: (DiscoveredLanDevice) -> Unit = {},
    onSelectIotCategory: (String?) -> Unit = {},
    onIotBrandQueryChange: (String) -> Unit = {},
    onSelectIotManufacturer: (String?) -> Unit = {},
    onIotSearchChange: (String) -> Unit = {},
    onLoadMoreIot: () -> Unit = {},
    onSelectIotProfile: (String) -> Unit = {},
    onImportCustomIot: () -> Unit = {},
    onUpdateManualDraft: ((ManualIoTDraft) -> ManualIoTDraft) -> Unit = {},
    onSaveManualSmart: (Boolean) -> Unit = {},
    onApplyQrPayload: (String) -> Unit = {},
    onPickImportJson: () -> Unit = {},
    onDismissBanner: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var cameraScannerActive by remember { mutableStateOf(false) }
    var qrCameraError by remember { mutableStateOf<String?>(null) }
    var qrPayloadDraft by remember { mutableStateOf("") }
    var wifiPermNotice by remember { mutableStateOf<String?>(null) }
    var isScanningBle by remember { mutableStateOf(false) }
    var bleStatusBanner by remember { mutableStateOf<String?>(null) }
    var bleDevices by remember { mutableStateOf<List<DiscoveredBleDevice>>(emptyList()) }

    val cameraController = rememberPermissionController(
        permission = Manifest.permission.CAMERA,
        hardwareAvailable = context.hasCameraHardware(),
        onGranted = {
            qrCameraError = null
            cameraScannerActive = true
        },
        onDenied = { permState ->
            cameraScannerActive = false
            qrCameraError = when (permState) {
                PermissionUiState.HARDWARE_UNAVAILABLE -> "Camera hardware unavailable on this device."
                PermissionUiState.PERMANENTLY_DENIED -> "Camera permission permanently denied. Open App Settings or enter QR payload below."
                else -> "Camera permission denied. Allow Camera access to scan QR codes or paste manually below."
            }
        },
        onLaunchError = { err ->
            cameraScannerActive = false
            qrCameraError = err
        },
    )

    val wifiController = rememberMultiPermissionController(
        permissions = requiredWifiDiscoveryPermissions(),
        onGranted = {
            wifiPermNotice = null
            onStartLanScan()
        },
        onDenied = { permState ->
            wifiPermNotice = when (permState) {
                PermissionUiState.PERMANENTLY_DENIED -> "Nearby Wi-Fi permission permanently denied. Open App Settings or run mDNS/UDP fallback."
                else -> "Nearby Wi-Fi permission denied. You can retry or run mDNS/UDP local scan fallback."
            }
        },
        onLaunchError = { wifiPermNotice = it },
    )

    fun startBleDiscoveryScan() {
        if (isScanningBle) return
        if (!context.isBluetoothEnabled()) {
            bleStatusBanner = "Turn on Bluetooth in Quick Settings or Android Settings before scanning nearby BLE devices."
            return
        }
        isScanningBle = true
        bleStatusBanner = null
        scope.launch {
            val result = scanNearbyBleDevices(context)
            isScanningBle = false
            result.onSuccess { list ->
                bleDevices = list
                bleStatusBanner = if (list.isEmpty()) {
                    "No nearby BLE beacons found in 4s window."
                } else {
                    "Found ${list.size} BLE peripheral(s). BLE devices require local bridge support or manual LAN provisioning."
                }
            }.onFailure { err ->
                bleStatusBanner = err.message ?: "Bluetooth scan failed."
            }
        }
    }

    val bleController = rememberMultiPermissionController(
        permissions = requiredBluetoothDiscoveryPermissions(),
        hardwareAvailable = context.isBluetoothHardwareAvailable(),
        onGranted = { startBleDiscoveryScan() },
        onDenied = { permState ->
            bleStatusBanner = when (permState) {
                PermissionUiState.HARDWARE_UNAVAILABLE -> "Bluetooth Low Energy hardware unavailable on this device."
                PermissionUiState.PERMANENTLY_DENIED -> "Bluetooth permission permanently denied. Open App Settings to enable discovery."
                else -> "Bluetooth permission denied. Allow Nearby Devices / Location permission to scan BLE beacons."
            }
        },
        onLaunchError = { bleStatusBanner = it },
    )

    Scaffold(contentWindowInsets = WindowInsets.systemBars) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val gridColumns = if (maxWidth >= Layout.maxContentWidth) 3 else 2
            val isInfraredTab = state.mode == AddDeviceMode.INFRARED
            val contentScrollState = rememberScrollState()
            LaunchedEffect(state.mode) {
                contentScrollState.scrollTo(0)
            }
            Column(
                modifier = Modifier
                    .widthIn(max = Layout.maxContentWidth)
                    .fillMaxSize(),
            ) {
                RemoteTopBar(
                    title = stringResource(R.string.add_title),
                    onBack = onBack,
                    backContentDescription = stringResource(R.string.add_back),
                    modifier = Modifier.padding(
                        start = Layout.screenPadding,
                        end = Layout.screenPadding,
                        top = Layout.space8,
                        bottom = Layout.space4,
                    ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Layout.screenPadding, vertical = Layout.space4),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    SegmentedToggle(
                        options = listOf(AddDeviceMode.INFRARED.labelEn, AddDeviceMode.LAN_DISCOVERY.labelEn),
                        selectedIndex = if (isInfraredTab) 0 else 1,
                        onSelect = { idx ->
                            onSelectMode(if (idx == 0) AddDeviceMode.INFRARED else AddDeviceMode.LAN_DISCOVERY)
                        },
                    )
                    if (!isInfraredTab) {
                        val smartModes = listOf(
                            AddDeviceMode.LAN_DISCOVERY,
                            AddDeviceMode.SCAN_QR,
                            AddDeviceMode.MANUAL_IOT,
                            AddDeviceMode.IMPORT_KEYS,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                        ) {
                            smartModes.forEach { m ->
                                FilterChip(
                                    selected = state.mode == m,
                                    onClick = { onSelectMode(m) },
                                    label = { Text(m.labelEn) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(contentScrollState)
                        .padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                ) {

                state.smartStatusBanner?.let { banner ->
                    ReceiptBanner(
                        title = "Smart Home Setup",
                        detail = banner,
                        isPositive = state.isSmartStatusPositive,
                    )
                    TextButton(
                        onClick = onDismissBanner,
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Dismiss")
                    }
                }

                when (state.mode) {
                    AddDeviceMode.INFRARED -> {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            label = { Text(stringResource(R.string.add_search_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        state.error?.let { error ->
                            val detailRes = when (error) {
                                CatalogLoadError.VALIDATION_FAILED -> R.string.add_error_validation
                                CatalogLoadError.BRIDGE_UNAVAILABLE -> R.string.add_error_bridge
                                CatalogLoadError.NOT_FOUND -> R.string.add_error_not_found
                                CatalogLoadError.TIMED_OUT -> R.string.add_error_timeout
                            }
                            ReceiptBanner(
                                title = stringResource(R.string.add_title),
                                detail = stringResource(detailRes),
                                isPositive = false,
                            )
                            TextButton(
                                onClick = onDismissError,
                                modifier = Modifier.heightIn(min = Layout.minTouch),
                            ) {
                                Text(stringResource(R.string.devices_remove_cancel))
                            }
                        }

                        val showCategoryGrid =
                            state.showCategoryFilters && state.searchQuery.isBlank() && state.selectedCategory == null

                        if (showCategoryGrid) {
                            SectionHeader(title = stringResource(R.string.add_categories_heading))
                            DeviceCategory.entries.filter { it.supportsIrCatalog }.chunked(gridColumns).forEach { rowCats ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                ) {
                                    rowCats.forEach { category ->
                                        Surface(
                                            onClick = {
                                                if (category == DeviceCategory.CUSTOM) {
                                                    onOpenManualIrLab()
                                                } else {
                                                    onSelectCategory(category)
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 88.dp),
                                            shape = MaterialTheme.shapes.medium,
                                            color = colors.surface,
                                            border = BorderStroke(1.dp, colors.outlineVariant),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(Layout.space12),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                            ) {
                                                CategorySketch(
                                                    category = category,
                                                    modifier = Modifier.size(40.dp),
                                                )
                                                Text(
                                                    text = category.labelEn,
                                                    style = typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    repeat(gridColumns - rowCats.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            if (state.showCategoryFilters && state.selectedCategory != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = { onSelectCategory(null) },
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    ) {
                                        Text("← ${stringResource(R.string.add_change_category)}")
                                    }
                                    Text(
                                        text = state.selectedCategory.labelEn,
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (state.brands.isNotEmpty() || state.irBrandQuery.isNotBlank()) {
                                    OutlinedTextField(
                                        value = state.irBrandQuery,
                                        onValueChange = onIrBrandQueryChange,
                                        singleLine = true,
                                        label = { Text("Filter brands (${state.brands.size} shown)") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                    ) {
                                        FilterChip(
                                            selected = state.selectedBrand == null,
                                            onClick = { onSelectBrand(null) },
                                            label = { Text(stringResource(R.string.add_all_brands)) },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
                                        state.brands
                                            .sortedByDescending { it.profileCount }
                                            .take(40)
                                            .forEach { summary ->
                                                FilterChip(
                                                    selected = state.selectedBrand.equals(summary.brand, ignoreCase = true),
                                                    onClick = { onSelectBrand(summary.brand) },
                                                    label = { Text("${summary.brand} (${summary.profileCount})") },
                                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                                )
                                            }
                                    }
                                }
                            } else if (!state.showCategoryFilters) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = colors.primaryContainer,
                                    contentColor = colors.onPrimaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.add_category_tv),
                                        style = typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                                    )
                                }
                            }

                            if (state.entries.isEmpty() && state.acEntries.isEmpty()) {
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
                                            text = stringResource(R.string.add_empty_title),
                                            style = typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = stringResource(R.string.add_empty_body),
                                            style = typography.bodyMedium,
                                            color = colors.onSurfaceVariant,
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                onSearchQueryChange("")
                                                onSelectBrand(null)
                                            },
                                            modifier = Modifier.heightIn(min = Layout.minTouch),
                                        ) {
                                            Text(stringResource(R.string.add_clear_search))
                                        }
                                    }
                                }
                            } else {
                                state.acEntries.forEach { acEntry ->
                                    AcCatalogCard(
                                        entry = acEntry,
                                        enabled = state.loadingProfileId == null,
                                        onClick = { onSelectAcProfile(acEntry.id) },
                                    )
                                }
                                state.entries.forEach { entry ->
                                    CatalogProfileCard(
                                        entry = entry,
                                        isLoading = state.loadingProfileId == entry.id,
                                        enabled = state.loadingProfileId == null,
                                        onClick = { onSelectProfile(entry.id) },
                                    )
                                }
                                if (state.irHasMore) {
                                    OutlinedButton(
                                        onClick = onLoadMoreIr,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                                    ) {
                                        Text("Load More Profiles (${state.entries.size} / ${state.irTotalCount})")
                                    }
                                }
                            }
                        }

                        if (state.showCategoryFilters) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = colors.tertiaryContainer,
                                contentColor = colors.onTertiaryContainer,
                            ) {
                                Column(
                                    modifier = Modifier.padding(Layout.space16),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                ) {
                                    Text(
                                        text = stringResource(R.string.add_manual_lab_title),
                                        style = typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = stringResource(R.string.add_manual_lab_body),
                                        style = typography.bodyMedium,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                    ) {
                                        Button(
                                            onClick = onOpenManualIrLab,
                                            modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                        ) {
                                            Text(stringResource(R.string.add_manual_lab_cta))
                                        }
                                        OutlinedButton(
                                            onClick = onImportCustomIr,
                                            modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                        ) {
                                            Text("Import .ir / .json / .zip")
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.add_footnote),
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }

                    AddDeviceMode.LAN_DISCOVERY -> {
                        Text(
                            text = "Local Wi-Fi & Bluetooth Discovery (No Cloud)",
                            style = typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Scans local subnet via Tuya UDP (6666/6667), mDNS/NSD, and SSDP. Public internet routing is blocked.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        wifiPermNotice?.let { notice ->
                            ReceiptBanner(title = "Wi-Fi Discovery Permission", detail = notice, isPositive = false)
                        }
                        if (wifiController.state == PermissionUiState.PERMANENTLY_DENIED) {
                            OutlinedButton(
                                onClick = wifiController.openSettings,
                                modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                            ) {
                                Text("Open App Settings")
                            }
                        }
                        if (state.isScanningLan) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Button(
                            onClick = {
                                wifiPermNotice = null
                                if (wifiController.state == PermissionUiState.GRANTED || wifiController.state == PermissionUiState.DENIED) {
                                    if (wifiController.state == PermissionUiState.GRANTED) onStartLanScan() else wifiController.request()
                                } else if (wifiController.state == PermissionUiState.PERMANENTLY_DENIED) {
                                    onStartLanScan()
                                } else {
                                    wifiController.request()
                                }
                            },
                            enabled = !state.isScanningLan,
                            modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                        ) {
                            Text(if (state.isScanningLan) "Scanning local Wi-Fi…" else "Scan Local Network")
                        }
                        if (state.discoveredDevices.isEmpty() && !state.isScanningLan) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.outline),
                            ) {
                                Text(
                                    text = "No local devices discovered yet. Ensure phone is on the same Wi-Fi LAN or use Manual IP & Key.",
                                    style = typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(Layout.space16),
                                )
                            }
                        } else {
                            state.discoveredDevices.forEach { dev ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.outline),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(Layout.space16),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dev.name, style = typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "${dev.ipAddress}:${dev.port} · ${dev.transportType.label} (${dev.protocolVersion})",
                                                style = typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                        Button(
                                            onClick = { onPickDiscovered(dev) },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text("Configure")
                                        }
                                    }
                                }
                            }
                        }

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
                                Text("Bluetooth (BLE) Discovery", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                                bleStatusBanner?.let { msg ->
                                    Text(msg, style = typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                                if (isScanningBle) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                ) {
                                    OutlinedButton(
                                        onClick = { bleController.request() },
                                        enabled = !isScanningBle && bleController.state != PermissionUiState.HARDWARE_UNAVAILABLE,
                                        modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                    ) {
                                        Text(
                                            when {
                                                bleController.state == PermissionUiState.HARDWARE_UNAVAILABLE -> "Bluetooth Unavailable"
                                                isScanningBle -> "Scanning BLE…"
                                                else -> "Bluetooth Discovery"
                                            },
                                        )
                                    }
                                    if (bleController.state == PermissionUiState.PERMANENTLY_DENIED) {
                                        OutlinedButton(
                                            onClick = bleController.openSettings,
                                            modifier = Modifier.heightIn(min = Layout.minTouch),
                                        ) {
                                            Text("Settings")
                                        }
                                    }
                                }
                                bleDevices.take(5).forEach { ble ->
                                    Text(
                                        text = "${ble.name} · ${ble.address} (${ble.rssi} dBm)",
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Column(
                                modifier = Modifier.padding(Layout.space16),
                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                            ) {
                                Text("Ecosystem Compatibility Disclosure", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "• Supported locally: Tuya LAN (v3.1–v3.5), Shelly Gen1/Gen2 RPC, Tasmota & OpenBeken HTTP, ESPHome REST, Kasa TCP, Sonoff DIY, Xiaomi MIoT (32-char token), Local MQTT / Zigbee2MQTT, Home Assistant LAN.\n• External bridges required: Tapo KLAP (use local bridge/HA), Cloud-only Tuya, uncommissioned Matter/Thread fabrics.",
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }

                        IotCatalogBrowserCard(
                            state = state,
                            onSelectIotCategory = onSelectIotCategory,
                            onIotBrandQueryChange = onIotBrandQueryChange,
                            onSelectIotManufacturer = onSelectIotManufacturer,
                            onIotSearchChange = onIotSearchChange,
                            onLoadMoreIot = onLoadMoreIot,
                            onSelectIotProfile = onSelectIotProfile,
                            onImportCustomIot = onImportCustomIot,
                        )
                        PairingGuideCard(transportType = TransportType.TUYA_LAN)
                    }

                    AddDeviceMode.SCAN_QR -> {
                        Text("Offline QR Device Provisioning", style = typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Scan a local provisioning QR (remoteplus://pair?... or local JSON) using ZXing offline, or paste the QR payload directly below. Camera permission is requested strictly when you start scanning.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        qrCameraError?.let { err ->
                            ReceiptBanner(title = "Camera Scanner", detail = err, isPositive = false)
                        }
                        val hasCamera = cameraController.state == PermissionUiState.GRANTED
                        if (hasCamera && cameraScannerActive) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, colors.outline),
                            ) {
                                OfflineQrCameraView(
                                    onQrDetected = { raw ->
                                        cameraScannerActive = false
                                        qrPayloadDraft = raw
                                        onApplyQrPayload(raw)
                                    },
                                    onError = { msg ->
                                        cameraScannerActive = false
                                        qrCameraError = msg
                                    },
                                    onLifecyclePaused = { cameraScannerActive = false },
                                )
                            }
                            OutlinedButton(
                                onClick = { cameraScannerActive = false },
                                modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                            ) {
                                Text("Pause Camera Scanner")
                            }
                        } else {
                            Button(
                                onClick = {
                                    qrCameraError = null
                                    if (hasCamera) {
                                        cameraScannerActive = true
                                    } else {
                                        cameraController.request()
                                    }
                                },
                                enabled = cameraController.state != PermissionUiState.HARDWARE_UNAVAILABLE,
                                modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                            ) {
                                Text(
                                    when (cameraController.state) {
                                        PermissionUiState.HARDWARE_UNAVAILABLE -> "Camera Hardware Unavailable"
                                        PermissionUiState.GRANTED -> "Start Camera QR Scanner"
                                        PermissionUiState.DENIED -> "Retry Camera Permission"
                                        else -> "Enable Camera Scanner"
                                    },
                                )
                            }
                            if (cameraController.state == PermissionUiState.PERMANENTLY_DENIED) {
                                OutlinedButton(
                                    onClick = cameraController.openSettings,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                                ) {
                                    Text("Open App Settings")
                                }
                            }
                        }
                        OutlinedTextField(
                            value = qrPayloadDraft,
                            onValueChange = { qrPayloadDraft = it },
                            label = { Text("Paste / Enter QR Payload (remoteplus://pair?... or JSON)") },
                            minLines = 2,
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                onApplyQrPayload(qrPayloadDraft)
                            },
                            enabled = qrPayloadDraft.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                        ) {
                            Text("Parse QR Payload")
                        }
                    }

                    AddDeviceMode.MANUAL_IOT -> {
                        val d = state.manualDraft
                        Text("Manual Smart Device Setup", style = typography.titleLarge, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = d.name,
                            onValueChange = { v -> onUpdateManualDraft { it.copy(name = v) } },
                            label = { Text("Device Name (e.g. Pompa Air)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = d.room,
                            onValueChange = { v -> onUpdateManualDraft { it.copy(room = v) } },
                            label = { Text("Room") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (d.catalogProfileKey.isNotBlank()) {
                            ReceiptBanner(
                                title = "Selected Schema Profile",
                                detail = "${d.vendorSlug} · ${d.protocolFamily} (${d.catalogProfileKey})",
                                isPositive = true,
                            )
                        }
                        Text("Category", style = typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            listOf(
                                DeviceCategory.SMART_PLUG,
                                DeviceCategory.SMART_PUMP,
                                DeviceCategory.SMART_BULB,
                                DeviceCategory.SMART_SWITCH,
                                DeviceCategory.SMART_STRIP,
                                DeviceCategory.SMART_CURTAIN,
                                DeviceCategory.SMART_THERMOSTAT,
                                DeviceCategory.ROBOT_VACUUM,
                                DeviceCategory.SMART_DOOR_LOCK,
                                DeviceCategory.SMART_GARAGE_DOOR,
                                DeviceCategory.LIGHTING,
                                DeviceCategory.SENSOR_TEMP,
                                DeviceCategory.SENSOR_MULTI,
                                DeviceCategory.IOT_GATEWAY,
                            ).forEach { cat ->
                                FilterChip(
                                    selected = d.category == cat,
                                    onClick = {
                                        onUpdateManualDraft {
                                            val defaultProfile = when (cat) {
                                                DeviceCategory.SMART_BULB, DeviceCategory.LIGHTING -> TuyaDpsProfile.TUYA_BULB_RGBCW
                                                DeviceCategory.SMART_PUMP -> TuyaDpsProfile.TUYA_PUMP_PLUG
                                                DeviceCategory.SMART_STRIP -> TuyaDpsProfile.TUYA_POWER_STRIP
                                                DeviceCategory.SMART_CURTAIN -> TuyaDpsProfile.TUYA_CURTAIN
                                                DeviceCategory.SENSOR_TEMP, DeviceCategory.SENSOR_MULTI -> TuyaDpsProfile.TUYA_SENSOR_ENV
                                                DeviceCategory.IOT_GATEWAY -> TuyaDpsProfile.MQTT_SWITCH_OR_PLUG
                                                else -> TuyaDpsProfile.TUYA_PLUG_METERING_V2
                                            }
                                            it.copy(
                                                category = cat,
                                                dpsProfile = defaultProfile,
                                                isHighRiskLoad = cat.isHighRisk,
                                                requiresHighRiskConfirm = cat.isHighRisk,
                                            )
                                        }
                                    },
                                    label = { Text(cat.labelEn) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }
                        Text("Protocol / Transport", style = typography.labelLarge)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                        ) {
                            listOf(
                                TransportType.TUYA_LAN,
                                TransportType.SHELLY_HTTP_RPC,
                                TransportType.TASMOTA_HTTP,
                                TransportType.ESPHOME_REST,
                                TransportType.KASA_TCP,
                                TransportType.SONOFF_DIY,
                                TransportType.XIAOMI_MIIO,
                                TransportType.MQTT,
                                TransportType.HOME_ASSISTANT,
                                TransportType.MATTER,
                            ).forEach { tp ->
                                FilterChip(
                                    selected = d.transportType == tp,
                                    onClick = {
                                        val defPort = AddDeviceViewModel.defaultPortForTransport(tp).toString()
                                        onUpdateManualDraft { it.copy(transportType = tp, port = defPort) }
                                    },
                                    label = { Text(tp.label) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }
                        PairingGuideCard(transportType = d.transportType)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            OutlinedTextField(
                                value = d.ipAddress,
                                onValueChange = { v -> onUpdateManualDraft { it.copy(ipAddress = v) } },
                                label = { Text("LAN IP (e.g. 192.168.1.50)") },
                                singleLine = true,
                                modifier = Modifier.weight(2f),
                            )
                            OutlinedTextField(
                                value = d.port,
                                onValueChange = { v -> onUpdateManualDraft { it.copy(port = v.filter { c -> c.isDigit() }) } },
                                label = { Text("Port") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = d.externalId,
                            onValueChange = { v -> onUpdateManualDraft { it.copy(externalId = v) } },
                            label = { Text("Device ID / Entity ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (d.transportType == TransportType.TUYA_LAN) {
                            Text("Tuya Protocol Version", style = typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                TuyaProtocolVersion.entries.forEach { ver ->
                                    FilterChip(
                                        selected = d.protocolVersion == ver,
                                        onClick = { onUpdateManualDraft { it.copy(protocolVersion = ver) } },
                                        label = { Text(ver.wireTag) },
                                    )
                                }
                            }
                            Text("DPS Profile", style = typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                                listOf(
                                    TuyaDpsProfile.TUYA_PLUG_METERING_V1,
                                    TuyaDpsProfile.TUYA_PLUG_METERING_V2,
                                    TuyaDpsProfile.TUYA_PUMP_PLUG,
                                    TuyaDpsProfile.TUYA_POWER_STRIP,
                                    TuyaDpsProfile.TUYA_PLUG_BASIC,
                                    TuyaDpsProfile.TUYA_BULB_RGBCW,
                                    TuyaDpsProfile.TUYA_CURTAIN,
                                    TuyaDpsProfile.TUYA_SENSOR_ENV,
                                    TuyaDpsProfile.TUYA_SENSOR_BINARY,
                                ).forEach { prof ->
                                    FilterChip(
                                        selected = d.dpsProfile == prof,
                                        onClick = { onUpdateManualDraft { it.copy(dpsProfile = prof) } },
                                        label = { Text(prof.label) },
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(
                                checked = d.isHighRiskLoad || d.requiresHighRiskConfirm || d.category.isHighRisk,
                                onCheckedChange = { checked ->
                                    onUpdateManualDraft { it.copy(isHighRiskLoad = checked, requiresHighRiskConfirm = checked) }
                                },
                            )
                            Text("High-risk load / lock / valve (require safety confirmation)", style = typography.bodySmall)
                        }
                        val keyLabel = when (d.transportType) {
                            TransportType.TUYA_LAN -> "Tuya 16-char Local Key (Keystore Encrypted)"
                            TransportType.XIAOMI_MIIO -> "Xiaomi MIoT 32-char Token (Keystore Encrypted)"
                            TransportType.HOME_ASSISTANT -> "Home Assistant Long-Lived Token (Keystore)"
                            TransportType.SHELLY_HTTP_RPC -> "Optional HTTP Auth (user:pass)"
                            TransportType.TASMOTA_HTTP -> "Optional Web Admin Password"
                            TransportType.MQTT -> "Optional MQTT Credentials (user:pass)"
                            else -> "Optional Token / Key (blank if local unauthenticated)"
                        }
                        OutlinedTextField(
                            value = d.secretKey,
                            onValueChange = { v -> onUpdateManualDraft { it.copy(secretKey = v) } },
                            label = { Text(keyLabel) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            Button(
                                onClick = { onSaveManualSmart(true) },
                                modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                            ) {
                                Text("Test & Save")
                            }
                            OutlinedButton(
                                onClick = { onSaveManualSmart(false) },
                                modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                            ) {
                                Text("Save Locally")
                            }
                        }
                    }

                    AddDeviceMode.IMPORT_KEYS -> {
                        Text("Import Authorized Local Credentials (SAF)", style = typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Select a local JSON file containing deviceId, localKey, ip, version, name, and category. Keys are encrypted via Android Keystore and never written in plaintext to SQLite or backups.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Button(
                            onClick = onPickImportJson,
                            modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                        ) {
                            Text("Select JSON Credential File (SAF)")
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun PairingGuideCard(transportType: TransportType) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val (title, steps) = when (transportType) {
        TransportType.TUYA_LAN -> "Tuya Wi-Fi / LAN Pairing Guide" to listOf(
            "1. Hold device button 5s for fast-blink EZ mode (or hold again for slow-blink AP mode per manual).",
            "2. Ensure device & phone share the same 2.4 GHz Wi-Fi LAN.",
            "3. Enter Local IP, Device ID, protocol (v3.1–v3.5), and 16-char Local Key (or import offline JSON).",
        )
        TransportType.MQTT -> "Local MQTT / Tasmota / ESPHome Guide" to listOf(
            "1. Open device Wi-Fi portal and enable local MQTT on port 1883.",
            "2. Point broker IP to your LAN Mosquitto/broker host and confirm topic/device ID.",
            "3. Enter optional broker username/password (stored encrypted in Android Keystore).",
        )
        TransportType.LAN_HTTP, TransportType.HOME_ASSISTANT -> "Home Assistant Local LAN Guide" to listOf(
            "1. Open Home Assistant Profile -> Long-Lived Access Tokens and generate a local token.",
            "2. Confirm HA LAN IP & port (default 8123) and entity ID (e.g. switch.living_plug).",
            "3. Paste token into Local Key / Token below; zero cloud URLs leave your LAN.",
        )
        else -> "Local Adapter Pairing Disclosure" to listOf(
            "1. Connect phone and local gateway to the same LAN.",
            "2. BLE mesh / uncommissioned Matter/Thread require dedicated commissioning adapters (not emulated).",
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.secondaryContainer.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space12),
            verticalArrangement = Arrangement.spacedBy(Layout.space4),
        ) {
            Text(title, style = typography.titleSmall, fontWeight = FontWeight.Bold)
            steps.forEach { step ->
                Text(step, style = typography.bodySmall, color = colors.onSurface)
            }
        }
    }
}

@Composable
private fun CatalogProfileCard(
    entry: TvCatalogEntry,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Layout.minTouch),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space4),
        ) {
            Text(
                text = "${entry.brand} · ${entry.model}",
                style = typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(
                    R.string.add_profile_meta,
                    entry.protocolLabel,
                    entry.provenance.sourceRepo.substringAfterLast('/').ifBlank { "Unified IR" },
                    entry.provenance.licenseSpdx,
                ),
                style = typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.add_profile_loading), style = typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AcCatalogCard(
    entry: NativeAcCatalogEntry,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Layout.minTouch),
        shape = MaterialTheme.shapes.medium,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space4),
        ) {
            Text(
                text = "${entry.brand} · ${entry.model}",
                style = typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "AC Full-State · ${entry.protocol.label} (${entry.protocol.minTempC}–${entry.protocol.maxTempC}°C)",
                style = typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun IotCatalogBrowserCard(
    state: AddDeviceUiState,
    onSelectIotCategory: (String?) -> Unit,
    onIotBrandQueryChange: (String) -> Unit,
    onSelectIotManufacturer: (String?) -> Unit,
    onIotSearchChange: (String) -> Unit,
    onLoadMoreIot: () -> Unit,
    onSelectIotProfile: (String) -> Unit,
    onImportCustomIot: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.25.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space10),
        ) {
            Text(
                text = "Unified Smart Home Catalog (${state.iotCategories.sumOf { it.profileCount }} Profiles)",
                style = typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Browse verified Tuya-local, Shelly, Tasmota, ESPHome, Kasa, Sonoff, Xiaomi, and Zigbee2MQTT device schemas offline, or import custom YAML/JSON templates.",
                style = typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            OutlinedTextField(
                value = state.iotSearchQuery,
                onValueChange = onIotSearchChange,
                singleLine = true,
                label = { Text("Search IoT model or vendor (e.g. Shelly Plus, MOES, Bardi)") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.iotCategories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    FilterChip(
                        selected = state.selectedIotCategory == null,
                        onClick = { onSelectIotCategory(null) },
                        label = { Text("All") },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    )
                    state.iotCategories.forEach { cat ->
                        FilterChip(
                            selected = state.selectedIotCategory == cat.categoryKey,
                            onClick = { onSelectIotCategory(cat.categoryKey) },
                            label = { Text("${cat.labelEn} (${cat.profileCount})") },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        )
                    }
                }
            }
            if (state.iotManufacturers.isNotEmpty()) {
                OutlinedTextField(
                    value = state.iotBrandQuery,
                    onValueChange = onIotBrandQueryChange,
                    singleLine = true,
                    label = { Text("Filter manufacturer (${state.iotManufacturers.size})") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    FilterChip(
                        selected = state.selectedIotManufacturer == null,
                        onClick = { onSelectIotManufacturer(null) },
                        label = { Text("All brands") },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    )
                    state.iotManufacturers.take(35).forEach { mfr ->
                        FilterChip(
                            selected = state.selectedIotManufacturer.equals(mfr.manufacturer, ignoreCase = true),
                            onClick = { onSelectIotManufacturer(mfr.manufacturer) },
                            label = { Text("${mfr.manufacturer} (${mfr.profileCount})") },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        )
                    }
                }
            }
            state.iotProfiles.forEach { prof ->
                Surface(
                    onClick = { onSelectIotProfile(prof.profileKey) },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space12),
                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                    ) {
                        Text(
                            text = "${prof.manufacturer} · ${prof.modelName}",
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${prof.transportType.label} · ${prof.dpCount} entities · ${prof.licenseSpdx}",
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (state.iotHasMore) {
                OutlinedButton(
                    onClick = onLoadMoreIot,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                ) {
                    Text("Load More IoT Profiles (${state.iotProfiles.size} / ${state.iotTotalCount})")
                }
            }
            OutlinedButton(
                onClick = onImportCustomIot,
                modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
            ) {
                Text("Import Custom tuya-local YAML / JSON / ZIP")
            }
        }
    }
}

@Preview
@Preview(name = "Dark Empty", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddDevicePreview() {
    RemotePlusTheme {
        AddDeviceScreen(
            state = AddDeviceUiState(entries = BundledTvCatalog.STARTER_ENTRIES),
            onBack = {},
            onSearchQueryChange = {},
            onSelectProfile = {},
            onDismissError = {},
        )
    }
}
