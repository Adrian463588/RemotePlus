package com.remoteplus.feature.assistant

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.ai.SafModelManager
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RobotSketch
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.speech.SpeechState

@Composable
fun AssistantRoute(
    viewModel: AssistantViewModel,
    onNavigateRoute: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.onImportModelUri(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.onStartVoiceCapture()
        } else {
            val activity = context.findActivity()
            val canAskAgain = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
            viewModel.onMicPermissionDenied(permanentlyBlocked = !canAskAgain)
        }
    }

    AssistantScreen(
        state = state,
        onDraftChange = viewModel::onDraftChange,
        onSendPrompt = { viewModel.sendPrompt() },
        onApproveProposal = viewModel::approveProposal,
        onQuickChipClick = { chipText ->
            viewModel.onDraftChange(chipText)
            viewModel.sendPrompt(chipText)
        },
        onSelectLanguage = viewModel::onSelectSpeechLanguage,
        onPickModel = { modelPickerLauncher.launch(arrayOf("*/*")) },
        onOpenHuggingFace = {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(SafModelManager.HUGGING_FACE_MODEL_URL))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        },
        onVoiceTap = {
            if (state.speechState is SpeechState.Listening) {
                viewModel.onStopVoiceCapture()
            } else {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    viewModel.onStartVoiceCapture()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        onOpenAppSettings = {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            )
            runCatching { context.startActivity(intent) }
        },
        onClearSession = viewModel::clearSession,
        onCancelGeneration = viewModel::cancelGeneration,
        onSelectDisambiguation = viewModel::selectDisambiguationOption,
        onNavigateRoute = onNavigateRoute,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    state: AssistantUiState,
    onDraftChange: (String) -> Unit,
    onSendPrompt: () -> Unit,
    onApproveProposal: (String, String) -> Unit = { _, _ -> },
    onQuickChipClick: (String) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onPickModel: () -> Unit,
    onOpenHuggingFace: () -> Unit,
    onVoiceTap: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onClearSession: () -> Unit = {},
    onCancelGeneration: () -> Unit = {},
    onSelectDisambiguation: (String, String) -> Unit = { _, _ -> },
    onNavigateRoute: (String) -> Unit = {},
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
                // Compact Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Layout.screenPadding, vertical = Layout.space10),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Layout.space12),
                ) {
                    RobotSketch(modifier = Modifier.size(38.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.assistant_title),
                            style = typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = stringResource(R.string.assistant_subtitle),
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (state.messages.isNotEmpty() || state.isGenerating) {
                        IconButton(
                            onClick = onClearSession,
                            modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.assistant_clear_session),
                            )
                        }
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)

                // Scrollable Chat & Disclosure Area
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Layout.screenPadding, vertical = Layout.space12),
                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                ) {
                    when (val model = state.modelStatus) {
                        is LocalModelStatus.NotImported -> {
                            ModelDisclosureCard(
                                title = stringResource(R.string.assistant_model_absent_title),
                                detail = stringResource(R.string.assistant_hf_disclosure),
                                onPickModel = onPickModel,
                                onOpenHuggingFace = onOpenHuggingFace,
                            )
                        }
                        is LocalModelStatus.Importing -> {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = colors.secondaryContainer,
                            ) {
                                Column(
                                    modifier = Modifier.padding(Layout.space12),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                ) {
                                    Text("Importing model via SAF…", fontWeight = FontWeight.Bold)
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        is LocalModelStatus.Error -> {
                            ReceiptBanner(
                                title = stringResource(R.string.assistant_model_absent_title),
                                detail = model.message,
                                isPositive = false,
                            )
                            OutlinedButton(
                                onClick = onPickModel,
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text(stringResource(R.string.assistant_select_model))
                            }
                        }
                        is LocalModelStatus.Ready -> {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                            ) {
                                Text(
                                    text = stringResource(R.string.assistant_model_ready, model.metadata.fileName),
                                    style = typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = Layout.space12, vertical = Layout.space8),
                                )
                            }
                        }
                    }

                    if (state.showMicRationale) {
                        ReceiptBanner(
                            title = stringResource(R.string.assistant_speak),
                            detail = stringResource(R.string.assistant_mic_rationale),
                            isPositive = false,
                        )
                        if (state.micPermanentlyDenied) {
                            TextButton(
                                onClick = onOpenAppSettings,
                                modifier = Modifier.heightIn(min = Layout.minTouch),
                            ) {
                                Text(stringResource(R.string.assistant_open_settings))
                            }
                        }
                    }

                    state.bannerError?.let { errorMsg ->
                        ReceiptBanner(
                            title = stringResource(R.string.assistant_title),
                            detail = errorMsg,
                            isPositive = false,
                        )
                    }

                    Text(
                        text = stringResource(R.string.assistant_suggested_actions),
                        style = typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                    ) {
                        val fallback1 = stringResource(R.string.assistant_chip_1)
                        val fallback2 = stringResource(R.string.assistant_chip_2)
                        val fallback3 = stringResource(R.string.assistant_chip_3)
                        val chips = state.suggestedPrompts.ifEmpty { listOf(fallback1, fallback2, fallback3) }
                        chips.forEach { promptText ->
                            AssistChip(
                                onClick = { onQuickChipClick(promptText) },
                                label = { Text(promptText) },
                            )
                        }
                    }

                    if (state.messages.isEmpty()) {
                        Text(
                            text = stringResource(R.string.assistant_empty_chat),
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(Layout.space10)) {
                            state.messages.forEach { msg ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (msg.fromUser) colors.primaryContainer.copy(alpha = 0.72f) else colors.surface,
                                    border = if (msg.fromUser) null else BorderStroke(1.dp, colors.outlineVariant),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(Layout.space12),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                    ) {
                                        Text(
                                            text = if (msg.fromUser) "You" else "Gemma 4 E2B IT",
                                            style = typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (msg.fromUser) colors.primary else colors.onSurfaceVariant,
                                        )
                                        Text(text = msg.text, style = typography.bodyLarge)
                                        msg.toolResults.forEachIndexed { idx, tool ->
                                            val propKey = "${msg.id}-$idx"
                                            val propJson = tool.proposalJson
                                            ActionFeedbackCard(
                                                tool = tool,
                                                originPrompt = msg.originPrompt,
                                                isProposalApproved = propKey in state.approvedProposalKeys,
                                                onApproveProposal = {
                                                    if (propJson != null) onApproveProposal(propKey, propJson)
                                                },
                                                onSelectDisambiguation = onSelectDisambiguation,
                                                onNavigateRoute = onNavigateRoute,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.isGenerating) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            LinearProgressIndicator(modifier = Modifier.weight(1f))
                            OutlinedButton(
                                onClick = onCancelGeneration,
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text(stringResource(R.string.assistant_cancel_generation))
                            }
                        }
                    }

                    when (val speech = state.speechState) {
                        is SpeechState.Listening -> {
                            ReceiptBanner(
                                title = "Listening (${speech.language.displayLabel})…",
                                detail = speech.partialTranscript.ifBlank { "Speak now…" },
                                isPositive = true,
                            )
                        }
                        is SpeechState.Error -> {
                            ReceiptBanner(
                                title = "Voice (${speech.reason.name})",
                                detail = speech.detail,
                                isPositive = false,
                            )
                        }
                        else -> Unit
                    }

                    Text(
                        text = stringResource(R.string.assistant_unverified_footer),
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }

                // Pinned Bottom Composer Dock (always visible above NavBar & keyboard)
                HorizontalDivider(color = colors.outlineVariant)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                AppLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = state.speechLanguage == lang,
                                        onClick = { onSelectLanguage(lang) },
                                        label = { Text(lang.tag.uppercase()) },
                                    )
                                }
                            }
                            Text(
                                text = "Offline · Local only",
                                style = typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val isListening = state.speechState is SpeechState.Listening
                            OutlinedButton(
                                onClick = onVoiceTap,
                                shape = MaterialTheme.shapes.medium,
                                colors = if (isListening) {
                                    ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.primaryContainer,
                                        contentColor = colors.primary,
                                    )
                                } else {
                                    ButtonDefaults.outlinedButtonColors()
                                },
                                contentPadding = PaddingValues(Layout.space8),
                                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                    contentDescription = if (isListening) stringResource(R.string.assistant_stop) else stringResource(R.string.assistant_speak),
                                )
                            }
                            OutlinedTextField(
                                value = state.inputDraft,
                                onValueChange = onDraftChange,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text(stringResource(R.string.assistant_prompt_hint)) },
                            )
                            Button(
                                onClick = onSendPrompt,
                                enabled = !state.isGenerating && state.inputDraft.isNotBlank(),
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(Layout.space8),
                                modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.assistant_send),
                                )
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
private fun ActionFeedbackCard(
    tool: ToolExecutionResult,
    originPrompt: String,
    isProposalApproved: Boolean,
    onApproveProposal: () -> Unit,
    onSelectDisambiguation: (String, String) -> Unit,
    onNavigateRoute: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val isPositive = tool.status == "DISPATCHED" || tool.status == "OK"
    val isWarn = tool.status == "CONFIRMATION_REQUIRED" || tool.status == "CLARIFICATION_REQUIRED" || tool.status == "DUPLICATE_SUPPRESSED"
    val subtitleText = when {
        tool.verifiedHardwareFeedback -> "State confirmed"
        tool.receiptStatus == "SENT_UNVERIFIED" -> "Sent (unverified — IR one-way)"
        tool.receiptStatus == "ACKNOWLEDGED" -> "Command acknowledged"
        tool.receiptStatus == "OFFLINE" -> "Offline / unreachable"
        tool.status == "LOCKED" -> "Blocked by Child Lock"
        tool.status == "CONFIRMATION_REQUIRED" -> "Confirmation needed"
        tool.status == "CLARIFICATION_REQUIRED" -> "Select matching device"
        tool.status == "DUPLICATE_SUPPRESSED" -> "Duplicate suppressed"
        isPositive -> "Completed locally"
        else -> tool.status.replace('_', ' ')
    }
    val pillText = tool.statePill ?: when (tool.receiptStatus) {
        "CONFIRMED" -> "OK"
        "SENT_UNVERIFIED" -> "SENT"
        "OFFLINE" -> "OFFLINE"
        else -> null
    }
    val containerColor = when {
        isPositive -> colors.surfaceVariant.copy(alpha = 0.65f)
        isWarn -> colors.secondaryContainer.copy(alpha = 0.55f)
        else -> colors.errorContainer.copy(alpha = 0.45f)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, if (isPositive || isWarn) colors.outlineVariant else colors.error.copy(alpha = 0.5f)),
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    Icon(
                        imageVector = when {
                            isPositive -> Icons.Outlined.CheckCircle
                            isWarn -> Icons.Outlined.Info
                            else -> Icons.Outlined.ErrorOutline
                        },
                        contentDescription = null,
                        tint = when {
                            isPositive -> colors.primary
                            isWarn -> colors.secondary
                            else -> colors.error
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = tool.deviceName ?: "Smart Home",
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = subtitleText,
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                pillText?.let { pill ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Text(
                            text = pill,
                            style = typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = Layout.space8, vertical = Layout.space4),
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Text(
                text = tool.message,
                style = typography.bodySmall,
                color = colors.onSurface,
            )
            if (tool.disambiguationOptions.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.assistant_choose_device),
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalArrangement = Arrangement.spacedBy(Layout.space4),
                ) {
                    tool.disambiguationOptions.forEach { option ->
                        AssistChip(
                            onClick = { onSelectDisambiguation(originPrompt, option) },
                            label = { Text(option) },
                        )
                    }
                }
            }
            if (tool.proposalJson != null && tool.status == "CONFIRMATION_REQUIRED") {
                Button(
                    onClick = onApproveProposal,
                    enabled = !isProposalApproved,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(if (isProposalApproved) "Rule Activated" else "Approve & Activate")
                }
            }
            tool.navigationRoute?.let { route ->
                OutlinedButton(
                    onClick = { onNavigateRoute(route) },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(tool.navigationLabel ?: "Open Screen")
                }
            }
        }
    }
}

@Composable
private fun ModelDisclosureCard(
    title: String,
    detail: String,
    onPickModel: () -> Unit,
    onOpenHuggingFace: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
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
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text = detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                Button(
                    onClick = onPickModel,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.assistant_select_model))
                }
                OutlinedButton(
                    onClick = onOpenHuggingFace,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.assistant_open_hf))
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
