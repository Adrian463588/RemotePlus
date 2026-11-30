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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.UniversalActionType

@Composable
fun AutomationEditorRoute(
    viewModel: AutomationEditorViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedDone) {
        if (state.savedDone) onBack()
    }
    AutomationEditorScreen(
        state = state,
        initialTargetId = viewModel.initialTargetId(),
        onBack = onBack,
        onSave = viewModel::saveRule,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationEditorScreen(
    state: EditorUiState,
    initialTargetId: String?,
    onBack: () -> Unit,
    onSave: (
        name: String,
        ruleType: AutomationRuleType,
        hour: Int,
        minute: Int,
        daysMask: Int,
        durationMinutes: Int,
        thresholdWatts: Double?,
        missedRunPolicy: MissedRunPolicy,
        actions: List<AutomationAction>,
    ) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val existing = state.existingRule

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var ruleType by remember(existing?.id) { mutableStateOf(existing?.ruleType ?: AutomationRuleType.SCHEDULE) }
    var hourText by remember(existing?.id) { mutableStateOf((existing?.hour ?: 18).toString()) }
    var minuteText by remember(existing?.id) { mutableStateOf((existing?.minute ?: 0).toString()) }
    var daysMask by remember(existing?.id) { mutableIntStateOf(existing?.daysOfWeekMask ?: 127) }
    var durationText by remember(existing?.id) { mutableStateOf((existing?.durationMinutes ?: 30).toString()) }
    var thresholdText by remember(existing?.id) { mutableStateOf(existing?.thresholdWatts?.toString() ?: "3.0") }
    var missedPolicy by remember(existing?.id) { mutableStateOf(existing?.missedRunPolicy ?: MissedRunPolicy.SKIP_STALE_ON) }

    val selectedActions = remember(existing?.id, state.availableTargets.size) {
        mutableStateListOf<AutomationAction>().apply {
            if (existing != null) {
                addAll(existing.actions)
            } else if (!initialTargetId.isNullOrBlank()) {
                val target = state.availableTargets.firstOrNull { it.universalId == initialTargetId }
                if (target != null) {
                    add(AutomationAction(target.universalId, target.label, UniversalActionType.POWER_ON))
                }
            }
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
                    text = if (existing == null) "New Automation" else "Edit Automation",
                    style = typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )

                if (state.isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                state.error?.let { err ->
                    ReceiptBanner(title = "Validation error", detail = err, isPositive = false)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule name (e.g. Living Room Night Lights)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Rule Type", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    listOf(
                        AutomationRuleType.SCHEDULE,
                        AutomationRuleType.COUNTDOWN,
                        AutomationRuleType.AUTO_OFF,
                        AutomationRuleType.CIRCULATE,
                        AutomationRuleType.OVERCHARGE_CUTOFF,
                        AutomationRuleType.POWER_THRESHOLD,
                    ).forEach { t ->
                        FilterChip(
                            selected = ruleType == t,
                            onClick = { ruleType = t },
                            label = { Text(t.labelEn) },
                        )
                    }
                }

                if (ruleType == AutomationRuleType.SCHEDULE || ruleType == AutomationRuleType.CIRCULATE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { hourText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Hour (0-23)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = minuteText,
                            onValueChange = { minuteText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Minute (0-59)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text("Repeat Days", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        verticalArrangement = Arrangement.spacedBy(Layout.space4),
                    ) {
                        dayLabels.forEachIndexed { idx, label ->
                            val bit = 1 shl idx
                            FilterChip(
                                selected = (daysMask and bit) != 0,
                                onClick = { daysMask = daysMask xor bit },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                if (ruleType == AutomationRuleType.COUNTDOWN || ruleType == AutomationRuleType.AUTO_OFF || ruleType == AutomationRuleType.CIRCULATE) {
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it.filter { c -> c.isDigit() } },
                        label = { Text("Duration (minutes)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (ruleType == AutomationRuleType.OVERCHARGE_CUTOFF || ruleType == AutomationRuleType.POWER_THRESHOLD) {
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Threshold (Watts)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text("Missed Run Policy", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    FilterChip(
                        selected = missedPolicy == MissedRunPolicy.SKIP_STALE_ON,
                        onClick = { missedPolicy = MissedRunPolicy.SKIP_STALE_ON },
                        label = { Text("Skip Stale ON (Safe)") },
                    )
                    FilterChip(
                        selected = missedPolicy == MissedRunPolicy.RUN_IF_WITHIN_15M,
                        onClick = { missedPolicy = MissedRunPolicy.RUN_IF_WITHIN_15M },
                        label = { Text("Run <= 15m lag") },
                    )
                }

                // Multi-device / group actions section
                Text(
                    text = "Actions (${selectedActions.size}) — Devices & Room Groups",
                    style = typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                selectedActions.forEachIndexed { idx, act ->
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
                                Text(act.targetDisplayName, style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                TextButton(
                                    onClick = { selectedActions.removeAt(idx) },
                                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                                ) {
                                    Text("Remove", color = colors.error)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                                listOf(UniversalActionType.POWER_ON, UniversalActionType.POWER_OFF).forEach { op ->
                                    FilterChip(
                                        selected = act.action == op,
                                        onClick = { selectedActions[idx] = act.copy(action = op) },
                                        label = { Text(if (op == UniversalActionType.POWER_ON) "Turn ON" else "Turn OFF") },
                                    )
                                }
                            }
                        }
                    }
                }

                Text("Add Device or Room Group to Rule", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (state.availableTargets.isEmpty()) {
                    Text(
                        text = "Pair a Smart Plug, Smart Bulb, Group, or IR device first before scheduling.",
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        verticalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        state.availableTargets.forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    selectedActions.add(
                                        AutomationAction(target.universalId, target.label, UniversalActionType.POWER_ON),
                                    )
                                },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("+ ${target.label}")
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onSave(
                            name,
                            ruleType,
                            hourText.toIntOrNull() ?: 18,
                            minuteText.toIntOrNull() ?: 0,
                            if (daysMask == 0) 127 else daysMask,
                            durationText.toIntOrNull() ?: 0,
                            thresholdText.toDoubleOrNull(),
                            missedPolicy,
                            selectedActions.toList(),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Save Automation Rule")
                }
            }
        }
    }
}
