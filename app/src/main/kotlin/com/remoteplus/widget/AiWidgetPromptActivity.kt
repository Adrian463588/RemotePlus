package com.remoteplus.widget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.remoteplus.MainActivity
import com.remoteplus.R
import com.remoteplus.RemotePlusContainer
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.rememberPermissionController
import com.remoteplus.core.model.AppLanguage
import com.remoteplus.core.speech.SpeechState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Lightweight translucent overlay prompt launched from [AiAssistantWidgetProvider] so users can
 * dictate or type device commands directly over the Home Screen and see immediate IR/LAN execution results.
 */
class AiWidgetPromptActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val container = RemotePlusContainer.getInstance(applicationContext)
        val executor = DeviceRemoteWidgetProvider.buildExecutor(container)
        val store = WidgetPreferencesStore(applicationContext)
        val speechController = container.createSpeechController(lifecycleScope)

        setContent {
            RemotePlusTheme {
                val colors = MaterialTheme.colorScheme
                val typography = MaterialTheme.typography
                val scope = rememberCoroutineScope()
                val focusRequester = remember { FocusRequester() }
                var draft by remember { mutableStateOf("") }
                var running by remember { mutableStateOf(false) }
                var quickPrompts by remember { mutableStateOf<List<String>>(emptyList()) }
                var isIndonesian by remember { mutableStateOf(false) }
                var resultBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
                val speechState by speechController.state.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) {
                    val lang = runCatching { container.preferencesRepository.preferences.first().language }
                        .getOrDefault(AppLanguage.ENGLISH)
                    isIndonesian = lang == AppLanguage.INDONESIAN
                    quickPrompts = executor.buildQuickPrompts(isIdPreferred = isIndonesian)
                    runCatching { focusRequester.requestFocus() }
                }

                fun submitCommand(text: String) {
                    val clean = text.trim()
                    if (clean.isEmpty() || running) return
                    running = true
                    scope.launch {
                        val res = executor.executeAiPrompt(clean, isIdPreferred = isIndonesian)
                        resultBanner = res.statusText to res.isSuccess
                        draft = ""
                        running = false
                        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            store.setAiFeedback(appWidgetId, clean, res.statusText, res.isSuccess)
                            AiAssistantWidgetProvider.refreshWidget(applicationContext, appWidgetId)
                        } else {
                            AiAssistantWidgetProvider.refreshAll(applicationContext)
                        }
                        res.affectedUniversalId?.let { targetId ->
                            DeviceRemoteWidgetProvider.refreshWidgetsForTarget(applicationContext, targetId)
                        }
                    }
                }

                LaunchedEffect(speechState) {
                    val cur = speechState
                    if (cur is SpeechState.FinalTranscript) {
                        draft = cur.text
                        speechController.clearErrorOrTranscript()
                    }
                }

                val micController = rememberPermissionController(
                    permission = Manifest.permission.RECORD_AUDIO,
                    onGranted = {
                        val lang = if (isIndonesian) AppLanguage.INDONESIAN else AppLanguage.ENGLISH
                        speechController.startListening(lang, preferOffline = true)
                    },
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.36f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { finish() },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = colors.background,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier
                            .widthIn(max = Layout.maxContentWidth)
                            .fillMaxWidth()
                            .imePadding()
                            .navigationBarsPadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {},
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space10),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.widget_ai_overlay_title),
                                    style = typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(Layout.space4)) {
                                    TextButton(onClick = {
                                        startActivity(Intent(this@AiWidgetPromptActivity, MainActivity::class.java))
                                        finish()
                                    }) {
                                        Text(stringResource(R.string.widget_ai_open_app))
                                    }
                                    TextButton(onClick = { finish() }) {
                                        Text(stringResource(R.string.widget_ai_close))
                                    }
                                }
                            }

                            if (running) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            resultBanner?.let { (status, ok) ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (ok) colors.primaryContainer else colors.errorContainer,
                                    border = BorderStroke(1.dp, if (ok) colors.primary else colors.error),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = status,
                                        style = typography.bodyMedium,
                                        color = if (ok) colors.onPrimaryContainer else colors.onErrorContainer,
                                        modifier = Modifier.padding(Layout.space12),
                                    )
                                }
                            }

                            if (quickPrompts.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                    verticalArrangement = Arrangement.spacedBy(Layout.space4),
                                ) {
                                    quickPrompts.forEach { chip ->
                                        AssistChip(
                                            onClick = { submitCommand(chip) },
                                            enabled = !running,
                                            label = { Text(chip, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                        )
                                    }
                                }
                            }

                            val currentSpeech = speechState
                            if (currentSpeech is SpeechState.Listening) {
                                Text(
                                    text = currentSpeech.partialTranscript.ifBlank { "Listening…" },
                                    style = typography.labelMedium,
                                    color = colors.primary,
                                )
                            } else if (currentSpeech is SpeechState.Error) {
                                Text(
                                    text = currentSpeech.detail,
                                    style = typography.labelMedium,
                                    color = colors.error,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val isListening = currentSpeech is SpeechState.Listening
                                Surface(
                                    onClick = {
                                        if (isListening) speechController.stopListening() else micController.request()
                                    },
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
                                                if (isListening) R.string.widget_ai_stop else R.string.widget_ai_speak,
                                            ),
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    placeholder = { Text(stringResource(R.string.widget_ai_overlay_hint)) },
                                    singleLine = true,
                                    enabled = !running,
                                    shape = MaterialTheme.shapes.large,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { submitCommand(draft) }),
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(focusRequester),
                                )

                                Button(
                                    onClick = { submitCommand(draft) },
                                    enabled = !running && draft.isNotBlank(),
                                    contentPadding = PaddingValues(0.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.size(Layout.minTouch),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = stringResource(R.string.widget_ai_send),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.size(Layout.space4))
                        }
                    }
                }
            }
        }
    }
}
