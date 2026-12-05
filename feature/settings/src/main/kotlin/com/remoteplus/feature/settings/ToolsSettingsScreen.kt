package com.remoteplus.feature.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.ai.AssistantContextBudget
import com.remoteplus.core.ai.EdgeGalleryIntegration
import com.remoteplus.core.designsystem.PermissionUiState
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.SettingsRow
import com.remoteplus.core.designsystem.SettingsSectionCard
import com.remoteplus.core.designsystem.TabularNumeralStyle
import com.remoteplus.core.designsystem.openAppSettingsSafe
import com.remoteplus.core.designsystem.openExactAlarmSettingsSafe
import com.remoteplus.core.designsystem.rememberPermissionController
import com.remoteplus.core.designsystem.rememberSafeLauncher
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.model.WorkspaceStorageMode
import com.remoteplus.core.model.WorkspaceStorageStatus
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import java.text.DateFormat
import java.util.Date

@Composable
fun ToolsSettingsRoute(
    viewModel: ToolsSettingsViewModel,
    onOpenManualIrLab: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val launchModelPicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocument(),
        onLaunchError = viewModel::reportError,
    ) { uri ->
        if (uri != null) viewModel.importModelUri(uri)
    }
    val launchWorkspacePicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onLaunchError = viewModel::reportError,
    ) { uri ->
        if (uri != null) viewModel.attachWorkspaceFolder(uri)
    }
    val launchBackupExporter = rememberSafeLauncher(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onLaunchError = viewModel::reportError,
    ) { uri ->
        if (uri != null) viewModel.exportBackupToUri(context, uri)
    }
    val launchBackupImporter = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocument(),
        onLaunchError = viewModel::reportError,
    ) { uri ->
        if (uri != null) viewModel.importBackupFromUri(context, uri)
    }
    val launchExternalModelsPicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onLaunchError = viewModel::reportError,
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.attachExternalModelsFolder(uri.toString())
        }
    }
    val notificationController = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionController(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            onGranted = { viewModel.startModelDownload() },
            onDenied = { viewModel.startModelDownload() },
        )
    } else {
        null
    }

    ToolsSettingsScreen(
        state = state,
        onOpenManualIrLab = onOpenManualIrLab,
        onPickModel = { launchModelPicker(arrayOf("*/*")) },
        onSelectLocalModel = viewModel::selectLocalModel,
        onPickExternalModelsFolder = { launchExternalModelsPicker(null) },
        onClearExternalModelsFolder = { viewModel.attachExternalModelsFolder(null) },
        onLaunchEdgeGallery = {
            val intent = EdgeGalleryIntegration.buildLaunchIntent(context.packageManager)
            if (intent == null || runCatching { context.startActivity(intent) }.isFailure) {
                viewModel.reportError("Unable to open Google AI Edge Gallery.")
            }
        },
        onSaveEdgeAiServer = viewModel::saveAndProbeEdgeAiServer,
        onRefreshDiagnostics = viewModel::refreshDiagnostics,
        onDownloadModel = {
            if (notificationController != null && notificationController.state != PermissionUiState.GRANTED) {
                notificationController.request()
            } else {
                viewModel.startModelDownload()
            }
        },
        onPauseDownload = viewModel::pauseModelDownload,
        onResumeDownload = viewModel::resumeModelDownload,
        onCancelDownload = viewModel::cancelModelDownload,
        onRetryDownload = viewModel::retryModelDownload,
        onDeleteModel = viewModel::deleteModel,
        onSelectWorkspaceFolder = { launchWorkspacePicker(null) },
        onSyncWorkspace = viewModel::syncWorkspaceNow,
        onRestoreWorkspace = viewModel::restoreWorkspaceNow,
        onToggleAutoSync = viewModel::setSafAutoSync,
        onExportBackup = { launchBackupExporter("remoteplus-custom-profiles.json") },
        onImportBackup = { launchBackupImporter(arrayOf("application/json", "text/*", "application/octet-stream")) },
        onClearReceipts = viewModel::clearReceipts,
        onSelectLanguage = viewModel::setLanguage,
        onSelectTheme = viewModel::setTheme,
        onOpenAppSettings = {
            if (!context.openAppSettingsSafe()) {
                viewModel.reportError("Unable to open Android App Settings.")
            }
        },
        onDismissBanner = viewModel::dismissBanner,
        onSaveTariff = viewModel::saveTariffIdr,
        onSetPin = viewModel::setAppLockPin,
        onClearPin = viewModel::clearAppLockPin,
        onToggleBiometric = viewModel::setBiometricLock,
        onOpenExactAlarmSettings = {
            if (!context.openExactAlarmSettingsSafe()) {
                viewModel.reportError("Exact alarm settings screen unavailable on this Android build.")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsSettingsScreen(
    state: ToolsSettingsUiState,
    onOpenManualIrLab: () -> Unit,
    onPickModel: () -> Unit,
    onDeleteModel: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearReceipts: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (AppThemePreference) -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onSelectLocalModel: (String) -> Unit = {},
    onPickExternalModelsFolder: () -> Unit = {},
    onClearExternalModelsFolder: () -> Unit = {},
    onLaunchEdgeGallery: () -> Unit = {},
    onSaveEdgeAiServer: (Boolean, String, String) -> Unit = { _, _, _ -> },
    onRefreshDiagnostics: () -> Unit = {},
    onSaveTariff: (Double) -> Unit = {},
    onSetPin: (String) -> Unit = {},
    onClearPin: () -> Unit = {},
    onToggleBiometric: (Boolean) -> Unit = {},
    onOpenExactAlarmSettings: () -> Unit = {},
    onDownloadModel: () -> Unit = {},
    onPauseDownload: () -> Unit = {},
    onResumeDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onRetryDownload: () -> Unit = {},
    onSelectWorkspaceFolder: () -> Unit = {},
    onSyncWorkspace: () -> Unit = {},
    onRestoreWorkspace: () -> Unit = {},
    onToggleAutoSync: (Boolean) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var showNotices by remember { mutableStateOf(false) }
    var expandHistory by remember { mutableStateOf(false) }
    var expandSecurity by remember { mutableStateOf(false) }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        Box(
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
                    .padding(horizontal = Layout.screenPadding, vertical = Layout.space12),
                verticalArrangement = Arrangement.spacedBy(Layout.sectionGap),
            ) {
                Text(
                    text = stringResource(R.string.tools_settings_title),
                    style = typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )

                state.statusBanner?.let { banner ->
                    ReceiptBanner(
                        title = stringResource(R.string.tools_settings_title),
                        detail = banner,
                        isPositive = state.isStatusPositive,
                    )
                    TextButton(
                        onClick = onDismissBanner,
                        modifier = Modifier.heightIn(min = Layout.minTouch),
                    ) {
                        Text("OK")
                    }
                }

                // 1. Storage & SAF Workspace
                val ws = state.workspaceStatus
                SettingsSectionCard(title = stringResource(R.string.settings_storage_title)) {
                    val wsSubtitle = when (ws.mode) {
                        WorkspaceStorageMode.SAF_CONNECTED -> {
                            val syncedText = if (ws.lastSyncedAtEpochMs > 0L) {
                                " · Synced ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ws.lastSyncedAtEpochMs))}"
                            } else ""
                            "${ws.displayPath}$syncedText"
                        }
                        WorkspaceStorageMode.SAF_PERMISSION_MISSING ->
                            ws.warningMessage ?: "SAF permission missing. Reconnect workspace folder."
                        WorkspaceStorageMode.APP_PRIVATE_ONLY ->
                            "App-private storage active (select a RemotePlus/ folder for cross-install persistence)"
                    }
                    SettingsRow(
                        title = stringResource(R.string.settings_workspace_folder),
                        subtitle = wsSubtitle,
                        trailingText = when (ws.mode) {
                            WorkspaceStorageMode.SAF_CONNECTED -> "Connected"
                            WorkspaceStorageMode.SAF_PERMISSION_MISSING -> "Reconnect"
                            WorkspaceStorageMode.APP_PRIVATE_ONLY -> "Private"
                        },
                        onClick = onSelectWorkspaceFolder,
                    )
                    if (ws.mode == WorkspaceStorageMode.SAF_CONNECTED) {
                        SettingsRow(
                            title = "Auto-sync changes to SAF",
                            trailingContent = {
                                Switch(
                                    checked = state.preferences.safAutoSyncEnabled,
                                    onCheckedChange = onToggleAutoSync,
                                )
                            },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Layout.space16, vertical = Layout.space8),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            OutlinedButton(
                                onClick = onSyncWorkspace,
                                modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                            ) {
                                Text("Sync Now")
                            }
                            OutlinedButton(
                                onClick = onRestoreWorkspace,
                                modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                            ) {
                                Text("Restore")
                            }
                        }
                    } else if (ws.mode == WorkspaceStorageMode.SAF_PERMISSION_MISSING) {
                        Column(modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space8)) {
                            Button(
                                onClick = onSelectWorkspaceFolder,
                                modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
                            ) {
                                Text("Reconnect Workspace Folder")
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Layout.space16),
                        color = colors.outlineVariant.copy(alpha = 0.7f),
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_backup_restore),
                        subtitle = "${state.customProfiles.size} custom IR profile(s) in Room",
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_backup_export),
                        onClick = onExportBackup,
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_backup_import),
                        showDivider = false,
                        onClick = onImportBackup,
                    )
                }

                // 2. Local AI Model Manager (Download + Manual SAF Import)
                SettingsSectionCard(title = stringResource(R.string.settings_model_title)) {
                    when (val mdl = state.modelStatus) {
                        is LocalModelStatus.Ready -> {
                            val mb = mdl.metadata.sizeBytes / (1024.0 * 1024.0)
                            SettingsRow(
                                title = mdl.metadata.fileName,
                                subtitle = "${"%.1f".format(mb)} MB · SHA-256 ${mdl.metadata.sha256Hex.take(12)}…",
                                onClick = onPickModel,
                            )
                            SettingsRow(
                                title = stringResource(R.string.settings_model_remove),
                                showDivider = false,
                                onClick = onDeleteModel,
                            )
                        }
                        is LocalModelStatus.Downloading, is LocalModelStatus.Paused, is LocalModelStatus.Verifying -> {
                            val prog = when (mdl) {
                                is LocalModelStatus.Downloading -> mdl.progress
                                is LocalModelStatus.Paused -> mdl.progress
                                is LocalModelStatus.Verifying -> mdl.progress
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                Text(
                                    text = "${prog.fileName} · ${(prog.fraction * 100).toInt()}%",
                                    style = TabularNumeralStyle,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                LinearProgressIndicator(
                                    progress = { prog.fraction },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                    if (mdl is LocalModelStatus.Downloading) {
                                        OutlinedButton(
                                            onClick = onPauseDownload,
                                            modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                        ) { Text("Pause") }
                                    } else if (mdl is LocalModelStatus.Paused) {
                                        Button(
                                            onClick = onResumeDownload,
                                            modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                        ) { Text("Resume") }
                                    }
                                    TextButton(
                                        onClick = onCancelDownload,
                                        modifier = Modifier.heightIn(min = Layout.minTouch),
                                    ) { Text("Cancel") }
                                }
                            }
                        }
                        else -> {
                            SettingsRow(
                                title = if (mdl is LocalModelStatus.Error && mdl.canRetry) "Retry Download Gemma 4 E2B IT" else "Download AI Model (Gemma 4 E2B IT)",
                                subtitle = (mdl as? LocalModelStatus.Error)?.message ?: stringResource(R.string.settings_model_absent),
                                onClick = if (mdl is LocalModelStatus.Error && mdl.canRetry) onRetryDownload else onDownloadModel,
                            )
                            SettingsRow(
                                title = "Select .litertlm via SAF",
                                subtitle = "Import Gemma 4 E2B IT / Gemma 3n / Qwen (.litertlm) from phone storage",
                                showDivider = true,
                                onClick = onPickModel,
                            )
                        }
                    }

                    if (state.discoveredModels.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                        ) {
                            Text("Available .litertlm Models (${state.discoveredModels.size})", style = typography.labelLarge)
                            val activeName = (state.modelStatus as? LocalModelStatus.Ready)?.metadata?.fileName
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                            ) {
                                state.discoveredModels.forEach { mdlMeta ->
                                    val isSel = activeName == mdlMeta.fileName
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { onSelectLocalModel(mdlMeta.fileName) },
                                        label = { Text(mdlMeta.fileName) },
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    )
                                }
                            }
                        }
                    }

                    SettingsRow(
                        title = "External Models Folder (SAF)",
                        subtitle = state.preferences.externalSafModelsUri
                            ?: "Optional external .litertlm folder (e.g. shared AI downloads)",
                        onClick = onPickExternalModelsFolder,
                    )
                    if (!state.preferences.externalSafModelsUri.isNullOrBlank()) {
                        SettingsRow(
                            title = "Clear External Models Folder",
                            onClick = onClearExternalModelsFolder,
                        )
                    }
                    state.edgeGalleryStatus?.let { eg ->
                        if (eg.isInstalled) {
                            SettingsRow(
                                title = "Google AI Edge Gallery",
                                subtitle = "Installed (v${eg.versionName.orEmpty()}). Open to manage or export models.",
                                onClick = onLaunchEdgeGallery,
                            )
                        }
                    }

                    var serverEnabled by remember(state.preferences.edgeAiServerEnabled) {
                        mutableStateOf(state.preferences.edgeAiServerEnabled)
                    }
                    var serverUrlDraft by remember(state.preferences.edgeAiServerUrl) {
                        mutableStateOf(state.preferences.edgeAiServerUrl)
                    }
                    var serverModelDraft by remember(state.preferences.edgeAiServerModelName) {
                        mutableStateOf(state.preferences.edgeAiServerModelName)
                    }
                    SettingsRow(
                        title = "Local Edge AI Server (OpenAI HTTP)",
                        subtitle = "Strict loopback / RFC1918 LAN API (127.0.0.1:8080/v1)",
                        showDivider = serverEnabled,
                        trailingContent = {
                            Switch(
                                checked = serverEnabled,
                                onCheckedChange = { checked ->
                                    serverEnabled = checked
                                    onSaveEdgeAiServer(checked, serverUrlDraft, serverModelDraft)
                                },
                            )
                        },
                    )
                    if (serverEnabled) {
                        Column(
                            modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            OutlinedTextField(
                                value = serverUrlDraft,
                                onValueChange = { serverUrlDraft = it },
                                label = { Text("Local Server URL (127.0.0.1 / 192.168.x.x)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = serverModelDraft,
                                    onValueChange = { serverModelDraft = it },
                                    label = { Text("Model ID") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = { onSaveEdgeAiServer(true, serverUrlDraft, serverModelDraft) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Probe & Save")
                                }
                            }
                            if (state.serverProbeModels.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                    state.serverProbeModels.forEach { mId ->
                                        FilterChip(
                                            selected = serverModelDraft == mId,
                                            onClick = {
                                                serverModelDraft = mId
                                                onSaveEdgeAiServer(true, serverUrlDraft, mId)
                                            },
                                            label = { Text(mId) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Appearance (Language & Theme)
                SettingsSectionCard(title = stringResource(R.string.settings_prefs_title)) {
                    Column(
                        modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = state.preferences.language == lang,
                                    onClick = { onSelectLanguage(lang) },
                                    label = { Text(lang.displayLabel) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            AppThemePreference.entries.forEach { theme ->
                                val label = when (theme) {
                                    AppThemePreference.SYSTEM -> "System"
                                    AppThemePreference.PAPER_LIGHT -> "Paper"
                                    AppThemePreference.SLATE_DARK -> "Slate"
                                }
                                FilterChip(
                                    selected = state.preferences.theme == theme,
                                    onClick = { onSelectTheme(theme) },
                                    label = { Text(label) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }
                    }
                }

                // 4. Devices, IR Lab, Tariff & Security
                var tariffDraft by remember(state.preferences.tariffIdrPerKwh) {
                    mutableStateOf(state.preferences.tariffIdrPerKwh.toInt().toString())
                }
                var pinDraft by remember { mutableStateOf("") }
                SettingsSectionCard(title = stringResource(R.string.settings_devices_title)) {
                    SettingsRow(
                        title = stringResource(R.string.tools_open_ir_lab),
                        subtitle = stringResource(R.string.tools_ir_lab_desc),
                        onClick = onOpenManualIrLab,
                    )
                    SettingsRow(
                        title = "Active home",
                        subtitle = "${state.activeHomeName} · ${state.roomCount} room(s) indexed",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Layout.space16, vertical = Layout.space8),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = tariffDraft,
                            onValueChange = { tariffDraft = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Electricity Tariff (IDR / kWh)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { onSaveTariff(tariffDraft.toDoubleOrNull() ?: 0.0) },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Save")
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Layout.space16),
                        color = colors.outlineVariant.copy(alpha = 0.7f),
                    )
                    if (!state.canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsRow(
                            title = "Grant Exact Alarm Permission",
                            subtitle = "WorkManager 15m fallback used until granted in system settings.",
                            onClick = onOpenExactAlarmSettings,
                        )
                    } else {
                        SettingsRow(
                            title = "Exact Alarm scheduling",
                            subtitle = "Granted by Android OS",
                            trailingText = "Ready",
                        )
                    }
                    SettingsRow(
                        title = "Child Lock Security",
                        subtitle = if (state.preferences.appLockPinConfigured) "PIN configured (salted SHA-256)" else "PIN not set",
                        trailingText = if (expandSecurity) "Hide" else "Configure",
                        showDivider = expandSecurity,
                        onClick = { expandSecurity = !expandSecurity },
                    )
                    if (expandSecurity) {
                        Column(
                            modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space8),
                            verticalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = pinDraft,
                                    onValueChange = { pinDraft = it.filter { c -> c.isDigit() }.take(12) },
                                    label = { Text("Set 4–12 digit PIN") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        onSetPin(pinDraft)
                                        pinDraft = ""
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Set PIN")
                                }
                            }
                            if (state.preferences.appLockPinConfigured) {
                                TextButton(onClick = onClearPin, modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch)) {
                                    Text("Clear PIN", color = colors.error)
                                }
                            }
                            SettingsRow(
                                title = "Use Biometric / Device Credential",
                                showDivider = false,
                                trailingContent = {
                                    Switch(
                                        checked = state.preferences.biometricLockEnabled,
                                        onCheckedChange = onToggleBiometric,
                                    )
                                },
                            )
                        }
                    }
                }

                // 5. Command History & Diagnostics (compact collapsible)
                SettingsSectionCard(title = stringResource(R.string.settings_history_title)) {
                    if (state.recentReceipts.isEmpty()) {
                        SettingsRow(
                            title = stringResource(R.string.settings_history_empty),
                            showDivider = false,
                        )
                    } else {
                        val visible = if (expandHistory) state.recentReceipts.take(8) else state.recentReceipts.take(2)
                        visible.forEachIndexed { idx, receipt ->
                            SettingsRow(
                                title = "${receipt.deviceName} · ${receipt.actionLabel}",
                                trailingText = receipt.statusLabel,
                                showDivider = idx < visible.lastIndex || state.recentReceipts.size > 2,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Layout.space16, vertical = Layout.space4),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (state.recentReceipts.size > 2) {
                                TextButton(
                                    onClick = { expandHistory = !expandHistory },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text(if (expandHistory) "Show less" else "Show (${state.recentReceipts.size})")
                                }
                            }
                            TextButton(
                                onClick = onClearReceipts,
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text(stringResource(R.string.settings_history_clear), color = colors.error)
                            }
                        }
                    }
                }

                val aboutContext = LocalContext.current
                val appVersionName = remember(aboutContext) {
                    runCatching {
                        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            aboutContext.packageManager.getPackageInfo(
                                aboutContext.packageName,
                                android.content.pm.PackageManager.PackageInfoFlags.of(0),
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            aboutContext.packageManager.getPackageInfo(aboutContext.packageName, 0)
                        }
                        pkgInfo.versionName ?: "0.8.0"
                    }.getOrDefault("0.8.0")
                }

                // 5B. Hardware & Native IR Engine Diagnostics (Relocated from Home & Remote)
                var copiedDiagnostics by remember { mutableStateOf(false) }
                val diagTitle = stringResource(R.string.settings_diag_title)
                val diagIrLabel = stringResource(R.string.settings_diag_ir_blaster)
                val diagBridgeLabel = stringResource(R.string.settings_diag_rust_bridge)
                val diagSignalLabel = stringResource(R.string.settings_diag_latest_signal)
                val diagAiLabel = stringResource(R.string.settings_diag_ai_runtime)
                SettingsSectionCard(title = diagTitle) {
                    val irDesc = when (val ir = state.irCapabilities) {
                        null -> "Checking ConsumerIrManager…"
                        is IrCapabilities.Ready -> "Ready · ${ir.carrierRanges.joinToString { "${it.minHz}-${it.maxHz} Hz" }}"
                        IrCapabilities.NoEmitter -> "No internal IR emitter detected on this device"
                        is IrCapabilities.Unavailable -> "Unavailable (${ir.reason.name})"
                    }
                    val bridgeDesc = when (val br = state.nativeBridgeStatus) {
                        null -> "Checking libremoteplus_ir_jni.so…"
                        is NativeBridgeStatus.Ready -> "Rust Native IR Engine Ready · JNI ABI v${br.abiVersion}"
                        else -> "Bridge issue: ${br::class.simpleName}"
                    }
                    val latestReceipt = state.recentReceipts.firstOrNull()
                    val signalDesc = if (latestReceipt != null) {
                        "${latestReceipt.deviceName} · ${latestReceipt.actionLabel}\n${latestReceipt.detail}"
                    } else {
                        stringResource(R.string.settings_diag_no_signals)
                    }
                    val aiDiagDesc = remember(state.preferences.lastAssistantDiagnosticJson) {
                        AssistantContextBudget.parseDiagnosticSummary(state.preferences.lastAssistantDiagnosticJson)
                    } ?: stringResource(R.string.settings_diag_no_ai)
                    SettingsRow(title = diagIrLabel, subtitle = irDesc)
                    SettingsRow(title = diagBridgeLabel, subtitle = bridgeDesc)
                    SettingsRow(title = diagSignalLabel, subtitle = signalDesc)
                    SettingsRow(title = diagAiLabel, subtitle = aiDiagDesc)
                    SettingsRow(
                        title = stringResource(R.string.settings_diag_refresh),
                        onClick = {
                            copiedDiagnostics = false
                            onRefreshDiagnostics()
                        },
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_diag_copy),
                        subtitle = if (copiedDiagnostics) stringResource(R.string.settings_diag_copied) else null,
                        showDivider = false,
                        onClick = {
                            val summary = buildString {
                                appendLine("RemotePlus v$appVersionName Diagnostics (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                                appendLine("IR: $irDesc")
                                appendLine("Bridge: $bridgeDesc")
                                appendLine("Signal: $signalDesc")
                                appendLine("AI Runtime: $aiDiagDesc")
                            }.trim()
                            aboutContext.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("RemotePlus Diagnostics", summary))
                            copiedDiagnostics = true
                        },
                    )
                }

                // 6. About & Permissions
                SettingsSectionCard(title = stringResource(R.string.settings_about_title)) {
                    SettingsRow(
                        title = stringResource(R.string.settings_about_title),
                        subtitle = stringResource(R.string.settings_about_body, appVersionName),
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_notices_btn),
                        onClick = { showNotices = true },
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_open_app_settings),
                        showDivider = false,
                        onClick = onOpenAppSettings,
                    )
                }
            }
        }
    }

    if (showNotices) {
        val noticesText = buildString {
            appendLine("RemotePlus: GNU GPL v3.0 or later (Copyright 2026 Adrian Syah Abidin).")
            appendLine("Bundled Native Rust AC Engine & JNI Bridge (GPL-3.0-or-later).")
            if (state.irAttributions.isNotEmpty()) {
                appendLine()
                appendLine("Unified IR Catalog (${state.irAttributions.sumOf { it.acceptedProfileCount }} profiles):")
                state.irAttributions.forEach { src ->
                    appendLine("• ${src.repoName} · ${src.licenseSpdx} · ${src.acceptedProfileCount} profiles (${src.commitSha.take(8)})")
                }
            } else {
                appendLine("Bundled IR catalogs: Lucaslhm/Flipper-IRDB (CC0-1.0), probonopd/irdb (MIT).")
            }
            if (state.iotAttributions.isNotEmpty()) {
                appendLine()
                appendLine("Unified IoT Catalog (${state.iotAttributions.sumOf { it.acceptedProfileCount }} profiles):")
                state.iotAttributions.forEach { src ->
                    appendLine("• ${src.repoName} · ${src.licenseSpdx} · ${src.acceptedProfileCount} profiles (${src.commitSha.take(8)})")
                }
            }
            appendLine()
            appendLine("Protocol specs referenced: IRremoteESP8266 (LGPL-3.0) · tinytuya protocol reference (MIT).")
            appendLine("AndroidX (Compose, Room, WorkManager, Biometric), Kotlinx, LiteRT-LM, Rust crates: Apache-2.0 / MIT.")
            append("Gemma 4 E2B IT / Gemma 3n weights: Gemma Terms of Use.")
        }
        AlertDialog(
            onDismissRequest = { showNotices = false },
            title = { Text("Open-Source Dataset Attributions & Notices") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(noticesText, style = typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showNotices = false },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Close")
                }
            },
        )
    }
}
