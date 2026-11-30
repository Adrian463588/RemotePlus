package com.remoteplus.feature.automation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.model.AutomationAction
import com.remoteplus.core.model.AutomationCondition
import com.remoteplus.core.model.AutomationConditionType
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.AutomationRuleType
import com.remoteplus.core.model.ConditionLogic
import com.remoteplus.core.model.MissedRunPolicy
import com.remoteplus.core.model.SolarEvent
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
        onSave = { n, rt, h, m, dm, dur, tw, mp, acts ->
            viewModel.saveRule(n, rt, h, m, dm, dur, tw, mp, acts)
        },
        onSaveStructured = viewModel::saveFullRule,
        onCheckConflicts = viewModel::checkConflicts,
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
    onSaveStructured: ((AutomationRule) -> Unit)? = null,
    onCheckConflicts: (AutomationRule) -> List<String> = { emptyList() },
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val seed = state.existingRule ?: state.templatePreset
    val seedKey = "${state.existingRule?.id ?: 0L}:${state.templatePreset?.name.orEmpty()}"

    var name by remember(seedKey) { mutableStateOf(seed?.name ?: "") }
    var ruleType by remember(seedKey) { mutableStateOf(seed?.ruleType ?: AutomationRuleType.SCHEDULE) }
    var hourText by remember(seedKey) { mutableStateOf((seed?.hour ?: 18).toString()) }
    var minuteText by remember(seedKey) { mutableStateOf((seed?.minute ?: 0).toString()) }
    var endHourText by remember(seedKey) { mutableStateOf((seed?.endHour ?: 22).toString()) }
    var endMinuteText by remember(seedKey) { mutableStateOf((seed?.endMinute ?: 0).toString()) }
    var daysMask by remember(seedKey) { mutableIntStateOf(seed?.daysOfWeekMask ?: 127) }
    var durationText by remember(seedKey) { mutableStateOf((seed?.durationMinutes ?: 30).toString()) }
    var thresholdText by remember(seedKey) { mutableStateOf(seed?.thresholdWatts?.toString() ?: "3.0") }
    var circOnText by remember(seedKey) { mutableStateOf((seed?.circulateOnMinutes ?: 15).toString()) }
    var circOffText by remember(seedKey) { mutableStateOf((seed?.circulateOffMinutes ?: 15).toString()) }
    var inchingSecText by remember(seedKey) { mutableStateOf((seed?.inchingSeconds ?: 60).toString()) }
    var solarEvent by remember(seedKey) { mutableStateOf(seed?.solarEvent ?: SolarEvent.SUNSET) }
    var solarOffsetText by remember(seedKey) { mutableStateOf((seed?.solarOffsetMinutes ?: 0).toString()) }
    var missedPolicy by remember(seedKey) { mutableStateOf(seed?.missedRunPolicy ?: MissedRunPolicy.SKIP_STALE_ON) }
    var conditionLogic by remember(seedKey) { mutableStateOf(seed?.conditionLogic ?: ConditionLogic.ALL_AND) }

    val selectedConditions = remember(seedKey) {
        mutableStateListOf<AutomationCondition>().apply {
            seed?.conditions?.let(::addAll)
        }
    }
    var newCondType by remember { mutableStateOf(AutomationConditionType.POWER_BELOW) }
    var newCondTargetId by remember(state.availableTargets.size) {
        mutableStateOf(
            state.availableTargets.firstOrNull { it.universalId.startsWith("iot:") }?.universalId.orEmpty(),
        )
    }
    var newCondThresholdText by remember { mutableStateOf("50.0") }
    var newCondPowerExpected by remember { mutableStateOf(true) }

    var delaySecDraft by remember { mutableStateOf("5") }
    var notifyMsgDraft by remember { mutableStateOf("Automation completed") }

    val selectedActions = remember(seedKey, state.availableTargets.size) {
        mutableStateListOf<AutomationAction>().apply {
            if (seed != null && seed.actions.isNotEmpty()) {
                addAll(seed.actions)
            } else if (!initialTargetId.isNullOrBlank()) {
                val target = state.availableTargets.firstOrNull { it.universalId == initialTargetId }
                if (target != null) {
                    add(AutomationAction(target.universalId, target.label, UniversalActionType.POWER_ON))
                }
            }
        }
    }

    val draftRule = AutomationRule(
        id = state.existingRule?.id ?: 0L,
        homeId = 1L,
        name = name,
        ruleType = ruleType,
        hour = (hourText.toIntOrNull() ?: 18).coerceIn(0, 23),
        minute = (minuteText.toIntOrNull() ?: 0).coerceIn(0, 59),
        endHour = (endHourText.toIntOrNull() ?: 22).coerceIn(0, 23),
        endMinute = (endMinuteText.toIntOrNull() ?: 0).coerceIn(0, 59),
        daysOfWeekMask = if (daysMask == 0) 127 else daysMask,
        durationMinutes = (durationText.toIntOrNull() ?: 30).coerceAtLeast(0),
        thresholdWatts = thresholdText.toDoubleOrNull(),
        circulateOnMinutes = (circOnText.toIntOrNull() ?: 15).coerceIn(1, 240),
        circulateOffMinutes = (circOffText.toIntOrNull() ?: 15).coerceIn(1, 240),
        inchingSeconds = (inchingSecText.toIntOrNull() ?: 60).coerceIn(2, 86_400),
        solarEvent = if (ruleType == AutomationRuleType.ASTRONOMICAL) solarEvent else null,
        solarOffsetMinutes = (solarOffsetText.toIntOrNull() ?: 0).coerceIn(-120, 120),
        missedRunPolicy = missedPolicy,
        conditionLogic = conditionLogic,
        conditions = selectedConditions.toList(),
        actions = selectedActions.toList(),
    )
    val conflicts = onCheckConflicts(draftRule)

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
                    title = if (state.existingRule == null) "New Automation" else "Edit Automation",
                    onBack = onBack,
                    backContentDescription = "Back",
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

                if (state.isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                state.error?.let { err ->
                    ReceiptBanner(title = "Validation error", detail = err, isPositive = false)
                }

                if (conflicts.isNotEmpty()) {
                    ReceiptBanner(
                        title = "Schedule Conflict Advisory",
                        detail = conflicts.joinToString("\n"),
                        isPositive = false,
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule name (e.g. Living Room Night Lights)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Step 1: IF Trigger
                Text("1. IF Trigger", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    verticalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    listOf(
                        AutomationRuleType.SCHEDULE,
                        AutomationRuleType.ASTRONOMICAL,
                        AutomationRuleType.RANDOM,
                        AutomationRuleType.CIRCULATE,
                        AutomationRuleType.AUTO_OFF,
                        AutomationRuleType.COUNTDOWN,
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

                if (ruleType == AutomationRuleType.SCHEDULE || ruleType == AutomationRuleType.CIRCULATE || ruleType == AutomationRuleType.RANDOM) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { hourText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Start Hr (0-23)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = minuteText,
                            onValueChange = { minuteText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Min (0-59)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (ruleType == AutomationRuleType.CIRCULATE || ruleType == AutomationRuleType.RANDOM) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            OutlinedTextField(
                                value = endHourText,
                                onValueChange = { endHourText = it.filter(Char::isDigit).take(2) },
                                label = { Text("End Hr (0-23)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = endMinuteText,
                                onValueChange = { endMinuteText = it.filter(Char::isDigit).take(2) },
                                label = { Text("End Min (0-59)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Text("Repeat Days", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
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

                if (ruleType == AutomationRuleType.ASTRONOMICAL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        SolarEvent.entries.forEach { ev ->
                            FilterChip(selected = solarEvent == ev, onClick = { solarEvent = ev }, label = { Text(ev.labelEn) })
                        }
                    }
                    OutlinedTextField(
                        value = solarOffsetText,
                        onValueChange = { v -> solarOffsetText = v.filter { it.isDigit() || it == '-' } },
                        label = { Text("Offset from event (minutes)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (ruleType == AutomationRuleType.CIRCULATE) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedTextField(
                            value = circOnText,
                            onValueChange = { circOnText = it.filter(Char::isDigit) },
                            label = { Text("ON Duration (min)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = circOffText,
                            onValueChange = { circOffText = it.filter(Char::isDigit) },
                            label = { Text("OFF Duration (min)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (ruleType == AutomationRuleType.COUNTDOWN || ruleType == AutomationRuleType.AUTO_OFF) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        OutlinedTextField(
                            value = durationText,
                            onValueChange = { durationText = it.filter(Char::isDigit) },
                            label = { Text("Duration (minutes)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        if (ruleType == AutomationRuleType.AUTO_OFF) {
                            OutlinedTextField(
                                value = inchingSecText,
                                onValueChange = { inchingSecText = it.filter(Char::isDigit) },
                                label = { Text("Inching (seconds)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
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

                // Step 2: Conditions (ALL AND / ANY OR)
                Text("2. Conditions (Optional)", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    ConditionLogic.entries.forEach { logic ->
                        FilterChip(
                            selected = conditionLogic == logic,
                            onClick = { conditionLogic = logic },
                            label = { Text(logic.labelEn) },
                        )
                    }
                }
                selectedConditions.forEachIndexed { idx, cond ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = colors.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(Layout.space8),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${cond.type.labelEn} · ${cond.deviceUniversalId.ifBlank { "Home" }} · ${cond.thresholdValue ?: (if (cond.expectedPowerOn == true) "ON" else "OFF")}",
                                style = typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { selectedConditions.removeAt(idx) },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Remove", color = colors.error)
                            }
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                    AutomationConditionType.entries.forEach { ct ->
                        FilterChip(selected = newCondType == ct, onClick = { newCondType = ct }, label = { Text(ct.labelEn) })
                    }
                }
                if (newCondType == AutomationConditionType.DEVICE_STATE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        FilterChip(selected = newCondPowerExpected, onClick = { newCondPowerExpected = true }, label = { Text("Must be ON") })
                        FilterChip(selected = !newCondPowerExpected, onClick = { newCondPowerExpected = false }, label = { Text("Must be OFF") })
                    }
                } else if (newCondType != AutomationConditionType.TIME_WINDOW) {
                    OutlinedTextField(
                        value = newCondThresholdText,
                        onValueChange = { newCondThresholdText = it.filter { c -> c.isDigit() || c == '.' || c == '-' } },
                        label = { Text("Condition threshold") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedButton(
                    onClick = {
                        selectedConditions.add(
                            AutomationCondition(
                                type = newCondType,
                                deviceUniversalId = newCondTargetId,
                                expectedPowerOn = if (newCondType == AutomationConditionType.DEVICE_STATE) newCondPowerExpected else null,
                                thresholdValue = newCondThresholdText.toDoubleOrNull(),
                            ),
                        )
                    },
                    modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("+ Add Condition")
                }

                // Step 3: THEN Actions
                Text(
                    text = "3. THEN Actions (${selectedActions.size}) — Devices, Groups, Delay & Scenes",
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
                        Column(modifier = Modifier.padding(Layout.space12), verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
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
                            when (act.action) {
                                UniversalActionType.DELAY_SECONDS -> {
                                    Text("Wait ${act.intParam ?: 5} seconds before next action", style = typography.bodySmall)
                                }
                                UniversalActionType.TRIGGER_SCENE -> {
                                    Text("Trigger Tap-to-Run scene (${act.targetUniversalId})", style = typography.bodySmall)
                                }
                                UniversalActionType.SEND_LOCAL_NOTIFICATION -> {
                                    Text("Local Alert: ${act.strParam.orEmpty()}", style = typography.bodySmall)
                                }
                                else -> {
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
                    }
                }

                Text("Add Device or Room Group Action", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (state.availableTargets.isEmpty()) {
                    Text(
                        text = "Pair a Smart Plug, Smart Bulb, Group, or IR device first before scheduling.",
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        state.availableTargets.forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    selectedActions.add(AutomationAction(target.universalId, target.label, UniversalActionType.POWER_ON))
                                },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("+ ${target.label}")
                            }
                        }
                    }
                }

                Text("Flow Utilities (Delay / Scene / Local Alert)", style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = delaySecDraft,
                        onValueChange = { delaySecDraft = it.filter(Char::isDigit) },
                        label = { Text("Delay (s)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val sec = (delaySecDraft.toIntOrNull() ?: 5).coerceIn(1, 300)
                            selectedActions.add(AutomationAction("system:delay", "Delay ${sec}s", UniversalActionType.DELAY_SECONDS, intParam = sec))
                        },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("+ Delay")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space8), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = notifyMsgDraft,
                        onValueChange = { notifyMsgDraft = it },
                        label = { Text("Local alert message") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val cleanMsg = notifyMsgDraft.trim().ifEmpty { "Automation alert" }
                            selectedActions.add(
                                AutomationAction("system:notify", "Local Alert", UniversalActionType.SEND_LOCAL_NOTIFICATION, strParam = cleanMsg),
                            )
                        },
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("+ Notify")
                    }
                }
                if (state.availableScenes.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                        state.availableScenes.forEach { sc ->
                            OutlinedButton(
                                onClick = {
                                    selectedActions.add(
                                        AutomationAction("scene:${sc.id}", "Scene: ${sc.name}", UniversalActionType.TRIGGER_SCENE),
                                    )
                                },
                                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("+ Scene: ${sc.name}")
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (onSaveStructured != null) {
                            onSaveStructured(draftRule)
                        } else {
                            onSave(
                                draftRule.name,
                                draftRule.ruleType,
                                draftRule.hour,
                                draftRule.minute,
                                draftRule.daysOfWeekMask,
                                draftRule.durationMinutes,
                                draftRule.thresholdWatts,
                                draftRule.missedRunPolicy,
                                draftRule.actions,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Save Automation Rule")
                }
                Spacer(modifier = Modifier.height(Layout.space16))
                }
            }
        }
    }
}
