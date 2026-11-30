package com.remoteplus.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.SettingsRow
import com.remoteplus.core.designsystem.SettingsSectionCard
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.AppThemePreference
import com.remoteplus.core.model.LocalModelStatus

@Composable
fun ToolsSettingsRoute(
    viewModel: ToolsSettingsViewModel,
    onOpenManualIrLab: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importModelUri(uri)
    }
    val backupExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackupToUri(context, uri)
    }
    val backupImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBackupFromUri(context, uri)
    }

    ToolsSettingsScreen(
        state = state,
        onOpenManualIrLab = onOpenManualIrLab,
        onPickModel = { modelPicker.launch(arrayOf("*/*")) },
        onDeleteModel = viewModel::deleteModel,
        onExportBackup = { backupExporter.launch("remoteplus-custom-profiles.json") },
        onImportBackup = { backupImporter.launch(arrayOf("application/json", "text/*")) },
        onClearReceipts = viewModel::clearReceipts,
        onSelectLanguage = viewModel::setLanguage,
        onSelectTheme = viewModel::setTheme,
        onOpenAppSettings = {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            )
            runCatching { context.startActivity(intent) }
        },
        onDismissBanner = viewModel::dismissBanner,
        onSaveTariff = viewModel::saveTariffIdr,
        onSetPin = viewModel::setAppLockPin,
        onClearPin = viewModel::clearAppLockPin,
        onToggleBiometric = viewModel::setBiometricLock,
        onOpenExactAlarmSettings = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val intent = Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.fromParts("package", context.packageName, null),
                )
                runCatching { context.startActivity(intent) }
            }
        },
    )
}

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
    onSaveTariff: (Double) -> Unit = {},
    onSetPin: (String) -> Unit = {},
    onClearPin: () -> Unit = {},
    onToggleBiometric: (Boolean) -> Unit = {},
    onOpenExactAlarmSettings: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var showNotices by remember { mutableStateOf(false) }
    var expandHistory by remember { mutableStateOf(false) }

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

                // 1. Hardware & Manual IR Lab
                SettingsSectionCard(title = stringResource(R.string.tools_ir_lab_title)) {
                    SettingsRow(
                        title = stringResource(R.string.tools_open_ir_lab),
                        subtitle = stringResource(R.string.tools_ir_lab_desc),
                        showDivider = false,
                        onClick = onOpenManualIrLab,
                    )
                }

                // 2. Smart Home, Tariff & Exact Alarms
                var tariffDraft by remember(state.preferences.tariffIdrPerKwh) {
                    mutableStateOf(state.preferences.tariffIdrPerKwh.toInt().toString())
                }
                SettingsSectionCard(title = "Smart Home & Energy Tariff") {
                    SettingsRow(
                        title = "Active home",
                        subtitle = "${state.activeHomeName} · ${state.roomCount} room(s) indexed",
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Layout.space16),
                        color = colors.outlineVariant.copy(alpha = 0.7f),
                    )
                    if (!state.canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsRow(
                            title = "Grant Exact Alarm Permission",
                            subtitle = "WorkManager 15m fallback used until granted in system settings.",
                            showDivider = false,
                            onClick = onOpenExactAlarmSettings,
                        )
                    } else {
                        SettingsRow(
                            title = "Exact Alarm scheduling",
                            subtitle = "Granted by Android OS",
                            trailingText = "Ready",
                            showDivider = false,
                        )
                    }
                }

                // 3. Child Lock Security (PIN / Biometric)
                var pinDraft by remember { mutableStateOf("") }
                SettingsSectionCard(title = "Child Lock Security") {
                    SettingsRow(
                        title = "App Child Lock PIN",
                        subtitle = if (state.preferences.appLockPinConfigured) {
                            "Configured (salted SHA-256)"
                        } else {
                            "Not set yet"
                        },
                        trailingContent = if (state.preferences.appLockPinConfigured) {
                            {
                                TextButton(
                                    onClick = onClearPin,
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Clear PIN", color = colors.error)
                                }
                            }
                        } else null,
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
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
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Layout.space16),
                        color = colors.outlineVariant.copy(alpha = 0.7f),
                    )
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

                // 4. Local AI Model Manager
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
                        else -> {
                            SettingsRow(
                                title = "Import .litertlm via SAF",
                                subtitle = stringResource(R.string.settings_model_absent),
                                showDivider = false,
                                onClick = onPickModel,
                            )
                        }
                    }
                }

                // 5. Language, Theme & SAF Backup
                SettingsSectionCard(title = stringResource(R.string.settings_prefs_title)) {
                    Column(
                        modifier = Modifier.padding(horizontal = Layout.space16, vertical = Layout.space12),
                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = state.preferences.language == lang,
                                    onClick = { onSelectLanguage(lang) },
                                    label = { Text(lang.displayLabel) },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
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
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Layout.space16),
                        color = colors.outlineVariant.copy(alpha = 0.7f),
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_backup_title),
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

                // 6. Durable Command History (collapsible)
                SettingsSectionCard(title = stringResource(R.string.settings_history_title)) {
                    if (state.recentReceipts.isEmpty()) {
                        SettingsRow(
                            title = stringResource(R.string.settings_history_empty),
                            showDivider = false,
                        )
                    } else {
                        val visible = if (expandHistory) state.recentReceipts.take(8) else state.recentReceipts.take(3)
                        visible.forEachIndexed { idx, receipt ->
                            SettingsRow(
                                title = "${receipt.deviceName} · ${receipt.actionLabel}",
                                trailingText = receipt.statusLabel,
                                showDivider = idx < visible.lastIndex || state.recentReceipts.size > 3,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Layout.space16, vertical = Layout.space8),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (state.recentReceipts.size > 3) {
                                TextButton(
                                    onClick = { expandHistory = !expandHistory },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text(if (expandHistory) "Show less" else "Show all (${state.recentReceipts.size})")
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

                // 7. About & Notices
                SettingsSectionCard(title = stringResource(R.string.settings_about_title)) {
                    SettingsRow(
                        title = stringResource(R.string.settings_about_title),
                        subtitle = stringResource(R.string.settings_about_body),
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
        AlertDialog(
            onDismissRequest = { showNotices = false },
            title = { Text(stringResource(R.string.settings_notices_btn)) },
            text = {
                Text(
                    "RemotePlus: GNU GPL v3.0 or later (Copyright 2026 Adrian Syah Abidin).\n" +
                        "Bundled IR catalogs: Lucaslhm/Flipper-IRDB (CC0-1.0).\n" +
                        "Protocol specs referenced: IRremoteESP8266 (LGPL-3.0) · tinytuya protocol reference (MIT).\n" +
                        "AndroidX (Compose, Room, WorkManager, Biometric), Kotlinx, LiteRT-LM: Apache-2.0.\n" +
                        "Rust crates: jni-sys (MIT / Apache-2.0).\n" +
                        "Optional user-imported Gemma 4 E2B IT weights remain governed by Gemma Terms of Use.",
                )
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
