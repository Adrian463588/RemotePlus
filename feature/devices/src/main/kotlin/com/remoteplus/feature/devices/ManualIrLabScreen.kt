package com.remoteplus.feature.devices

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.designsystem.SegmentedToggle
import com.remoteplus.core.designsystem.TabularNumeralStyle
import com.remoteplus.core.designsystem.WaveformPreviewCanvas
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.ExternalIrReceiverStatus
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCatalogSearchMatch
import com.remoteplus.core.model.IrSequenceStep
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
        onPrevEasyCandidate = viewModel::previousEasyCandidate,
        onRetryEasyTest = viewModel::retryEasyTest,
        onTogglePauseEasy = viewModel::togglePauseEasySession,
        onStopEasySession = viewModel::stopEasySession,
        onSendEasySecondaryTest = viewModel::sendEasySecondaryTest,
        onNextEasySecondarySignal = viewModel::nextEasySecondarySignal,
        onConfirmEasySecondary = viewModel::confirmEasySecondaryWorked,
        onGlobalSearchChange = viewModel::onGlobalSearchChange,
        onLoadSearchMatch = viewModel::loadGlobalSearchMatch,
        onAddCurrentToSequence = { viewModel.addCurrentSignalToSequence() },
        onAddDelayToSequence = viewModel::addDelayToSequence,
        onMoveSequenceStep = viewModel::moveSequenceStep,
        onRemoveSequenceStep = viewModel::removeSequenceStep,
        onUpdateSequenceDelay = viewModel::updateSequenceDelay,
        onRunSequenceFull = viewModel::runSequenceFull,
        onStepSequence = viewModel::runNextSequenceStep,
        onStopSequence = viewModel::stopSequence,
        onClearSequence = viewModel::clearSequence,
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
    onPrevEasyCandidate: () -> Unit = {},
    onRetryEasyTest: () -> Unit = {},
    onTogglePauseEasy: () -> Unit = {},
    onStopEasySession: () -> Unit = {},
    onSendEasySecondaryTest: () -> Unit = {},
    onNextEasySecondarySignal: () -> Unit = {},
    onConfirmEasySecondary: () -> Unit = {},
    onGlobalSearchChange: (String) -> Unit = {},
    onLoadSearchMatch: (IrCatalogSearchMatch, Boolean) -> Unit = { _, _ -> },
    onAddCurrentToSequence: () -> Unit = {},
    onAddDelayToSequence: (Int) -> Unit = {},
    onMoveSequenceStep: (Int, Int) -> Unit = { _, _ -> },
    onRemoveSequenceStep: (String) -> Unit = {},
    onUpdateSequenceDelay: (String, Int) -> Unit = { _, _ -> },
    onRunSequenceFull: () -> Unit = {},
    onStepSequence: () -> Unit = {},
    onStopSequence: () -> Unit = {},
    onClearSequence: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Scaffold(contentWindowInsets = WindowInsets.systemBars) { insets ->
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
                    .fillMaxSize(),
            ) {
                RemoteTopBar(
                    title = stringResource(R.string.ir_lab_title),
                    onBack = onBack,
                    backContentDescription = stringResource(R.string.ir_lab_back),
                    modifier = Modifier.padding(
                        start = Layout.screenPadding,
                        end = Layout.screenPadding,
                        top = Layout.space8,
                        bottom = Layout.space4,
                    ),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                ) {

                // Hardware diagnostics + explicit wavelength transparency
                val caps = state.hardwareCapabilities
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surfaceVariant,
                    contentColor = colors.onSurface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space12),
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
                            Text(text = "Supported ranges: $rangesStr", style = typography.bodySmall)
                        }
                        Text(
                            text = stringResource(R.string.ir_lab_wavelength_notice),
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                // Mode tabs: Easy / Advanced / Sequence
                SegmentedToggle(
                    options = listOf(
                        stringResource(R.string.ir_lab_mode_easy),
                        stringResource(R.string.ir_lab_mode_advanced),
                        stringResource(R.string.ir_lab_mode_sequence),
                    ),
                    selectedIndex = when (state.activeTab) {
                        IrLabTab.EASY -> 0
                        IrLabTab.ADVANCED -> 1
                        IrLabTab.SEQUENCE -> 2
                    },
                    onSelect = { idx ->
                        onSelectTab(
                            when (idx) {
                                0 -> IrLabTab.EASY
                                1 -> IrLabTab.ADVANCED
                                else -> IrLabTab.SEQUENCE
                            },
                        )
                    },
                )

                GlobalIrSearchCard(
                    query = state.globalSearchQuery,
                    results = state.globalSearchResults,
                    onQueryChange = onGlobalSearchChange,
                    onLoadMatch = { m -> onLoadSearchMatch(m, false) },
                    onAddMatchToSeq = { m -> onLoadSearchMatch(m, true) },
                )

                state.statusMessage?.let { msg ->
                    ReceiptBanner(
                        title = stringResource(R.string.ir_lab_title),
                        detail = msg,
                        isPositive = state.isStatusPositive,
                    )
                }

                when (state.activeTab) {
                    IrLabTab.EASY -> EasyModeSection(
                        state = state,
                        onSelectEasyCategory = onSelectEasyCategory,
                        onSendEasyTest = onSendEasyTest,
                        onEasyWorked = onEasyWorked,
                        onEasyNoResponse = onEasyNoResponse,
                        onResetEasySession = onResetEasySession,
                        onPrevEasyCandidate = onPrevEasyCandidate,
                        onRetryEasyTest = onRetryEasyTest,
                        onTogglePauseEasy = onTogglePauseEasy,
                        onStopEasySession = onStopEasySession,
                        onSendEasySecondaryTest = onSendEasySecondaryTest,
                        onNextEasySecondarySignal = onNextEasySecondarySignal,
                        onConfirmEasySecondary = onConfirmEasySecondary,
                        onAddCurrentToSequence = onAddCurrentToSequence,
                    )
                    IrLabTab.ADVANCED -> AdvancedModeSection(
                        state = state,
                        onCarrierHzChange = onCarrierHzChange,
                        onSelectProtocol = onSelectProtocol,
                        onAddressHexChange = onAddressHexChange,
                        onCommandHexChange = onCommandHexChange,
                        onRawTimingsChange = onRawTimingsChange,
                        onSendAdvancedTest = onSendAdvancedTest,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson,
                        onAddCurrentToSequence = onAddCurrentToSequence,
                    )
                    IrLabTab.SEQUENCE -> SequenceModeSection(
                        state = state,
                        onAddCurrentToSequence = onAddCurrentToSequence,
                        onAddDelayToSequence = onAddDelayToSequence,
                        onMoveSequenceStep = onMoveSequenceStep,
                        onRemoveSequenceStep = onRemoveSequenceStep,
                        onUpdateSequenceDelay = onUpdateSequenceDelay,
                        onRunSequenceFull = onRunSequenceFull,
                        onStepSequence = onStepSequence,
                        onStopSequence = onStopSequence,
                        onClearSequence = onClearSequence,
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
                    Column(modifier = Modifier.padding(Layout.space12)) {
                        Text(
                            text = stringResource(R.string.ir_lab_usb_title),
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(text = extDetail, style = typography.bodySmall)
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun GlobalIrSearchCard(
    query: String,
    results: List<IrCatalogSearchMatch>,
    onQueryChange: (String) -> Unit,
    onLoadMatch: (IrCatalogSearchMatch) -> Unit,
    onAddMatchToSeq: (IrCatalogSearchMatch) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space12),
            verticalArrangement = Arrangement.spacedBy(Layout.space8),
        ) {
            Text("Offline IR Code Discovery Search", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                ),
                label = { Text("Search brand, model, or protocol (offline)") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (query.isNotBlank() && results.isEmpty()) {
                Text(
                    text = "No catalog profile matches '$query'. Try Easy or Advanced Signal Lab below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                results.take(5).forEach { match ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = colors.surfaceVariant.copy(alpha = 0.6f),
                    ) {
                        Row(
                            modifier = Modifier.padding(Layout.space8),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${match.brand} · ${match.model}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("${match.category.labelEn} · ${match.protocolLabel}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space4)) {
                                TextButton(
                                    onClick = { onLoadMatch(match) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Load")
                                }
                                TextButton(
                                    onClick = { onAddMatchToSeq(match) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("+ Seq")
                                }
                            }
                        }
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
    onPrevEasyCandidate: () -> Unit,
    onRetryEasyTest: () -> Unit,
    onTogglePauseEasy: () -> Unit,
    onStopEasySession: () -> Unit,
    onSendEasySecondaryTest: () -> Unit,
    onNextEasySecondarySignal: () -> Unit,
    onConfirmEasySecondary: () -> Unit,
    onAddCurrentToSequence: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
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
            Text(
                text = "Step ${state.easyStep} of 4",
                style = typography.labelLarge,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = when (state.easyStep) {
                    1 -> "Select Device Category"
                    2 -> "Find IR Signal"
                    3 -> "Verify Secondary Command"
                    else -> "Save Verified Remote"
                },
                style = typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Layout.space4),
            ) {
                for (stepIdx in 1..4) {
                    Surface(
                        modifier = Modifier.weight(1f).height(6.dp),
                        shape = MaterialTheme.shapes.extraSmall,
                        color = if (stepIdx <= state.easyStep) colors.primary else colors.surfaceVariant,
                    ) {}
                }
            }

            val cand = state.currentEasyCandidate
            if (cand == null) {
                Text("No guided candidates indexed for ${state.selectedEasyCategory.labelEn}. Switch to Advanced Lab to test manual protocols.")
            } else {
                val activeCarrierHz = if (state.easyStep == 3 && state.currentEasySecondarySignal != null) {
                    state.currentEasySecondarySignal!!.frame.carrierHz
                } else {
                    cand.frame.carrierHz
                }
                val carrierKhzText = if (activeCarrierHz % 1000 == 0) {
                    "${activeCarrierHz / 1000} kHz"
                } else {
                    "${"%.1f".format(activeCarrierHz / 1000.0)} kHz"
                }

                WaveformPreviewCanvas(
                    envelope = state.easyCandidateWaveform,
                    caption = "Candidate waveform · ${cand.label}",
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surfaceVariant.copy(alpha = 0.5f),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space12),
                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Carrier", style = typography.bodySmall, color = colors.onSurfaceVariant)
                            Text(carrierKhzText, style = typography.titleSmall.merge(TabularNumeralStyle), fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Protocol", style = typography.bodySmall, color = colors.onSurfaceVariant)
                            Text(cand.protocolLabel, style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Candidate ${state.easyCandidateIndex + 1} of ${state.easyCandidates.size} · Session ${state.easyTestsSent}/${RemoteTimeouts.IR_LAB_MAX_SESSION_TESTS}",
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                if (state.easyStep == 3 && state.currentEasySecondarySignal != null) {
                    val sec = state.currentEasySecondarySignal!!
                    Text(
                        text = "Secondary command check: ${sec.name} (${state.easySecondaryIndex + 1}/${state.easySecondarySignals.size})",
                        style = typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Button(
                        onClick = onSendEasySecondaryTest,
                        enabled = !state.isSending && !state.easyPaused,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Send '${sec.name}'")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        Button(
                            onClick = onConfirmEasySecondary,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Yes, continue")
                        }
                        OutlinedButton(
                            onClick = onNextEasySecondarySignal,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Try next key")
                        }
                    }
                } else if (state.easySessionExhausted) {
                    ReceiptBanner(
                        title = "Session test limit reached",
                        detail = "Maximum 20 candidate tests per session to avoid signal spam.",
                        isPositive = false,
                    )
                    OutlinedButton(
                        onClick = onResetEasySession,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Reset Discovery Session")
                    }
                } else {
                    Text(
                        text = "Point phone IR blaster at your ${state.selectedEasyCategory.labelEn} and test:",
                        style = typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Button(
                        onClick = onSendEasyTest,
                        enabled = state.canSendEasyTest,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        val txt = when {
                            state.isSending -> "Sending…"
                            state.easyPaused -> "Discovery Paused"
                            state.cooldownRemainingMs > 0L -> "Cooldown ${state.cooldownRemainingMs / 1000.0}s…"
                            else -> "Send test signal"
                        }
                        Text(txt)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        Button(
                            onClick = onEasyWorked,
                            enabled = state.easyAwaitingFeedback,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Yes, it works")
                        }
                        OutlinedButton(
                            onClick = onEasyNoResponse,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Next code")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                    ) {
                        OutlinedButton(
                            onClick = onPrevEasyCandidate,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) { Text("Prev") }
                        OutlinedButton(
                            onClick = onRetryEasyTest,
                            enabled = !state.isSending && !state.easySessionExhausted,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) { Text("Retry") }
                        OutlinedButton(
                            onClick = onEasyNoResponse,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) { Text("Skip") }
                        OutlinedButton(
                            onClick = onTogglePauseEasy,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) { Text(if (state.easyPaused) "Resume" else "Pause") }
                        OutlinedButton(
                            onClick = onStopEasySession,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) { Text("Stop") }
                        OutlinedButton(
                            onClick = onAddCurrentToSequence,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) { Text("+ Sequence") }
                    }
                }

                state.easyLastReceipt?.let { receipt ->
                    ReceiptBanner(
                        title = stringResource(receipt.titleResId),
                        detail = stringResource(receipt.detailResId),
                        isPositive = receipt.isTransmitted,
                    )
                }

                if (state.easyHistory.isNotEmpty()) {
                    Text("Session Test History", style = typography.labelLarge, fontWeight = FontWeight.Bold)
                    state.easyHistory.take(5).forEach { entry ->
                        Text(
                            text = "• ${entry.label} · ${entry.carrierHz / 1000} kHz (${entry.receiptLabel})",
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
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
    onAddCurrentToSequence: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val readyCaps = state.hardwareCapabilities as? IrCapabilities.Ready
    val sliderMin = (readyCaps?.let { CarrierRangeFilter.minSupportedHz(it.carrierRanges) } ?: 20_000).toFloat()
    val sliderMax = (readyCaps?.let { CarrierRangeFilter.maxSupportedHz(it.carrierRanges) } ?: 60_000)
        .coerceAtLeast(sliderMin.toInt() + 1_000).toFloat()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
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
            OutlinedButton(
                onClick = onAddCurrentToSequence,
                enabled = state.encodedFrame != null,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
            ) {
                Text("Add Current Signal to Sequence")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SequenceModeSection(
    state: ManualIrLabUiState,
    onAddCurrentToSequence: () -> Unit,
    onAddDelayToSequence: (Int) -> Unit,
    onMoveSequenceStep: (Int, Int) -> Unit,
    onRemoveSequenceStep: (String) -> Unit,
    onUpdateSequenceDelay: (String, Int) -> Unit,
    onRunSequenceFull: () -> Unit,
    onStepSequence: () -> Unit,
    onStopSequence: () -> Unit,
    onClearSequence: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val totalWaitMs = state.sequenceSteps.filterIsInstance<IrSequenceStep.DelayMs>().sumOf { it.delayMs }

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
            Text("Signal Sequence Builder", style = typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = "${state.sequenceSteps.size} steps · Total explicit wait ${totalWaitMs} ms",
                style = typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            state.sequenceStatus?.let { note ->
                ReceiptBanner(title = "Sequence Runner", detail = note, isPositive = true)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                verticalArrangement = Arrangement.spacedBy(Layout.space4),
            ) {
                Button(
                    onClick = onAddCurrentToSequence,
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) { Text("+ Current Signal") }
                listOf(250, 500, 1_000, 2_000).forEach { ms ->
                    OutlinedButton(
                        onClick = { onAddDelayToSequence(ms) },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) { Text(if (ms >= 1000) "+ ${ms / 1000}s Wait" else "+ ${ms}ms Wait") }
                }
            }

            if (state.sequenceSteps.isEmpty()) {
                Text(
                    text = "Add Easy/Advanced signals or search catalog matches and insert explicit wait steps to build a repeatable IR macro.",
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else {
                state.sequenceSteps.forEachIndexed { idx, step ->
                    val isActive = state.activeSequenceIndex == idx
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isActive) colors.primaryContainer else colors.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (isActive) colors.primary else colors.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(Layout.space8),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Layout.space4),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${idx + 1}. ${step.label}", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                when (step) {
                                    is IrSequenceStep.EmitSignal ->
                                        Text("${step.protocolLabel} · ${step.carrierHz / 1000} kHz (${step.timingsUs.size} pulses)", style = typography.bodySmall)
                                    is IrSequenceStep.DelayMs ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                            TextButton(
                                                onClick = { onUpdateSequenceDelay(step.id, step.delayMs - 100) },
                                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                            ) { Text("-100ms") }
                                            TextButton(
                                                onClick = { onUpdateSequenceDelay(step.id, step.delayMs + 100) },
                                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                            ) { Text("+100ms") }
                                        }
                                }
                            }
                            IconButton(
                                onClick = { onMoveSequenceStep(idx, -1) },
                                enabled = idx > 0 && !state.isRunningSequence,
                                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move step up")
                            }
                            IconButton(
                                onClick = { onMoveSequenceStep(idx, 1) },
                                enabled = idx < state.sequenceSteps.lastIndex && !state.isRunningSequence,
                                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move step down")
                            }
                            IconButton(
                                onClick = { onRemoveSequenceStep(step.id) },
                                enabled = !state.isRunningSequence,
                                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove step")
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    Button(
                        onClick = onRunSequenceFull,
                        enabled = !state.isRunningSequence && state.sequenceSteps.isNotEmpty(),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) { Text(if (state.isRunningSequence) "Running…" else "Run Sequence") }
                    OutlinedButton(
                        onClick = onStepSequence,
                        enabled = !state.isRunningSequence && state.sequenceSteps.isNotEmpty(),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) { Text("Step (${state.sequenceNextCursor + 1})") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    OutlinedButton(
                        onClick = onStopSequence,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) { Text("Stop") }
                    OutlinedButton(
                        onClick = onClearSequence,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) { Text("Clear") }
                }
            }

            if (state.sequenceHistory.isNotEmpty()) {
                Text("Sequence Execution History", style = typography.labelLarge, fontWeight = FontWeight.Bold)
                state.sequenceHistory.take(5).forEach { line ->
                    Text("• $line", style = typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}
