package com.remoteplus.feature.devices

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.WaveformPreviewCanvas
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.ExternalIrReceiverStatus
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.remote.CarrierRangeFilter
import com.remoteplus.core.remote.detailResId
import com.remoteplus.core.remote.isTransmitted
import com.remoteplus.core.remote.titleResId
import kotlin.math.roundToInt

@Composable
fun ManualIrLabRoute(
    viewModel: ManualIrLabViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val json = viewModel.exportCurrentAsJson()
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (raw != null) viewModel.importProfileJson(raw)
        }
    }

    ManualIrLabScreen(
        state = state,
        onBack = onBack,
        onSelectTab = viewModel::selectTab,
        onSelectEasyCategory = viewModel::selectEasyCategory,
        onSendEasyTest = viewModel::sendEasyCandidateTest,
        onEasyWorked = viewModel::markEasyWorked,
        onEasyNoResponse = viewModel::markEasyNoResponse,
        onResetEasySession = viewModel::resetEasySession,
        onCarrierHzChange = viewModel::onCarrierHzChange,
        onSelectProtocol = viewModel::onSelectProtocol,
        onAddressHexChange = viewModel::onAddressHexChange,
        onCommandHexChange = viewModel::onCommandHexChange,
        onRawTimingsChange = viewModel::onRawTimingsChange,
        onSendAdvancedTest = viewModel::sendAdvancedTest,
        onSaveNameChange = viewModel::onSaveNameChange,
        onSaveRoomChange = viewModel::onSaveRoomChange,
        onSaveCustomRemote = viewModel::saveCurrentSignalAsCustomRemote,
        onExportJson = { exportLauncher.launch("custom-ir-profile.json") },
        onImportJson = { importLauncher.launch(arrayOf("application/json", "text/*")) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualIrLabScreen(
    state: ManualIrLabUiState,
    onBack: () -> Unit,
    onSelectTab: (IrLabTab) -> Unit,
    onSelectEasyCategory: (DeviceCategory) -> Unit,
    onSendEasyTest: () -> Unit,
    onEasyWorked: () -> Unit,
    onEasyNoResponse: () -> Unit,
    onResetEasySession: () -> Unit,
    onCarrierHzChange: (Int) -> Unit,
    onSelectProtocol: (ManualProtocol) -> Unit,
    onAddressHexChange: (String) -> Unit,
    onCommandHexChange: (String) -> Unit,
    onRawTimingsChange: (String) -> Unit,
    onSendAdvancedTest: () -> Unit,
    onSaveNameChange: (String) -> Unit,
    onSaveRoomChange: (String) -> Unit,
    onSaveCustomRemote: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .imePadding(),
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
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.ir_lab_back))
                }

                Text(
                    text = stringResource(R.string.ir_lab_title),
                    style = typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )

                // Hardware diagnostics + explicit wavelength transparency
                val caps = state.hardwareCapabilities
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
                        val hwTitle = when (caps) {
                            is IrCapabilities.Ready -> stringResource(R.string.ir_ready)
                            IrCapabilities.NoEmitter -> stringResource(R.string.ir_absent)
                            else -> stringResource(R.string.ir_error)
                        }
                        Text(text = hwTitle, style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (caps is IrCapabilities.Ready) {
                            val rangesStr = caps.carrierRanges.joinToString(" · ") { "${it.minHz}–${it.maxHz} Hz" }
                            Text(text = "Supported ranges: $rangesStr", style = typography.bodyMedium)
                        }
                        Text(
                            text = stringResource(R.string.ir_lab_wavelength_notice),
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                // Mode tabs: Easy vs Advanced
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    IrLabTab.entries.forEach { tab ->
                        FilterChip(
                            selected = state.activeTab == tab,
                            onClick = { onSelectTab(tab) },
                            label = {
                                Text(
                                    if (tab == IrLabTab.EASY) {
                                        stringResource(R.string.ir_lab_mode_easy)
                                    } else {
                                        stringResource(R.string.ir_lab_mode_advanced)
                                    },
                                )
                            },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        )
                    }
                }

                state.statusMessage?.let { msg ->
                    ReceiptBanner(
                        title = stringResource(R.string.ir_lab_title),
                        detail = msg,
                        isPositive = state.isStatusPositive,
                    )
                }

                if (state.activeTab == IrLabTab.EASY) {
                    EasyModeSection(
                        state = state,
                        onSelectEasyCategory = onSelectEasyCategory,
                        onSendEasyTest = onSendEasyTest,
                        onEasyWorked = onEasyWorked,
                        onEasyNoResponse = onEasyNoResponse,
                        onResetEasySession = onResetEasySession,
                    )
                } else {
                    AdvancedModeSection(
                        state = state,
                        onCarrierHzChange = onCarrierHzChange,
                        onSelectProtocol = onSelectProtocol,
                        onAddressHexChange = onAddressHexChange,
                        onCommandHexChange = onCommandHexChange,
                        onRawTimingsChange = onRawTimingsChange,
                        onSendAdvancedTest = onSendAdvancedTest,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson,
                    )
                }

                // Save Custom Remote card (visible when Easy confirmed OR Advanced has valid frame)
                val readyToSave = (state.activeTab == IrLabTab.EASY && state.easyWorkedConfirmed) ||
                    (state.activeTab == IrLabTab.ADVANCED && state.encodedFrame != null)
                if (readyToSave) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Text(
                                text = stringResource(R.string.ir_lab_save_heading),
                                style = typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            OutlinedTextField(
                                value = state.saveName,
                                onValueChange = onSaveNameChange,
                                singleLine = true,
                                label = { Text(stringResource(R.string.pair_name_label)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = state.saveRoom,
                                onValueChange = onSaveRoomChange,
                                singleLine = true,
                                label = { Text(stringResource(R.string.pair_room_label)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = onSaveCustomRemote,
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text(stringResource(R.string.ir_lab_save_action))
                            }
                        }
                    }
                }

                // External Learning honest hardware gate (IR-06)
                val extDetail = when (val ext = state.externalReceiver) {
                    ExternalIrReceiverStatus.UnsupportedNotAttached ->
                        stringResource(R.string.ir_lab_usb_not_attached)
                    is ExternalIrReceiverStatus.UnsupportedUnverifiedUsb ->
                        "Detected unverified USB device ${ext.deviceName} (${ext.vendorId}:${ext.productId}). External capture is not verified on this adapter."
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer,
                ) {
                    Column(modifier = Modifier.padding(Layout.space16)) {
                        Text(
                            text = stringResource(R.string.ir_lab_usb_title),
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(text = extDetail, style = typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EasyModeSection(
    state: ManualIrLabUiState,
    onSelectEasyCategory: (DeviceCategory) -> Unit,
    onSendEasyTest: () -> Unit,
    onEasyWorked: () -> Unit,
    onEasyNoResponse: () -> Unit,
    onResetEasySession: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
        verticalArrangement = Arrangement.spacedBy(Layout.space8),
    ) {
        DeviceCategory.entries.filter { it.supportsIrCatalog && it != DeviceCategory.CUSTOM }.forEach { category ->
            FilterChip(
                selected = state.selectedEasyCategory == category,
                onClick = { onSelectEasyCategory(category) },
                label = { Text(category.labelEn) },
            )
        }
    }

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
            val cand = state.currentEasyCandidate
            if (cand == null) {
                Text("No guided candidates indexed for ${state.selectedEasyCategory.labelEn}. Switch to Advanced Lab to test manual protocols.")
            } else {
                Text(
                    text = "Candidate ${state.easyCandidateIndex + 1} / ${state.easyCandidates.size}: ${cand.label}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Protocol: ${cand.protocolLabel} · ${cand.frame.carrierHz} Hz · Session ${state.easyTestsSent}/${RemoteTimeouts.IR_LAB_MAX_SESSION_TESTS}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                if (state.easySessionExhausted) {
                    ReceiptBanner(
                        title = "Session test limit reached",
                        detail = "Maximum 20 candidate tests per session to avoid signal spam.",
                        isPositive = false,
                    )
                    OutlinedButton(
                        onClick = onResetEasySession,
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Reset Discovery Session")
                    }
                } else {
                    Button(
                        onClick = onSendEasyTest,
                        enabled = state.canSendEasyTest,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        val txt = when {
                            state.isSending -> "Sending…"
                            state.cooldownRemainingMs > 0L -> "Cooldown ${state.cooldownRemainingMs / 1000.0}s…"
                            else -> "Send Test Signal"
                        }
                        Text(txt)
                    }
                }

                state.easyLastReceipt?.let { receipt ->
                    ReceiptBanner(
                        title = stringResource(receipt.titleResId),
                        detail = stringResource(receipt.detailResId),
                        isPositive = receipt.isTransmitted,
                    )
                }

                if (state.easyAwaitingFeedback) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        Button(
                            onClick = onEasyWorked,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("It worked!")
                        }
                        OutlinedButton(
                            onClick = onEasyNoResponse,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("No response -> Next")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedModeSection(
    state: ManualIrLabUiState,
    onCarrierHzChange: (Int) -> Unit,
    onSelectProtocol: (ManualProtocol) -> Unit,
    onAddressHexChange: (String) -> Unit,
    onCommandHexChange: (String) -> Unit,
    onRawTimingsChange: (String) -> Unit,
    onSendAdvancedTest: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val readyCaps = state.hardwareCapabilities as? IrCapabilities.Ready
    val sliderMin = (readyCaps?.let { CarrierRangeFilter.minSupportedHz(it.carrierRanges) } ?: 20_000).toFloat()
    val sliderMax = (readyCaps?.let { CarrierRangeFilter.maxSupportedHz(it.carrierRanges) } ?: 60_000)
        .coerceAtLeast(sliderMin.toInt() + 1_000).toFloat()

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
                text = "Carrier Frequency: ${state.carrierHzInput} Hz (${state.carrierHzInput / 1000.0} kHz)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Slider(
                value = state.carrierHzInput.toFloat().coerceIn(sliderMin, sliderMax),
                onValueChange = { onCarrierHzChange(it.roundToInt()) },
                valueRange = sliderMin..sliderMax,
            )
            if (state.supportedPresetsHz.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    state.supportedPresetsHz.forEach { presetHz ->
                        FilterChip(
                            selected = state.carrierHzInput == presetHz,
                            onClick = { onCarrierHzChange(presetHz) },
                            label = { Text("${presetHz / 1000} kHz") },
                        )
                    }
                }
            }
            if (!state.carrierSupportedByHardware && state.hardwareCapabilities is IrCapabilities.Ready) {
                ReceiptBanner(
                    title = "Unsupported carrier interval",
                    detail = "${state.carrierHzInput} Hz falls outside hardware carrier ranges.",
                    isPositive = false,
                )
            }

            Text(text = "Protocol", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                verticalArrangement = Arrangement.spacedBy(Layout.space4),
            ) {
                ManualProtocol.entries.forEach { protocol ->
                    FilterChip(
                        selected = state.selectedProtocol == protocol,
                        onClick = { onSelectProtocol(protocol) },
                        label = { Text(protocol.label) },
                    )
                }
            }

            if (state.selectedProtocol == ManualProtocol.RAW) {
                OutlinedTextField(
                    value = state.rawTimingsInput,
                    onValueChange = onRawTimingsChange,
                    label = { Text("Raw mark/space pulses (µs, space/comma separated)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    OutlinedTextField(
                        value = state.addressHexInput,
                        onValueChange = onAddressHexChange,
                        singleLine = true,
                        label = { Text("Address (Hex)") },
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = state.commandHexInput,
                        onValueChange = onCommandHexChange,
                        singleLine = true,
                        label = { Text("Command (Hex)") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            state.encodingError?.let { err ->
                ReceiptBanner(title = "Validation error", detail = err, isPositive = false)
            }

            WaveformPreviewCanvas(
                envelope = state.encodedWaveform,
                caption = "Encoded Waveform Preview",
            )

            Button(
                onClick = onSendAdvancedTest,
                enabled = state.canSendAdvancedTest,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
            ) {
                Text(if (state.isSending) "Transmitting…" else "Transmit Test Signal")
            }

            state.advancedLastReceipt?.let { receipt ->
                ReceiptBanner(
                    title = stringResource(receipt.titleResId),
                    detail = stringResource(receipt.detailResId),
                    isPositive = receipt.isTransmitted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = state.encodedFrame != null,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Export JSON")
                }
                OutlinedButton(
                    onClick = onImportJson,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Import JSON")
                }
            }
        }
    }
}
