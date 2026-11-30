package com.remoteplus.feature.automation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.SceneSketch
import com.remoteplus.core.model.AutomationRule

@Composable
fun SmartHubRoute(
    viewModel: SmartHubViewModel,
    onCreateAutomation: () -> Unit,
    onEditAutomation: (Long) -> Unit,
    onCreateScene: () -> Unit,
    onEditScene: (Long) -> Unit,
    onApplyTemplate: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SmartHubScreen(
        state = state,
        onRunScene = viewModel::runScene,
        onToggleRule = viewModel::toggleRule,
        onDeleteRule = viewModel::deleteRule,
        onDeleteScene = viewModel::deleteScene,
        onClearLogs = viewModel::clearLogs,
        onDismissBanner = viewModel::dismissBanner,
        onCreateAutomation = onCreateAutomation,
        onEditAutomation = onEditAutomation,
        onCreateScene = onCreateScene,
        onEditScene = onEditScene,
        onApplyTemplate = onApplyTemplate,
    )
}

@Composable
fun SmartHubScreen(
    state: SmartHubUiState,
    onRunScene: (Long) -> Unit,
    onToggleRule: (AutomationRule, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onDeleteScene: (Long) -> Unit,
    onClearLogs: () -> Unit,
    onDismissBanner: () -> Unit,
    onCreateAutomation: () -> Unit,
    onEditAutomation: (Long) -> Unit,
    onCreateScene: () -> Unit,
    onEditScene: (Long) -> Unit,
    onApplyTemplate: (String) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart Automation",
                            style = typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Tap-to-Run scenes, room schedules, countdowns, & overcharge protection.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    SceneSketch(modifier = Modifier.size(64.dp))
                }

                if (state.isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                state.bannerMessage?.let { msg ->
                    ReceiptBanner(title = "Smart Automation", detail = msg, isPositive = true)
                    TextButton(
                        onClick = onDismissBanner,
                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                    ) {
                        Text("Dismiss")
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surfaceVariant,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    val alarmText = if (state.canScheduleExactAlarms) {
                        "Exact local alarms: Ready. Phone-powered or force-stopped schedules cannot run while this phone is turned off."
                    } else {
                        "Exact alarm permission disabled: Android may batch schedules via 15-min WorkManager fallback unless granted in Settings."
                    }
                    Text(
                        text = alarmText,
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(Layout.space12),
                    )
                }

                // Quick Creation Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    Button(
                        onClick = onCreateAutomation,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("+ Automation")
                    }
                    OutlinedButton(
                        onClick = onCreateScene,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("+ Tap-to-Run")
                    }
                }

                // Tap-to-Run Scenes
                Text(
                    text = "Tap-to-Run Scenes (${state.scenes.size})",
                    style = typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (state.scenes.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Text(
                            text = "No Tap-to-Run scenes yet. Group bulbs, smart plugs, and IR remotes into one-tap presets.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(Layout.space16),
                        )
                    }
                } else {
                    state.scenes.forEach { scene ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditScene(scene.id) },
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Row(
                                modifier = Modifier.padding(Layout.space16),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scene.name, style = typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${scene.actions.size} actions · Tap card to edit",
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(Layout.space4)) {
                                    Button(
                                        onClick = { onRunScene(scene.id) },
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    ) {
                                        Text("Run")
                                    }
                                    TextButton(
                                        onClick = { onDeleteScene(scene.id) },
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    ) {
                                        Text("Del", color = colors.error)
                                    }
                                }
                            }
                        }
                    }
                }

                // Recommended Local Templates
                Text(
                    text = "Recommended Local Templates",
                    style = typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                val templates = listOf(
                    Triple("evening_lights", "Evening Living Room Lights", "Daily 18:00 · Turn ON room bulbs or group"),
                    Triple("sunset_porch", "Sunset Porch / Room Lamp", "Astronomical Sunset · Local offline solar calc"),
                    Triple("charger_cutoff", "Overcharge Cutoff Protection", "< 3W for 40m · Auto turn OFF charger plug"),
                    Triple("pump_safety", "Safe Water Pump Timer", "Inching 15m auto-OFF · Prevents dry run"),
                )
                templates.forEach { (key, title, subtitle) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onApplyTemplate(key) },
                        shape = MaterialTheme.shapes.medium,
                        color = colors.secondaryContainer,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Row(
                            modifier = Modifier.padding(Layout.space12),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(subtitle, style = typography.bodySmall, color = colors.onSecondaryContainer.copy(alpha = 0.85f))
                            }
                            TextButton(
                                onClick = { onApplyTemplate(key) },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Use")
                            }
                        }
                    }
                }

                // Automation Rules
                Text(
                    text = "Schedules & Rules (${state.rules.size})",
                    style = typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (state.rules.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Text(
                            text = "No schedules yet. Automate room bulb groups (e.g. 18:00 ON / 06:00 OFF) or smart plug timers.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(Layout.space16),
                        )
                    }
                } else {
                    state.rules.forEach { rule ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditAutomation(rule.id) },
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Row(
                                modifier = Modifier.padding(Layout.space16),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                                    Text(rule.name, style = typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val desc = buildString {
                                        append(rule.ruleType.labelEn)
                                        append(" · ${"%02d:%02d".format(rule.hour, rule.minute)}")
                                        append(" · ${rule.actions.size} target(s)")
                                        rule.thresholdWatts?.let { append(" · ${"%.1f".format(it)}W") }
                                    }
                                    Text(desc, style = typography.bodySmall, color = colors.onSurfaceVariant)
                                    TextButton(
                                        onClick = { onDeleteRule(rule.id) },
                                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                    ) {
                                        Text("Delete", color = colors.error)
                                    }
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { checked -> onToggleRule(rule, checked) },
                                )
                            }
                        }
                    }
                }

                // Execution Logs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Execution Log (${state.logs.size})",
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (state.logs.isNotEmpty()) {
                        TextButton(
                            onClick = onClearLogs,
                            modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Clear")
                        }
                    }
                }
                if (state.logs.isEmpty()) {
                    Text(
                        text = "No scene or schedule executions recorded yet.",
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    state.logs.take(12).forEach { log ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Column(modifier = Modifier.padding(Layout.space12)) {
                                Text(
                                    text = "${log.targetSummary} · ${log.status}",
                                    style = typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${log.actionSummary} — ${log.detail}",
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
