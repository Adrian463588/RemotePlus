package com.remoteplus.feature.remote

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.BulbSketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.model.UniversalDispatchStatus
import kotlin.math.roundToInt

@Composable
fun DeviceGroupDetailRoute(
    viewModel: DeviceGroupDetailViewModel,
    onBack: () -> Unit,
    onOpenAutomationEditor: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DeviceGroupDetailScreen(
        state = state,
        onBack = onBack,
        onTurnAllOn = { viewModel.setAllPower(true) },
        onTurnAllOff = { viewModel.setAllPower(false) },
        onSetAllBrightness = viewModel::setAllBrightness,
        onCreateGroupSchedule = {
            state.group?.let { onOpenAutomationEditor("group:${it.id}") }
        },
        onDeleteGroup = { viewModel.deleteGroup(onBack) },
    )
}

@Composable
fun DeviceGroupDetailScreen(
    state: DeviceGroupDetailUiState,
    onBack: () -> Unit,
    onTurnAllOn: () -> Unit,
    onTurnAllOff: () -> Unit,
    onSetAllBrightness: (Int) -> Unit,
    onCreateGroupSchedule: () -> Unit,
    onDeleteGroup: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val group = state.group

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

                if (state.isLoading || group == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(if (state.isLoading) "Loading room group…" else "Device group not found.")
                    return@Column
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.name,
                            style = typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "${group.roomName} · ${state.members.size} grouped devices",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    BulbSketch(modifier = Modifier.size(60.dp))
                }

                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                state.lastResult?.let { res ->
                    ReceiptBanner(
                        title = "Group dispatch: ${res.status.name}",
                        detail = res.message,
                        isPositive = res.status == UniversalDispatchStatus.CONFIRMED || res.status == UniversalDispatchStatus.ACKNOWLEDGED,
                    )
                    if (res.childOutcomes.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Column(
                                modifier = Modifier.padding(Layout.space12),
                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                            ) {
                                Text("Per-Device Outcomes", style = typography.labelLarge, fontWeight = FontWeight.Bold)
                                res.childOutcomes.forEach { child ->
                                    Text(
                                        text = "• ${child.deviceName}: ${child.status.name} — ${child.message}",
                                        style = typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space16),
                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                    ) {
                        Text("Master Group Controls", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Button(
                                onClick = onTurnAllOn,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("All ON")
                            }
                            OutlinedButton(
                                onClick = onTurnAllOff,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("All OFF")
                            }
                        }

                        var brightness by remember { mutableFloatStateOf(80f) }
                        Text("Group Brightness: ${brightness.roundToInt()}%", style = typography.bodyMedium)
                        Slider(
                            value = brightness,
                            onValueChange = { brightness = it },
                            onValueChangeFinished = { onSetAllBrightness(brightness.roundToInt()) },
                            valueRange = 1f..100f,
                        )

                        OutlinedButton(
                            onClick = onCreateGroupSchedule,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Schedule Group (e.g. ON 18:00 / OFF 06:00)")
                        }
                    }
                }

                Text("Member Devices (${state.members.size})", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                state.members.forEach { member ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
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
                                Text(member.displayName, style = typography.titleMedium, fontWeight = FontWeight.Bold)
                                val desc = buildString {
                                    append(if (member.online) "Online" else "Offline/Standby")
                                    member.powerOn?.let { append(if (it) " · ON" else " · OFF") }
                                    if (member.locked) append(" · Child Locked")
                                }
                                Text(desc, style = typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onDeleteGroup,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                ) {
                    Text("Delete Room Group", color = colors.error)
                }
            }
        }
    }
}
