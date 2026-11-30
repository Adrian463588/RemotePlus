package com.remoteplus.feature.remote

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.AcSketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.remote.detailResId
import com.remoteplus.core.remote.isTransmitted
import com.remoteplus.core.remote.titleResId

@Composable
fun AcRemoteRoute(
    viewModel: AcRemoteViewModel,
    onBack: () -> Unit,
    onOpenAssistant: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AcRemoteScreen(
        state = state,
        onBack = onBack,
        onPowerToggle = viewModel::togglePower,
        onStepTemp = viewModel::stepTemperature,
        onSelectMode = viewModel::selectMode,
        onSelectFan = viewModel::selectFanSpeed,
        onToggleSwing = viewModel::toggleSwing,
        onOpenAssistant = onOpenAssistant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AcRemoteScreen(
    state: AcRemoteUiState,
    onBack: () -> Unit,
    onPowerToggle: (Boolean) -> Unit,
    onStepTemp: (Int) -> Unit,
    onSelectMode: (AcMode) -> Unit,
    onSelectFan: (AcFanSpeed) -> Unit,
    onToggleSwing: () -> Unit,
    onOpenAssistant: () -> Unit,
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
                    .padding(Layout.space20),
                verticalArrangement = Arrangement.spacedBy(Layout.space16),
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.remote_back))
                }

                when (state) {
                    AcRemoteUiState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    AcRemoteUiState.MissingDevice -> ReceiptBanner(
                        title = stringResource(R.string.remote_back),
                        detail = stringResource(R.string.remote_missing_device),
                        isPositive = false,
                    )
                    is AcRemoteUiState.Ready -> {
                        val d = state.desired
                        Text(
                            text = state.device.name,
                            style = typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "${state.device.brand} · ${d.protocol.label} · ${state.device.room}",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )

                        // Hero AC desired state panel
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Column(
                                modifier = Modifier.padding(Layout.space20),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                AcSketch()
                                Text(
                                    text = "Desired state (appliance state is not verified)",
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                Text(
                                    text = if (d.powerOn) "${d.temperatureC} °C" else "OFF",
                                    style = typography.displayMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${d.mode.labelEn} · Fan: ${d.fanSpeed.labelEn} · Swing: ${if (d.swing) "ON" else "OFF"}",
                                    style = typography.titleSmall,
                                )
                                state.lastPacketHex?.let { hex ->
                                    Text(
                                        text = "Encoded packet + checksum: $hex",
                                        style = typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // Temp stepper + discrete ON/OFF
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            OutlinedButton(
                                onClick = { onStepTemp(-1) },
                                enabled = !state.isSending && d.temperatureC > d.protocol.minTempC,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("- 1°C")
                            }
                            OutlinedButton(
                                onClick = { onStepTemp(+1) },
                                enabled = !state.isSending && d.temperatureC < d.protocol.maxTempC,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("+ 1°C")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Button(
                                onClick = { onPowerToggle(true) },
                                enabled = !state.isSending,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Power ON")
                            }
                            OutlinedButton(
                                onClick = { onPowerToggle(false) },
                                enabled = !state.isSending,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Power OFF")
                            }
                        }

                        Text(text = "Mode", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            AcMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = d.mode == mode && d.powerOn,
                                    enabled = !state.isSending,
                                    onClick = { onSelectMode(mode) },
                                    label = { Text(mode.labelEn) },
                                )
                            }
                        }

                        Text(text = "Fan Speed", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Layout.space8)) {
                            AcFanSpeed.entries.forEach { fan ->
                                FilterChip(
                                    selected = d.fanSpeed == fan && d.powerOn,
                                    enabled = !state.isSending,
                                    onClick = { onSelectFan(fan) },
                                    label = { Text(fan.labelEn) },
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onToggleSwing,
                            enabled = !state.isSending,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text(if (d.swing) "Swing: ON (Tap to turn OFF)" else "Swing: OFF (Tap to turn ON)")
                        }

                        state.errorBanner?.let { err ->
                            ReceiptBanner(title = state.device.name, detail = err, isPositive = false)
                        }

                        state.lastReceipt?.let { receipt ->
                            ReceiptBanner(
                                title = stringResource(R.string.remote_receipt_header, receipt.signalName, stringResource(receipt.receipt.titleResId)),
                                detail = stringResource(receipt.receipt.detailResId),
                                isPositive = receipt.receipt.isTransmitted,
                            )
                        }

                        Button(
                            onClick = onOpenAssistant,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Layout.minTouch),
                        ) {
                            Text("Ask AI Assistant")
                        }
                    }
                }
            }
        }
    }
}
