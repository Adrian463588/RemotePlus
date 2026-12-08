package com.remoteplus.feature.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import com.remoteplus.core.ai.AutomationProposalDto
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
import com.remoteplus.core.speech.AndroidSpeechRecognizerAdapter
import com.remoteplus.core.speech.SpeechErrorReason
import com.remoteplus.core.speech.SpeechState
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.json.Json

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

    val systemVoiceLauncher = rememberSafeLauncher(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull { !it.isNullOrBlank() }
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                viewModel.onVoiceTranscriptReceived(spoken)
            }
        }
    }
    val systemVoiceIntent = remember(state.speechLanguage) {
        val tag = AndroidSpeechRecognizerAdapter.localeTag(state.speechLanguage)
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
        }
    }
    val canLaunchSystemVoice = remember(context, systemVoiceIntent) {
        systemVoiceIntent.resolveActivity(context.packageManager) != null
    }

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
        onLaunchSystemVoice = if (canLaunchSystemVoice) {
            { systemVoiceLauncher(systemVoiceIntent) }
        } else {
            null
        },
        onDismissSpeechError = viewModel::onDismissSpeechError,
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
    onLaunchSystemVoice: (() -> Unit)? = null,
    onDismissSpeechError: () -> Unit = {},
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
    val canSendPrompt = modelReady || state.hasDeterministicRouter
    val isId = state.speechLanguage == AppLanguage.INDONESIAN
    var showOverflowMenu by remember { mutableStateOf(false) }

    val lastMsg = state.messages.lastOrNull()
    LaunchedEffect(
        state.messages.size,
        lastMsg?.text?.length,
        lastMsg?.toolResults?.size,
        lastMsg?.isStreaming,
    ) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex, scrollOffset = 10_000)
        }
    }

    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { insets ->
        Box(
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
                        RobotSketch(modifier = Modifier.size(32.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.assistant_title),
                                style = typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            AssistantModelStatusBadge(
                                modelStatus = state.modelStatus,
                                hasDeterministicRouter = state.hasDeterministicRouter,
                                edgeAiServerEnabled = state.edgeAiServerEnabled,
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Layout.space4),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(
                                    AppLanguage.INDONESIAN to "ID",
                                    AppLanguage.ENGLISH to "EN",
                                ).forEach { (lang, code) ->
                                    val selected = state.speechLanguage == lang
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (selected) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                                        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch)
                                            .clickable(enabled = !state.isGenerating) { onSelectLanguage(lang) },
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                        ) {
                                            Text(
                                                text = code,
                                                style = typography.labelLarge,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(Layout.minTouch),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(R.string.assistant_more_options),
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.assistant_new_chat)) },
                                    leadingIcon = { Icon(Icons.Outlined.AddComment, contentDescription = null) },
                                    enabled = !state.isGenerating,
                                    onClick = {
                                        showOverflowMenu = false
                                        onNewChat()
                                    },
                                )
                                if (state.messages.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.assistant_clear_session)) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteSweep, contentDescription = null) },
                                        enabled = !state.isGenerating,
                                        onClick = {
                                            showOverflowMenu = false
                                            onClearSession()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.assistant_select_model)) },
                                    leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                                    enabled = !state.isGenerating,
                                    onClick = {
                                        showOverflowMenu = false
                                        onPickModel()
                                    },
                                )
                                if (state.discoveredModels.size > 1) {
                                    val activeName = (state.modelStatus as? LocalModelStatus.Ready)?.metadata?.fileName
                                    state.discoveredModels.forEach { mdl ->
                                        val isCurrent = mdl.fileName == activeName
                                        DropdownMenuItem(
                                            text = { Text(if (isCurrent) "${mdl.fileName} ✓" else mdl.fileName) },
                                            enabled = !state.isGenerating,
                                            onClick = {
                                                showOverflowMenu = false
                                                onSelectLocalModel(mdl.fileName)
                                            },
                                        )
                                    }
                                }
                                if (state.edgeGalleryInstalled) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.assistant_edge_gallery)) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onOpenEdgeGallery()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.assistant_model_diagnostics)) },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onNavigateRoute("settings")
                                    },
                                )
                            }
                        }
                    }
                }

                when (val status = state.modelStatus) {
                    LocalModelStatus.NotImported, is LocalModelStatus.Error -> {
                        if (state.messages.isEmpty() && !state.edgeAiServerEnabled) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(Layout.space12),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                                ) {
                                    Text(
                                        text = stringResource(R.string.assistant_model_absent_title),
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = if (status is LocalModelStatus.Error) {
                                            status.message
                                        } else {
                                            stringResource(R.string.assistant_hf_disclosure)
                                        },
                                        style = typography.bodySmall,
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
                                            Text(stringResource(R.string.assistant_select_model), maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = onPickExternalModelsFolder,
                                            modifier = Modifier.heightIn(min = Layout.minTouch),
                                        ) {
                                            Text("SAF", maxLines = 1)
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

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Layout.space10),
                    contentPadding = PaddingValues(top = Layout.space4, bottom = Layout.space12),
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
                                    verticalArrangement = Arrangement.spacedBy(Layout.space10),
                                ) {
                                    Text(
                                        text = if (state.suggestedPrompts.isEmpty()) {
                                            stringResource(R.string.assistant_empty_no_devices)
                                        } else {
                                            stringResource(R.string.assistant_empty_chat)
                                        },
                                        style = typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                    if (state.suggestedPrompts.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.assistant_suggested_actions),
                                            style = typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                        ) {
                                            state.suggestedPrompts.take(3).forEach { promptText ->
                                                AssistChip(
                                                    onClick = { onQuickChipClick(promptText) },
                                                    enabled = canSendPrompt && !state.isGenerating,
                                                    label = { Text(promptText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                                )
                                            }
                                        }
                                    } else {
                                        AssistChip(
                                            onClick = { onNavigateRoute("add_device") },
                                            label = { Text(stringResource(R.string.assistant_open_add_device)) },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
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
                                val scheduleProposal = msg.toolResults.firstOrNull {
                                    it.proposalJson != null && it.status == "CONFIRMATION_REQUIRED"
                                }
                                if (msg.fromUser || scheduleProposal == null) {
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 18.dp,
                                            topEnd = 18.dp,
                                            bottomStart = if (msg.fromUser) 18.dp else 6.dp,
                                            bottomEnd = if (msg.fromUser) 6.dp else 18.dp,
                                        ),
                                        color = if (msg.fromUser) colors.primaryContainer else colors.surface,
                                        border = if (msg.fromUser) null else BorderStroke(1.dp, colors.outlineVariant),
                                        modifier = Modifier.widthIn(max = 520.dp),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = Layout.space12, vertical = Layout.space10),
                                            verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                        ) {
                                            Text(
                                                text = if (msg.isStreaming && msg.text.isBlank()) "…" else if (msg.isStreaming) "${msg.text}▍" else msg.text,
                                                style = typography.bodyMedium,
                                                color = if (msg.fromUser) colors.onPrimaryContainer else colors.onSurface,
                                            )
                                            val primaryTool = msg.toolResults.firstOrNull()
                                            if (!msg.fromUser && primaryTool != null &&
                                                (primaryTool.status == "DISPATCHED" || primaryTool.status == "OK" || primaryTool.status == "LOCAL_DISPATCHED")
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.CheckCircle,
                                                        contentDescription = null,
                                                        tint = colors.primary,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Text(
                                                        text = if (primaryTool.verifiedHardwareFeedback) {
                                                            stringResource(R.string.assistant_state_confirmed)
                                                        } else {
                                                            stringResource(R.string.assistant_signal_sent)
                                                        },
                                                        style = typography.labelMedium,
                                                        color = colors.primary,
                                                    )
                                                    primaryTool.navigationRoute?.let { route ->
                                                        Spacer(Modifier.weight(1f))
                                                        Text(
                                                            text = routeButtonLabel(route),
                                                            style = typography.labelMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = colors.primary,
                                                            modifier = Modifier
                                                                .defaultMinSize(minHeight = Layout.minTouch)
                                                                .clickable { onNavigateRoute(route) }
                                                                .padding(horizontal = Layout.space4, vertical = Layout.space8),
                                                        )
                                                    }
                                                }
                                            }
                                            if (!msg.fromUser && (msg.text.contains("Pengaturan", ignoreCase = true) || msg.text.contains("Settings", ignoreCase = true)) && msg.toolResults.isEmpty()) {
                                                TextButton(
                                                    onClick = { onNavigateRoute("settings") },
                                                    contentPadding = PaddingValues(0.dp),
                                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                                ) {
                                                    Text(stringResource(R.string.assistant_view_settings))
                                                }
                                            }
                                        }
                                    }
                                }

                                msg.toolResults.forEachIndexed { idx, tool ->
                                    val propKey = "${msg.id}-$idx"
                                    val propJson = tool.proposalJson
                                    val showCard = (propJson != null && tool.status == "CONFIRMATION_REQUIRED") ||
                                        tool.disambiguationOptions.isNotEmpty() ||
                                        tool.status == "LOCKED" ||
                                        tool.status == "INVALID_PARAMETERS" ||
                                        tool.status == "DEVICE_NOT_FOUND" ||
                                        tool.status == "HARDWARE_ERROR"
                                    if (showCard) {
                                        if (propJson != null && tool.status == "CONFIRMATION_REQUIRED") {
                                            ScheduleProposalCard(
                                                proposalJson = propJson,
                                                isId = isId,
                                                isApproved = propKey in state.approvedProposalKeys,
                                                onApprove = { onApproveProposal(propKey, propJson) },
                                                onOpenSmart = { onNavigateRoute("smart") },
                                            )
                                        } else {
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

                val showRegenerate = !state.isGenerating && state.messages.any { !it.fromUser && !it.isStreaming } && modelReady
                val showQuickStrip = state.messages.isNotEmpty() && state.suggestedPrompts.isNotEmpty() && state.messages.size <= 2
                if (showQuickStrip || showRegenerate) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showQuickStrip) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                state.suggestedPrompts.take(3).forEach { promptText ->
                                    AssistChip(
                                        onClick = { onQuickChipClick(promptText) },
                                        enabled = canSendPrompt && !state.isGenerating,
                                        label = { Text(promptText, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (showRegenerate) {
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
                }

                when (val speech = state.speechState) {
                    is SpeechState.Listening -> {
                        val langCode = if (speech.language == AppLanguage.INDONESIAN) "ID" else "EN"
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = colors.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = speech.partialTranscript.ifBlank {
                                    stringResource(R.string.assistant_listening_lang, langCode)
                                },
                                style = typography.labelMedium,
                                color = colors.onPrimaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = Layout.space12, vertical = Layout.space8),
                            )
                        }
                    }
                    is SpeechState.Error -> {
                        val errorText = when (speech.reason) {
                            SpeechErrorReason.NO_MATCH -> stringResource(R.string.assistant_voice_error_no_match)
                            SpeechErrorReason.TIMEOUT -> stringResource(R.string.assistant_voice_error_timeout)
                            SpeechErrorReason.PERMISSION_DENIED -> stringResource(R.string.assistant_mic_rationale)
                            SpeechErrorReason.LANGUAGE_UNAVAILABLE -> stringResource(R.string.assistant_voice_error_lang)
                            SpeechErrorReason.NETWORK -> stringResource(R.string.assistant_voice_error_network)
                            SpeechErrorReason.AUDIO -> stringResource(R.string.assistant_voice_error_audio)
                            SpeechErrorReason.UNAVAILABLE -> stringResource(R.string.assistant_voice_error_unavailable)
                            SpeechErrorReason.RECOGNIZER_ERROR -> stringResource(R.string.assistant_voice_error_generic)
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = colors.errorContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = Layout.space12, vertical = Layout.space8),
                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                            ) {
                                Text(
                                    text = errorText,
                                    style = typography.bodySmall,
                                    color = colors.onErrorContainer,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Layout.space8, Alignment.End),
                                ) {
                                    if (onLaunchSystemVoice != null &&
                                        speech.reason != SpeechErrorReason.PERMISSION_DENIED
                                    ) {
                                        TextButton(
                                            onClick = onLaunchSystemVoice,
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        ) {
                                            Text(stringResource(R.string.assistant_voice_system_fallback))
                                        }
                                    }
                                    TextButton(
                                        onClick = onDismissSpeechError,
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    ) {
                                        Text(stringResource(R.string.assistant_dismiss))
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val isListening = state.speechState is SpeechState.Listening
                    Surface(
                        onClick = onVoiceTap,
                        shape = MaterialTheme.shapes.medium,
                        color = if (isListening) colors.primaryContainer else colors.surface,
                        contentColor = if (isListening) colors.onPrimaryContainer else colors.onSurface,
                        border = BorderStroke(1.dp, if (isListening) colors.primary else colors.outline),
                        modifier = Modifier.size(Layout.minTouch),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                                contentDescription = stringResource(
                                    if (isListening) R.string.assistant_stop else R.string.assistant_speak,
                                ),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = state.inputDraft,
                        onValueChange = onDraftChange,
                        placeholder = { Text(stringResource(R.string.assistant_prompt_hint)) },
                        singleLine = true,
                        enabled = canSendPrompt && !state.isGenerating,
                        shape = MaterialTheme.shapes.large,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (canSendPrompt && !state.isGenerating && state.inputDraft.isNotBlank()) {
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
                            enabled = canSendPrompt && state.inputDraft.isNotBlank(),
                            contentPadding = PaddingValues(0.dp),
                            shape = MaterialTheme.shapes.medium,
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
private fun routeButtonLabel(route: String): String = when {
    route == "ir_lab" -> stringResource(R.string.assistant_open_ir_lab)
    route == "add_device" -> stringResource(R.string.assistant_open_add_device)
    route == "smart" -> stringResource(R.string.assistant_view_smart)
    route == "settings" -> stringResource(R.string.assistant_view_settings)
    else -> stringResource(R.string.assistant_open_remote)
}

@Composable
private fun AssistantModelStatusBadge(
    modelStatus: LocalModelStatus,
    hasDeterministicRouter: Boolean,
    edgeAiServerEnabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val (label, tint) = when {
        edgeAiServerEnabled || modelStatus is LocalModelStatus.Ready ->
            "● ${stringResource(R.string.assistant_ready_local)}" to colors.primary
        modelStatus is LocalModelStatus.Downloading ->
            "Downloading ${(modelStatus.progress.fraction * 100).toInt()}%" to colors.primary
        modelStatus is LocalModelStatus.Paused ->
            "Paused ${(modelStatus.progress.fraction * 100).toInt()}%" to colors.onSurfaceVariant
        modelStatus is LocalModelStatus.Verifying -> "Verifying…" to colors.primary
        modelStatus is LocalModelStatus.Importing -> "Importing…" to colors.primary
        modelStatus is LocalModelStatus.Error && !hasDeterministicRouter -> "Model error" to colors.error
        hasDeterministicRouter -> stringResource(R.string.assistant_ready_direct) to colors.onSurfaceVariant
        else -> stringResource(R.string.assistant_model_absent_title) to colors.onSurfaceVariant
    }
    Text(
        text = label,
        style = typography.labelMedium,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ScheduleProposalCard(
    proposalJson: String,
    isId: Boolean,
    isApproved: Boolean,
    onApprove: () -> Unit,
    onOpenSmart: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val dto = remember(proposalJson) {
        runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<AutomationProposalDto>(proposalJson) }.getOrNull()
    }
    val actionLabel = when (dto?.action) {
        "POWER_ON" -> stringResource(R.string.assistant_action_on)
        "POWER_OFF" -> stringResource(R.string.assistant_action_off)
        else -> dto?.action ?: ""
    }
    val timeText = if (dto != null) {
        val zone = runCatching { ZoneId.of(dto.timezoneId) }.getOrDefault(ZoneId.systemDefault())
        val zoneShort = zone.getDisplayName(TextStyle.SHORT, if (isId) Locale.forLanguageTag("id-ID") else Locale.US)
        val sep = if (isId) "." else ":"
        "${"%02d".format(dto.hour)}$sep${"%02d".format(dto.minute)} $zoneShort"
    } else {
        ""
    }
    val repeatText = if (dto != null) {
        val today = LocalDate.now()
        when {
            dto.daysOfWeekMask == 127 && !dto.isOneTime -> stringResource(R.string.assistant_every_day)
            dto.targetDateIso == today.plusDays(1).toString() -> stringResource(R.string.assistant_tomorrow_once)
            dto.isOneTime -> stringResource(R.string.assistant_today_once)
            else -> stringResource(R.string.assistant_every_day)
        }
    } else {
        ""
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space8),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (dto?.ruleType == "OVERCHARGE_CUTOFF") {
                        stringResource(R.string.assistant_smart_off_title)
                    } else {
                        stringResource(R.string.assistant_schedule_title)
                    },
                    style = typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (dto != null) {
                Text(
                    text = "${dto.targetDisplayName} · $actionLabel",
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                if (dto.ruleType == "OVERCHARGE_CUTOFF" && dto.thresholdWatts != null) {
                    Text(
                        text = "< ${dto.thresholdWatts} W · ${dto.belowWattsDurationMinutes} min",
                        style = TabularNumeralStyle,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Text(
                        text = timeText,
                        style = typography.headlineSmall.merge(TabularNumeralStyle),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = repeatText,
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Button(
                onClick = onApprove,
                enabled = !isApproved,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Layout.minTouch),
            ) {
                Text(
                    text = if (isApproved) {
                        stringResource(R.string.assistant_schedule_saved)
                    } else {
                        stringResource(R.string.assistant_save_schedule)
                    },
                )
            }
            if (isApproved) {
                TextButton(
                    onClick = onOpenSmart,
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.assistant_view_smart))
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
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = onContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space12),
            verticalArrangement = Arrangement.spacedBy(Layout.space8),
        ) {
            tool.deviceName?.takeIf { it.isNotBlank() }?.let { devTitle ->
                Text(
                    text = devTitle,
                    style = typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(
                        if (isProposalApproved) {
                            stringResource(R.string.assistant_schedule_saved)
                        } else {
                            stringResource(R.string.assistant_save_schedule)
                        },
                    )
                }
            }
            tool.navigationRoute?.let { route ->
                OutlinedButton(
                    onClick = { onNavigateRoute(route) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text(routeButtonLabel(route))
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
