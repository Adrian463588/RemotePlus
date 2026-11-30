package com.remoteplus.feature.devices

import android.content.res.Configuration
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.CategorySketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.designsystem.tactilePressScale
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.detailResId
import com.remoteplus.core.remote.isTransmitted
import com.remoteplus.core.remote.titleResId

@Composable
fun PairDeviceRoute(
    viewModel: PairDeviceViewModel,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    onOpenManualIrLab: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.savedEvents.collect { deviceId ->
            onSaved(deviceId)
        }
    }
    PairDeviceScreen(
        state = state,
        onBack = onBack,
        onTestPower = viewModel::testPower,
        onConfirmWorked = viewModel::confirmWorked,
        onConfirmFailed = viewModel::confirmFailed,
        onDeviceNameChange = viewModel::onDeviceNameChange,
        onRoomNameChange = viewModel::onRoomNameChange,
        onSaveDevice = viewModel::saveDevice,
        onPreviousProfile = viewModel::previousProfile,
        onNextProfile = viewModel::nextProfile,
        onTestAdditional = viewModel::testAdditionalSignal,
        onOpenManualIrLab = onOpenManualIrLab,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PairDeviceScreen(
    state: PairDeviceUiState,
    onBack: () -> Unit,
    onTestPower: () -> Unit,
    onConfirmWorked: () -> Unit,
    onConfirmFailed: () -> Unit,
    onDeviceNameChange: (String) -> Unit,
    onRoomNameChange: (String) -> Unit,
    onSaveDevice: () -> Unit,
    onPreviousProfile: () -> Unit = {},
    onNextProfile: () -> Unit = {},
    onTestAdditional: (TvSignal) -> Unit = {},
    onOpenManualIrLab: () -> Unit = {},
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
            val topTitle = state.profile?.let {
                stringResource(R.string.pair_title_device, it.entry.category.labelEn)
            } ?: stringResource(R.string.pair_title)
            val topSubtitle = if (state.candidateProfileIds.size > 1) {
                stringResource(
                    R.string.pair_profile_counter,
                    state.currentProfileIndex + 1,
                    state.candidateProfileIds.size,
                )
            } else {
                null
            }
            Column(
                modifier = Modifier
                    .widthIn(max = Layout.maxContentWidth)
                    .fillMaxSize(),
            ) {
                RemoteTopBar(
                    title = topTitle,
                    subtitle = topSubtitle,
                    onBack = onBack,
                    backContentDescription = stringResource(R.string.pair_back),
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

                when {
                    state.loadingProfile -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.pair_loading), style = typography.bodyMedium)
                    }
                    state.profileLoadError || state.profile == null -> {
                        ReceiptBanner(
                            title = stringResource(R.string.pair_title),
                            detail = stringResource(R.string.pair_load_failed),
                            isPositive = false,
                        )
                    }
                    else -> {
                        val profile = state.profile
                        val haptics = LocalHapticFeedback.current
                        val sourceDisplay = if (profile.entry.provenance.sourceRepo.contains("RemotePlus", ignoreCase = true)) {
                            "Rust Clean-Room AC Engine"
                        } else {
                            "Flipper-IRDB"
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(Layout.space12),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space12),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CategorySketch(
                                    category = profile.entry.category,
                                    modifier = Modifier.size(40.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "${profile.entry.brand} ${profile.entry.model}",
                                        style = typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.pair_profile_detail,
                                            profile.entry.protocolLabel,
                                            profile.signals.size,
                                            sourceDisplay,
                                            profile.entry.provenance.licenseSpdx,
                                        ),
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.pair_point_hint, profile.entry.category.labelEn),
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (state.missingPowerCommand) {
                            ReceiptBanner(
                                title = stringResource(R.string.pair_title),
                                detail = stringResource(R.string.pair_missing_power),
                                isPositive = false,
                            )
                        } else if (state.lastReceipt == null) {
                            HardwareNotice(
                                capabilities = state.hardwareCapabilities,
                                requiredCarrierHz = profile.findSignal(TvAction.POWER)?.frame?.carrierHz
                                    ?: profile.signals.firstOrNull()?.frame?.carrierHz,
                            )
                        }

                        // Guided circular Power test stage with < / > candidate steppers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Layout.space8),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space16, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (state.candidateProfileIds.size > 1) {
                                FilledTonalIconButton(
                                    onClick = onPreviousProfile,
                                    enabled = state.hasPreviousProfile && !state.isSendingTest && !state.isSaving,
                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.pair_prev_profile),
                                    )
                                }
                            }

                            val powerInteraction = remember { MutableInteractionSource() }
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTestPower()
                                },
                                enabled = state.canTestPower,
                                interactionSource = powerInteraction,
                                shape = CircleShape,
                                contentPadding = PaddingValues(Layout.space12),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 108.dp, minHeight = 108.dp)
                                    .tactilePressScale(powerInteraction, state.canTestPower),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PowerSettingsNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = stringResource(
                                            if (state.isSendingTest) R.string.pair_testing_power else R.string.pair_test_power,
                                        ),
                                        style = typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }

                            if (state.candidateProfileIds.size > 1) {
                                FilledTonalIconButton(
                                    onClick = onNextProfile,
                                    enabled = state.hasNextProfile && !state.isSendingTest && !state.isSaving,
                                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.pair_next_profile),
                                    )
                                }
                            }
                        }

                        if (state.candidateProfileIds.size > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                OutlinedButton(
                                    onClick = onPreviousProfile,
                                    enabled = state.hasPreviousProfile && !state.isSendingTest && !state.isSaving,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = Layout.minTouch),
                                ) {
                                    Text(stringResource(R.string.pair_prev_profile))
                                }
                                OutlinedButton(
                                    onClick = onNextProfile,
                                    enabled = state.hasNextProfile && !state.isSendingTest && !state.isSaving,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = Layout.minTouch),
                                ) {
                                    Text(stringResource(R.string.pair_next_profile))
                                }
                            }
                        }

                        if (state.isSendingTest) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        state.lastReceipt?.let { receipt ->
                            ReceiptBanner(
                                title = stringResource(receipt.titleResId),
                                detail = stringResource(receipt.detailResId),
                                isPositive = receipt.isTransmitted,
                            )
                        }

                        when (state.confirmationPhase) {
                            ConfirmationPhase.IDLE -> Unit
                            ConfirmationPhase.AWAITING -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = colors.primaryContainer,
                                    contentColor = colors.onPrimaryContainer,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(Layout.space16),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.pair_confirm_heading),
                                            style = typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.pair_confirm_countdown,
                                                state.remainingConfirmSeconds,
                                            ),
                                            style = typography.bodyMedium,
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                        ) {
                                            Button(
                                                onClick = onConfirmWorked,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = Layout.minTouch),
                                            ) {
                                                Text(stringResource(R.string.pair_confirm_yes))
                                            }
                                            OutlinedButton(
                                                onClick = onConfirmFailed,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = Layout.minTouch),
                                            ) {
                                                Text(stringResource(R.string.pair_confirm_no))
                                            }
                                        }
                                    }
                                }
                            }
                            ConfirmationPhase.TIMED_OUT -> {
                                ReceiptBanner(
                                    title = stringResource(R.string.pair_confirm_heading),
                                    detail = stringResource(R.string.pair_confirm_timed_out),
                                    isPositive = false,
                                )
                                FallbackProfileActionsRow(
                                    hasNextProfile = state.hasNextProfile,
                                    onNextProfile = onNextProfile,
                                    onOpenManualIrLab = onOpenManualIrLab,
                                )
                            }
                            ConfirmationPhase.REJECTED -> {
                                ReceiptBanner(
                                    title = stringResource(R.string.pair_confirm_heading),
                                    detail = stringResource(R.string.pair_confirm_rejected),
                                    isPositive = false,
                                )
                                FallbackProfileActionsRow(
                                    hasNextProfile = state.hasNextProfile,
                                    onNextProfile = onNextProfile,
                                    onOpenManualIrLab = onOpenManualIrLab,
                                )
                            }
                            ConfirmationPhase.CONFIRMED -> {
                                if (state.additionalTestSignals.isNotEmpty()) {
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
                                                text = stringResource(R.string.pair_additional_heading),
                                                style = typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = stringResource(R.string.pair_additional_warning),
                                                style = typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                            ) {
                                                state.additionalTestSignals.forEach { sig ->
                                                    OutlinedButton(
                                                        onClick = { onTestAdditional(sig) },
                                                        enabled = !state.isTestingAdditional && !state.isSaving,
                                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                                    ) {
                                                        Text(sig.name.replace('_', ' '))
                                                    }
                                                }
                                            }
                                            state.additionalTestReceipt?.let { (sigName, rec) ->
                                                ReceiptBanner(
                                                    title = "$sigName · ${stringResource(rec.titleResId)}",
                                                    detail = stringResource(rec.detailResId),
                                                    isPositive = rec.isTransmitted,
                                                )
                                            }
                                        }
                                    }
                                }
                                SavePairedDeviceSection(
                                    state = state,
                                    onDeviceNameChange = onDeviceNameChange,
                                    onRoomNameChange = onRoomNameChange,
                                    onSaveDevice = onSaveDevice,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(
                                onClick = onBack,
                                enabled = !state.isSaving,
                                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                            ) {
                                Text(stringResource(R.string.pair_cancel))
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun FallbackProfileActionsRow(
    hasNextProfile: Boolean,
    onNextProfile: () -> Unit,
    onOpenManualIrLab: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
    ) {
        if (hasNextProfile) {
            Button(
                onClick = onNextProfile,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Layout.minTouch),
            ) {
                Text(stringResource(R.string.pair_next_profile))
            }
        }
        OutlinedButton(
            onClick = onOpenManualIrLab,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = Layout.minTouch),
        ) {
            Text(stringResource(R.string.pair_open_manual_lab))
        }
    }
}

@Composable
private fun HardwareNotice(
    capabilities: IrCapabilities?,
    requiredCarrierHz: Int?,
) {
    when (capabilities) {
        IrCapabilities.NoEmitter -> ReceiptBanner(
            title = stringResource(R.string.ir_absent),
            detail = stringResource(R.string.pair_hardware_no_emitter),
            isPositive = false,
        )
        is IrCapabilities.Ready -> {
            if (requiredCarrierHz != null &&
                capabilities.carrierRanges.none { requiredCarrierHz in it.minHz..it.maxHz }
            ) {
                ReceiptBanner(
                    title = stringResource(R.string.ir_hardware),
                    detail = stringResource(R.string.pair_hardware_unsupported_carrier, requiredCarrierHz),
                    isPositive = false,
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun SavePairedDeviceSection(
    state: PairDeviceUiState,
    onDeviceNameChange: (String) -> Unit,
    onRoomNameChange: (String) -> Unit,
    onSaveDevice: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val livingRoom = stringResource(R.string.pair_room_living)
    val bedroom = stringResource(R.string.pair_room_bedroom)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space12),
        ) {
            Text(
                text = stringResource(R.string.pair_confirmed_heading),
                style = typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
                value = state.deviceName,
                onValueChange = onDeviceNameChange,
                singleLine = true,
                enabled = !state.isSaving,
                label = { Text(stringResource(R.string.pair_name_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.roomName,
                onValueChange = onRoomNameChange,
                singleLine = true,
                enabled = !state.isSaving,
                label = { Text(stringResource(R.string.pair_room_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                listOf(livingRoom, bedroom).forEach { preset ->
                    FilterChip(
                        selected = state.roomName.equals(preset, ignoreCase = true),
                        onClick = { onRoomNameChange(preset) },
                        enabled = !state.isSaving,
                        label = { Text(preset) },
                        modifier = Modifier.heightIn(min = Layout.minTouch),
                    )
                }
            }
            state.saveError?.let { err ->
                val msg = when (err) {
                    PairSaveError.BlankFields -> stringResource(R.string.pair_save_invalid_fields)
                    PairSaveError.TimedOut -> stringResource(R.string.pair_save_timeout)
                    is PairSaveError.Failed -> stringResource(R.string.pair_save_failed, err.message)
                }
                ReceiptBanner(
                    title = stringResource(R.string.pair_save),
                    detail = msg,
                    isPositive = false,
                )
            }
            if (state.isSaving) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Button(
                onClick = onSaveDevice,
                enabled = state.canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Layout.minTouch),
            ) {
                Text(stringResource(if (state.isSaving) R.string.pair_saving else R.string.pair_save))
            }
        }
    }
}

@Preview
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PairDevicePreview() {
    RemotePlusTheme {
        val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))
        PairDeviceScreen(
            state = PairDeviceUiState(
                loadingProfile = false,
                profile = TvProfile(
                    entry = BundledTvCatalog.STARTER_ENTRIES.last(),
                    signals = listOf(TvSignal("Power", TvAction.POWER, sampleFrame)),
                ),
                lastReceipt = IrSendReceipt.SENT_UNVERIFIED,
                confirmationPhase = ConfirmationPhase.AWAITING,
                remainingConfirmSeconds = 8,
            ),
            onBack = {},
            onTestPower = {},
            onConfirmWorked = {},
            onConfirmFailed = {},
            onDeviceNameChange = {},
            onRoomNameChange = {},
            onSaveDevice = {},
        )
    }
}
