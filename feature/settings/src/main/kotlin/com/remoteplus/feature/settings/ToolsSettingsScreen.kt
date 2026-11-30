package com.remoteplus.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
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
                    .padding(Layout.space20),
                verticalArrangement = Arrangement.spacedBy(Layout.space16),
            ) {
                Text(
                    text = stringResource(R.string.tools_settings_title),
                    style = typography.headlineLarge,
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

                // 1. Manual IR Lab card
                SettingsCard(title = stringResource(R.string.tools_ir_lab_title)) {
                    Text(
                        text = stringResource(R.string.tools_ir_lab_desc),
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenManualIrLab,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text(stringResource(R.string.tools_open_ir_lab))
                    }
                }

                // 1B. Smart Home, Tariff & Exact Alarms
                var tariffDraft by remember(state.preferences.tariffIdrPerKwh) {
                    mutableStateOf(state.preferences.tariffIdrPerKwh.toInt().toString())
                }
                SettingsCard(title = "Smart Home & Energy Tariff") {
                    Text(
                        text = "Active home: ${state.activeHomeName} · Rooms indexed: ${state.roomCount}",
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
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
                    Text(
                        text = if (state.canScheduleExactAlarms) {
                            "Exact Alarm scheduling: Granted by Android OS."
                        } else {
                            "Exact Alarm permission not granted; WorkManager 15m fallback used."
                        },
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (!state.canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        OutlinedButton(
                            onClick = onOpenExactAlarmSettings,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Grant Exact Alarm Permission")
                        }
                    }
                }

                // 1C. App Child Lock Security (PIN / Biometric)
                var pinDraft by remember { mutableStateOf("") }
                SettingsCard(title = "Child Lock Security") {
                    Text(
                        text = if (state.preferences.appLockPinConfigured) {
                            "App Child Lock PIN: Configured (salted SHA-256)"
                        } else {
                            "App Child Lock PIN: Not set yet"
                        },
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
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
                        OutlinedButton(
                            onClick = onClearPin,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Clear Child Lock PIN")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Use Biometric / Device Credential", style = typography.bodyMedium)
                        Switch(
                            checked = state.preferences.biometricLockEnabled,
                            onCheckedChange = onToggleBiometric,
                        )
                    }
                }

                // 2. Local AI Model Manager
                SettingsCard(title = stringResource(R.string.settings_model_title)) {
                    when (val mdl = state.modelStatus) {
                        is LocalModelStatus.Ready -> {
                            val mb = mdl.metadata.sizeBytes / (1024.0 * 1024.0)
                            Text(
                                text = "${mdl.metadata.fileName} (${"%.1f".format(mb)} MB) · SHA-256 ${mdl.metadata.sha256Hex.take(12)}…",
                                style = typography.bodyMedium,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                OutlinedButton(
                                    onClick = onPickModel,
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Replace")
                                }
                                OutlinedButton(
                                    onClick = onDeleteModel,
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text(stringResource(R.string.settings_model_remove))
                                }
                            }
                        }
                        else -> {
                            Text(
                                text = stringResource(R.string.settings_model_absent),
                                style = typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onPickModel,
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Import .litertlm via SAF")
                            }
                        }
                    }
                }

                // 3. SAF Custom Profiles Backup
                SettingsCard(title = stringResource(R.string.settings_backup_title)) {
                    Text(
                        text = "${state.customProfiles.size} custom IR profile(s) stored in Room.",
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text(stringResource(R.string.settings_backup_export))
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text(stringResource(R.string.settings_backup_import))
                        }
                    }
                }

                // 4. Language & Theme
                SettingsCard(title = stringResource(R.string.settings_prefs_title)) {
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

                // 5. Durable Command History
                SettingsCard(title = stringResource(R.string.settings_history_title)) {
                    if (state.recentReceipts.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_history_empty),
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    } else {
                        state.recentReceipts.take(8).forEach { receipt ->
                            Text(
                                text = "• ${receipt.deviceName} · ${receipt.actionLabel} → ${receipt.statusLabel}",
                                style = typography.bodyMedium,
                            )
                        }
                        OutlinedButton(
                            onClick = onClearReceipts,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text(stringResource(R.string.settings_history_clear))
                        }
                    }
                }

                // 6. About & Notices
                SettingsCard(title = stringResource(R.string.settings_about_title)) {
                    Text(
                        text = stringResource(R.string.settings_about_body),
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedButton(
                            onClick = { showNotices = true },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text(stringResource(R.string.settings_notices_btn))
                        }
                        OutlinedButton(
                            onClick = onOpenAppSettings,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text(stringResource(R.string.settings_open_app_settings))
                        }
                    }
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

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            content()
        }
    }
}
