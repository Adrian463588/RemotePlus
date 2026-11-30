package com.remoteplus.feature.assistant

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.ai.EdgeGalleryIntegration
import com.remoteplus.core.ai.LocalModelSpec
import com.remoteplus.core.ai.ToolExecutionResult
import com.remoteplus.core.designsystem.PermissionUiState
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RobotSketch
import com.remoteplus.core.designsystem.TabularNumeralStyle
import com.remoteplus.core.designsystem.rememberPermissionController
import com.remoteplus.core.designsystem.rememberSafeLauncher
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.model.LocalModelStatus
import com.remoteplus.core.speech.SpeechState
import java.util.Locale

@Composable
fun AssistantRoute(
    viewModel: AssistantViewModel,
    onNavigateRoute: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val launchModelPicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.onImportModelUri(uri)
    }
    val launchExternalModelsPicker = rememberSafeLauncher(
        contract = ActivityResultContracts.OpenDocumentTree(),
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

    val micController = rememberPermissionController(
        permission = Manifest.permission.RECORD_AUDIO,
        onGranted = { viewModel.onStartVoiceCapture() },
        onDenied = { permState ->
            viewModel.onMicPermissionDenied(
                permanentlyBlocked = permState == PermissionUiState.PERMANENTLY_DENIED,
            )
        },
    )

    val notificationController = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionController(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            onGranted = { viewModel.startDownloadModel() },
            onDenied = { viewModel.startDownloadModel() },
        )
    } else {
        null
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
        onPickModel = { launchModelPicker(arrayOf("*/*")) },
        onPickExternalModelsFolder = { launchExternalModelsPicker(null) },
        onSelectLocalModel = viewModel::selectLocalModel,
        onOpenEdgeGallery = {
            EdgeGalleryIntegration.buildLaunchIntent(context.packageManager)?.let { intent ->
                runCatching { context.startActivity(intent) }
            }
        },
        onRemoveModel = viewModel::onRemoveModel,
        onVoiceTap = {
            if (state.speechState is SpeechState.Listening) {
                viewModel.onStopVoiceCapture()
            } else {
                micController.request()
            }
        },
        onOpenAppSettings = micController.openSettings,
        onClearSession = viewModel::clearSession,
        onCancelGeneration = viewModel::cancelGeneration,
        onSelectDisambiguation = viewModel::selectDisambiguationOption,
        onNavigateRoute = onNavigateRoute,
        onDownloadModel = {
            if (notificationController != null && notificationController.state != PermissionUiState.GRANTED) {
                notificationController.request()
            } else {
                viewModel.startDownloadModel()
            }
        },
        onPauseDownload = viewModel::pauseDownloadModel,
        onResumeDownload = viewModel::resumeDownloadModel,
        onCancelDownload = viewModel::cancelDownloadModel,
        onRetryDownload = viewModel::retryDownloadModel,
        onNewChat = viewModel::newChat,
        onRegenerateLast = viewModel::regenerateLast,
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
    onPickModel: () -> Unit = {},
    onPickExternalModelsFolder: () -> Unit = {},
    onSelectLocalModel: (String) -> Unit = {},
    onOpenEdgeGallery: () -> Unit = {},
    onOpenHuggingFace: (() -> Unit)? = null,
    onRemoveModel: () -> Unit = {},
    onVoiceTap: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onClearSession: () -> Unit = {},
    onCancelGeneration: () -> Unit = {},
    onSelectDisambiguation: (String, String) -> Unit = { _, _ -> },
    onNavigateRoute: (String) -> Unit = {},
    onDownloadModel: () -> Unit = {},
    onPauseDownload: () -> Unit = {},
    onResumeDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onRetryDownload: () -> Unit = {},
    onNewChat: () -> Unit = {},
    onRegenerateLast: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val uriHandler = LocalUriHandler.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val modelReady = state.modelStatus is LocalModelStatus.Ready || state.edgeAiServerEnabled

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { insets ->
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
                    .fillMaxSize()
                    .padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                verticalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Layout.space12),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        RobotSketch(modifier = Modifier.size(34.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.assistant_title),
                                style = typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            AssistantModelStatusBadge(modelStatus = state.modelStatus)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space4)) {
                        IconButton(
                            onClick = onNewChat,
                            enabled = !state.isGenerating,
                            modifier = Modifier.size(Layout.minTouch),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddComment,
                                contentDescription = stringResource(R.string.assistant_new_chat),
                            )
                        }
                        if (state.messages.isNotEmpty()) {
                            IconButton(
                                onClick = onClearSession,
                                enabled = !state.isGenerating,
                                modifier = Modifier.size(Layout.minTouch),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = stringResource(R.string.assistant_clear_session),
                                )
                            }
                        }
                    }
                }

                if (state.edgeAiServerEnabled) {
                    ReceiptBanner(
                        title = "Local Edge AI Server Active",
                        detail = "${state.edgeAiServerModelName} @ ${state.edgeAiServerUrl}",
                        isPositive = true,
                    )
                }

                if (state.discoveredModels.size > 1) {
                    val activeName = (state.modelStatus as? LocalModelStatus.Ready)?.metadata?.fileName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        state.discoveredModels.forEach { mdl ->
                            FilterChip(
                                selected = mdl.fileName == activeName,
                                onClick = { onSelectLocalModel(mdl.fileName) },
                                enabled = !state.isGenerating,
                                label = { Text(mdl.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            )
                        }
                    }
                }

                when (val status = state.modelStatus) {
                    LocalModelStatus.NotImported, is LocalModelStatus.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = colors.surface,
                            border = BorderStroke(1.25.dp, colors.outline),
                        ) {
                            Column(
                                modifier = Modifier.padding(Layout.space16),
                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                Text(
                                    text = stringResource(R.string.assistant_model_absent_title),
                                    style = typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (status is LocalModelStatus.Error) {
                                        status.message
                                    } else {
                                        stringResource(R.string.assistant_hf_disclosure)
                                    },
                                    style = typography.bodyMedium,
                                    color = if (status is LocalModelStatus.Error) colors.error else colors.onSurfaceVariant,
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                ) {
                                    Button(
                                        onClick = {
                                            if (status is LocalModelStatus.Error && status.canRetry) {
                                                onRetryDownload()
                                            } else {
                                                onDownloadModel()
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = Layout.minTouch),
                                    ) {
                                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(Layout.space8))
                                        Text(
                                            text = if (status is LocalModelStatus.Error && status.canRetry) {
                                                stringResource(R.string.assistant_retry_download)
                                            } else {
                                                stringResource(R.string.assistant_download_model)
                                            },
                                            maxLines = 1,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onPickModel,
                                        modifier = Modifier.heightIn(min = Layout.minTouch),
                                    ) {
                                        Text("Select .litertlm", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onPickExternalModelsFolder,
                                        modifier = Modifier.heightIn(min = Layout.minTouch),
                                    ) {
                                        Text("SAF Models Folder", maxLines = 1)
                                    }
                                    if (state.edgeGalleryInstalled) {
                                        TextButton(
                                            onClick = onOpenEdgeGallery,
                                            modifier = Modifier.heightIn(min = Layout.minTouch),
                                        ) {
                                            Text("Open Edge Gallery", maxLines = 1)
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            if (onOpenHuggingFace != null) {
                                                onOpenHuggingFace()
                                            } else {
                                                runCatching { uriHandler.openUri(LocalModelSpec.GEMMA_4_E2B_IT.repoWebUrl) }
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = Layout.minTouch),
                                    ) {
                                        Text(stringResource(R.string.assistant_open_hf), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    is LocalModelStatus.Downloading, is LocalModelStatus.Paused, is LocalModelStatus.Verifying -> {
                        val progress = when (status) {
                            is LocalModelStatus.Downloading -> status.progress
                            is LocalModelStatus.Paused -> status.progress
                            is LocalModelStatus.Verifying -> status.progress
                        }
                        val pct = (progress.fraction * 100f).toInt().coerceIn(0, 100)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Column(
                                modifier = Modifier.padding(Layout.space16),
                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = when (status) {
                                            is LocalModelStatus.Verifying -> "Verifying SHA-256…"
                                            is LocalModelStatus.Paused -> "Download paused"
                                            else -> "Downloading Gemma 4 E2B IT"
                                        },
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = TabularNumeralStyle,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (status is LocalModelStatus.Verifying) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(
                                        progress = { progress.fraction },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                val mbDone = formatMb(progress.bytesDownloaded)
                                val mbTotal = formatMb(progress.totalBytes)
                                val speedStr = if (progress.bytesPerSecond > 0L) " · ${formatSpeed(progress.bytesPerSecond)}" else ""
                                val etaStr = if (progress.etaSeconds > 0L) " · ${formatEta(progress.etaSeconds)}" else ""
                                Text(
                                    text = "$mbDone / $mbTotal MB$speedStr$etaStr",
                                    style = TabularNumeralStyle.copy(color = colors.onSurfaceVariant),
                                )
                                if (status !is LocalModelStatus.Verifying) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                        if (status is LocalModelStatus.Downloading) {
                                            OutlinedButton(
                                                onClick = onPauseDownload,
                                                modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                            ) {
                                                Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.size(Layout.space4))
                                                Text(stringResource(R.string.assistant_pause_download))
                                            }
                                        } else {
                                            Button(
                                                onClick = onResumeDownload,
                                                modifier = Modifier.weight(1f).heightIn(min = Layout.minTouch),
                                            ) {
                                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.size(Layout.space4))
                                                Text(stringResource(R.string.assistant_resume_download))
                                            }
                                        }
                                        TextButton(
                                            onClick = onCancelDownload,
                                            modifier = Modifier.heightIn(min = Layout.minTouch),
                                        ) {
                                            Text("Cancel")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is LocalModelStatus.Importing -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Column(
                                modifier = Modifier.padding(Layout.space16),
                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                Text("Importing local model…", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                val frac = status.totalBytes?.takeIf { it > 0L }?.let {
                                    (status.bytesCopied.toFloat() / it.toFloat()).coerceIn(0f, 1f)
                                }
                                if (frac != null) {
                                    LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }

                    is LocalModelStatus.Ready -> Unit
                }

                if (state.showMicRationale) {
                    ReceiptBanner(
                        title = stringResource(R.string.assistant_speak),
                        detail = stringResource(R.string.assistant_mic_rationale),
                        isPositive = false,
                    )
                    if (state.micPermanentlyDenied) {
                        OutlinedButton(
                            onClick = onOpenAppSettings,
                            modifier = Modifier.fillMaxWidth().heightIn(min = Layout.minTouch),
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

                val promptChips = state.suggestedPrompts.ifEmpty {
                    listOf(
                        stringResource(R.string.assistant_chip_1),
                        stringResource(R.string.assistant_chip_2),
                        stringResource(R.string.assistant_chip_3),
                    )
                }.take(3)

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    contentPadding = PaddingValues(vertical = Layout.space4),
                ) {
                    if (state.messages.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(Layout.space16),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                                ) {
                                    Text(
                                        text = stringResource(R.string.assistant_empty_chat),
                                        style = typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(R.string.assistant_suggested_actions),
                                        style = typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                    ) {
                                        promptChips.forEach { promptText ->
                                            AssistChip(
                                                onClick = { onQuickChipClick(promptText) },
                                                enabled = modelReady && !state.isGenerating,
                                                label = { Text(promptText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        itemsIndexed(state.messages, key = { idx, m -> "${m.id}-$idx" }) { _, msg ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (msg.fromUser) Alignment.End else Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 18.dp,
                                        topEnd = 18.dp,
                                        bottomStart = if (msg.fromUser) 18.dp else 4.dp,
                                        bottomEnd = if (msg.fromUser) 4.dp else 18.dp,
                                    ),
                                    color = if (msg.fromUser) colors.primaryContainer else colors.surface,
                                    border = if (msg.fromUser) null else BorderStroke(1.dp, colors.outlineVariant),
                                    modifier = Modifier.widthIn(max = 520.dp),
                                ) {
                                    Text(
                                        text = if (msg.isStreaming && msg.text.isBlank()) "Thinking…" else if (msg.isStreaming) "${msg.text}▍" else msg.text,
                                        style = typography.bodyMedium,
                                        color = if (msg.fromUser) colors.onPrimaryContainer else colors.onSurface,
                                        modifier = Modifier.padding(horizontal = Layout.space12, vertical = Layout.space12),
                                    )
                                }

                                if (msg.toolResults.isNotEmpty()) {
                                    val hasInteractive = msg.toolResults.any {
                                        it.disambiguationOptions.isNotEmpty() ||
                                            (it.proposalJson != null && it.status == "CONFIRMATION_REQUIRED") ||
                                            it.navigationRoute != null
                                    }
                                    var expanded by remember(msg.id, hasInteractive) { mutableStateOf(hasInteractive) }
                                    TextButton(
                                        onClick = { expanded = !expanded },
                                        contentPadding = PaddingValues(horizontal = Layout.space8, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = if (msg.toolResults.size == 1) {
                                                msg.toolResults.first().deviceName?.takeIf { it.isNotBlank() }
                                                    ?: msg.toolResults.first().proposalTitle?.takeIf { it.isNotBlank() }
                                                    ?: "Device action"
                                            } else {
                                                "Executed ${msg.toolResults.size} device actions"
                                            },
                                            style = typography.labelMedium,
                                        )
                                        Icon(
                                            imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    if (expanded) {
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
                }

                val showFollowUpSuggestions = state.messages.isNotEmpty() && state.suggestedPrompts.isNotEmpty() && state.messages.size <= 2
                val showRegenerate = !state.isGenerating && state.messages.any { !it.fromUser && !it.isStreaming } && modelReady
                if (showFollowUpSuggestions) {
                    Column(verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.assistant_suggested_actions),
                                style = typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            if (showRegenerate) {
                                TextButton(
                                    onClick = onRegenerateLast,
                                    contentPadding = PaddingValues(horizontal = Layout.space8, vertical = 2.dp),
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(Layout.space4))
                                    Text(stringResource(R.string.assistant_regenerate))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            promptChips.forEach { promptText ->
                                AssistChip(
                                    onClick = { onQuickChipClick(promptText) },
                                    enabled = modelReady && !state.isGenerating,
                                    label = { Text(promptText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                )
                            }
                        }
                    }
                } else if (showRegenerate) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onRegenerateLast,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(Layout.space4))
                            Text(stringResource(R.string.assistant_regenerate))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = state.speechLanguage == AppLanguage.ENGLISH,
                        onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                        label = { Text("EN") },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    )
                    FilterChip(
                        selected = state.speechLanguage == AppLanguage.INDONESIAN,
                        onClick = { onSelectLanguage(AppLanguage.INDONESIAN) },
                        label = { Text("IN") },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    )
                    if (state.speechState is SpeechState.Listening) {
                        Text(
                            text = state.speechState.partialTranscript.ifBlank { "Listening…" },
                            style = typography.labelMedium,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.assistant_unverified_footer),
                            style = typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onVoiceTap,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(Layout.minTouch),
                    ) {
                        Icon(
                            imageVector = if (state.speechState is SpeechState.Listening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = stringResource(
                                if (state.speechState is SpeechState.Listening) R.string.assistant_stop else R.string.assistant_speak,
                            ),
                        )
                    }
                    OutlinedTextField(
                        value = state.inputDraft,
                        onValueChange = onDraftChange,
                        placeholder = { Text(stringResource(R.string.assistant_prompt_hint)) },
                        singleLine = true,
                        enabled = modelReady && !state.isGenerating,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (modelReady && !state.isGenerating && state.inputDraft.isNotBlank()) {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                    onSendPrompt()
                                }
                            },
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    if (state.isGenerating) {
                        OutlinedButton(
                            onClick = onCancelGeneration,
                            modifier = Modifier.heightIn(min = Layout.minTouch),
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(Layout.space4))
                            Text(stringResource(R.string.assistant_cancel_generation))
                        }
                    } else {
                        Button(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                onSendPrompt()
                            },
                            enabled = modelReady && state.inputDraft.isNotBlank(),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(Layout.minTouch),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = stringResource(R.string.assistant_send),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantModelStatusBadge(modelStatus: LocalModelStatus) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val (label, tint) = when (modelStatus) {
        is LocalModelStatus.Ready -> "● Ready · ${modelStatus.metadata.fileName}" to colors.primary
        is LocalModelStatus.Downloading -> "Downloading ${(modelStatus.progress.fraction * 100).toInt()}%" to colors.primary
        is LocalModelStatus.Paused -> "Paused ${(modelStatus.progress.fraction * 100).toInt()}%" to colors.onSurfaceVariant
        is LocalModelStatus.Verifying -> "Verifying model…" to colors.primary
        is LocalModelStatus.Importing -> "Importing model…" to colors.primary
        is LocalModelStatus.Error -> "Model error" to colors.error
        LocalModelStatus.NotImported -> "Model not ready" to colors.onSurfaceVariant
    }
    Text(
        text = label,
        style = typography.labelMedium,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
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
    val subtitleText = when {
        tool.verifiedHardwareFeedback -> "State confirmed"
        tool.receiptStatus == "SENT_UNVERIFIED" -> "Sent (unverified — IR one-way)"
        tool.status == "LOCAL_DISPATCHED" -> "Local IoT dispatched"
        tool.status == "LOCKED" -> "Blocked by Child Lock"
        tool.status == "CONFIRMATION_REQUIRED" -> "Confirmation needed"
        tool.status == "CLARIFICATION_REQUIRED" -> "Select matching device"
        tool.status == "DUPLICATE_SUPPRESSED" -> "Duplicate suppressed"
        isPositive -> "Completed locally"
        else -> "Execution failed"
    }
    val container = when {
        tool.status == "LOCKED" || tool.status == "CONFIRMATION_REQUIRED" || tool.status == "CLARIFICATION_REQUIRED" || tool.status == "DUPLICATE_SUPPRESSED" ->
            colors.tertiaryContainer
        isPositive -> colors.primaryContainer
        else -> colors.errorContainer
    }
    val onContainer = when {
        tool.status == "LOCKED" || tool.status == "CONFIRMATION_REQUIRED" || tool.status == "CLARIFICATION_REQUIRED" || tool.status == "DUPLICATE_SUPPRESSED" ->
            colors.onTertiaryContainer
        isPositive -> colors.onPrimaryContainer
        else -> colors.onErrorContainer
    }

    Surface(
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = onContainer,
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tool.deviceName?.takeIf { it.isNotBlank() }
                            ?: tool.proposalTitle?.takeIf { it.isNotBlank() }
                            ?: "Assistant action",
                        style = typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = subtitleText,
                        style = typography.labelMedium,
                    )
                }
                tool.statePill?.let { stateText ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.surface.copy(alpha = 0.72f),
                        contentColor = colors.onSurface,
                    ) {
                        Text(
                            text = stateText,
                            style = typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = Layout.space8, vertical = 4.dp),
                        )
                    }
                }
            }
            Text(
                text = tool.message,
                style = typography.bodySmall,
            )
            if (tool.disambiguationOptions.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.assistant_choose_device),
                    style = typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalArrangement = Arrangement.spacedBy(Layout.space4),
                ) {
                    tool.disambiguationOptions.forEach { option ->
                        AssistChip(
                            onClick = { onSelectDisambiguation(originPrompt, option) },
                            label = { Text(option) },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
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
                    Text("Open IR Lab")
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String =
    String.format(Locale.US, "%.1f", bytes.coerceAtLeast(0L).toDouble() / (1024.0 * 1024.0))

private fun formatSpeed(bytesPerSec: Long): String =
    if (bytesPerSec >= 1024L * 1024L) {
        String.format(Locale.US, "%.1f MB/s", bytesPerSec.toDouble() / (1024.0 * 1024.0))
    } else {
        "${(bytesPerSec / 1024L).coerceAtLeast(1L)} KB/s"
    }

private fun formatEta(seconds: Long): String {
    val mins = seconds / 60L
    val rem = seconds % 60L
    return if (mins > 0L) "${mins}m ${rem}s left" else "${rem}s left"
}

@Preview(showBackground = true)
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun AssistantScreenPreview() {
    RemotePlusTheme {
        AssistantScreen(
            state = AssistantUiState(
                modelStatus = LocalModelStatus.NotImported,
                suggestedPrompts = listOf("Set bedroom AC to 24°C Cool", "List all saved devices"),
            ),
            onDraftChange = {},
            onSendPrompt = {},
            onQuickChipClick = {},
            onSelectLanguage = {},
            onRemoveModel = {},
            onVoiceTap = {},
            onOpenAppSettings = {},
            onClearSession = {},
        )
    }
}
