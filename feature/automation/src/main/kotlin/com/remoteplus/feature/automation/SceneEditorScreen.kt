package com.remoteplus.feature.automation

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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.UniversalActionType

@Composable
fun SceneEditorRoute(
    viewModel: AutomationEditorViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedDone) {
        if (state.savedDone) onBack()
    }
    SceneEditorScreen(
        state = state,
        onBack = onBack,
        onSaveScene = viewModel::saveScene,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneEditorScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onSaveScene: (name: String, actions: List<AutomationAction>) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val existing = state.existingScene

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    val actions = remember(existing?.id) {
        mutableStateListOf<AutomationAction>().apply {
            if (existing != null) addAll(existing.actions)
        }
    }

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
                    .padding(Layout.space24),
                verticalArrangement = Arrangement.spacedBy(Layout.space16),
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text("Back")
                }

                Text(
                    text = if (existing == null) "New Tap-to-Run Scene" else "Edit Scene",
                    style = typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )

                state.error?.let { err ->
                    ReceiptBanner(title = "Validation error", detail = err, isPositive = false)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Scene name (e.g. Good Night)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Scene Steps (${actions.size})", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                actions.forEachIndexed { idx, act ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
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
                                Text("${idx + 1}. ${act.targetDisplayName}", fontWeight = FontWeight.Bold)
                                TextButton(
                                    onClick = { actions.removeAt(idx) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Remove", color = colors.error)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                listOf(UniversalActionType.POWER_ON, UniversalActionType.POWER_OFF).forEach { op ->
                                    FilterChip(
                                        selected = act.action == op,
                                        onClick = { actions[idx] = act.copy(action = op) },
                                        label = { Text(if (op == UniversalActionType.POWER_ON) "Turn ON" else "Turn OFF") },
                                    )
                                }
                            }
                        }
                    }
                }

                Text("Add Devices or Groups to Scene", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    state.availableTargets.forEach { target ->
                        OutlinedButton(
                            onClick = {
                                actions.add(AutomationAction(target.universalId, target.label, UniversalActionType.POWER_ON))
                            },
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("+ ${target.label}")
                        }
                    }
                }

                Button(
                    onClick = { onSaveScene(name, actions.toList()) },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Save Scene")
                }
            }
        }
    }
}
