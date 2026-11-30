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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.remoteplus.core.designsystem.RemoteTopBar
import com.remoteplus.core.designsystem.TabularNumeralStyle
import com.remoteplus.core.model.DeviceCapability
import com.remoteplus.core.model.StateConfirmationSource
import com.remoteplus.core.model.UniversalDispatchStatus
import kotlin.math.roundToInt

@Composable
fun SmartBulbRemoteRoute(
    viewModel: SmartBulbRemoteViewModel,
    onBack: () -> Unit,
    onRequestAuth: (reason: String, onVerified: () -> Unit) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    fun guarded(reason: String, block: (Boolean) -> Unit) {
        if (state.device?.appChildLock == true) {
            onRequestAuth(reason) { block(true) }
        } else {
            block(false)
        }
    }

    SmartBulbRemoteScreen(
        state = state,
        onBack = onBack,
        onTogglePower = { guarded("Authenticate to control locked bulb") { viewModel.togglePower(it) } },
        onSetBrightness = { pct -> guarded("Authenticate to dim locked bulb") { viewModel.setBrightness(pct, it) } },
        onSetColorTemp = { kelvin -> guarded("Authenticate to adjust locked bulb") { viewModel.setColorTemp(kelvin, it) } },
        onSetRgb = { hex -> guarded("Authenticate to adjust color on locked bulb") { viewModel.setRgbHex(hex, it) } },
        onRefresh = viewModel::refreshState,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartBulbRemoteScreen(
    state: SmartBulbUiState,
    onBack: () -> Unit,
    onTogglePower: () -> Unit,
    onSetBrightness: (Int) -> Unit,
    onSetColorTemp: (Int) -> Unit,
    onSetRgb: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val device = state.device
    val devState = state.state

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (state.isLoading || device == null) {
                Column(
                    modifier = Modifier
                        .widthIn(max = Layout.maxContentWidth)
                        .fillMaxSize(),
                ) {
                    RemoteTopBar(
                        title = if (state.isLoading) "Loading smart light…" else "Smart light not found.",
                        onBack = onBack,
                        backContentDescription = "Back",
                        modifier = Modifier.padding(
                            horizontal = Layout.screenPadding,
                            vertical = Layout.space8,
                        ),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = Layout.screenPadding, vertical = Layout.space8),
                    ) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                return@BoxWithConstraints
            }

            Column(
                modifier = Modifier
                    .widthIn(max = Layout.maxContentWidth)
                    .fillMaxSize(),
            ) {
                RemoteTopBar(
                    title = device.name,
                    subtitle = "${device.room} · ${device.transportType.label} · ${device.ipAddress}",
                    onBack = onBack,
                    backContentDescription = "Back",
                    actions = { BulbSketch(modifier = Modifier.size(36.dp)) },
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

                if (device.appChildLock) {
                    ReceiptBanner(
                        title = "App Child Lock active",
                        detail = "Changes require local PIN or Biometric unlock.",
                        isPositive = false,
                    )
                }

                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                state.lastResult?.let { res ->
                    ReceiptBanner(
                        title = "Status: ${res.status.name}",
                        detail = res.message,
                        isPositive = res.status == UniversalDispatchStatus.CONFIRMED || res.status == UniversalDispatchStatus.ACKNOWLEDGED,
                    )
                }

                val isOn = devState?.powerOn == true
                val statusLabel = when (devState?.confirmationSource) {
                    StateConfirmationSource.READBACK_CONFIRMED -> "Confirmed"
                    StateConfirmationSource.ACKNOWLEDGED -> "Acknowledged"
                    StateConfirmationSource.SENT_UNVERIFIED -> "Sent (Unverified)"
                    StateConfirmationSource.STALE -> "Stale"
                    else -> "Offline / Unverified"
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = if (isOn) colors.primaryContainer else colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space20),
                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = when (devState?.powerOn) {
                                    true -> "Light: ON"
                                    false -> "Light: OFF"
                                    null -> "Light: Unknown"
                                },
                                style = typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(text = statusLabel, style = typography.labelMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Button(
                                onClick = onTogglePower,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text(if (isOn) "Turn OFF" else "Turn ON")
                            }
                            OutlinedButton(
                                onClick = onRefresh,
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                            ) {
                                Text("Refresh")
                            }
                        }
                    }
                }

                if (DeviceCapability.BRIGHTNESS in device.capabilities) {
                    var brightnessSlider by remember(devState?.brightnessPct) {
                        mutableFloatStateOf((devState?.brightnessPct ?: 80).toFloat())
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Text(
                                text = "Brightness: ${brightnessSlider.roundToInt()}%",
                                style = typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Slider(
                                value = brightnessSlider,
                                onValueChange = { brightnessSlider = it },
                                onValueChangeFinished = { onSetBrightness(brightnessSlider.roundToInt()) },
                                valueRange = 1f..100f,
                            )
                        }
                    }
                }

                if (DeviceCapability.COLOR_TEMP in device.capabilities) {
                    var kelvinSlider by remember(devState?.colorTempKelvin) {
                        mutableFloatStateOf((devState?.colorTempKelvin ?: 4000).toFloat())
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Text(
                                text = "Color Temperature: ${kelvinSlider.roundToInt()}K",
                                style = typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Slider(
                                value = kelvinSlider,
                                onValueChange = { kelvinSlider = it },
                                onValueChangeFinished = { onSetColorTemp(kelvinSlider.roundToInt()) },
                                valueRange = 2700f..6500f,
                            )
                        }
                    }
                }

                if (DeviceCapability.RGB_COLOR in device.capabilities) {
                    val presets = listOf(
                        "Warm Amber" to "FFAA33",
                        "Soft Coral" to "FF6B6B",
                        "Sage" to "6BBF8E",
                        "Sky Blue" to "5B9BD5",
                        "Daylight" to "FFFFFF",
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(Layout.space16),
                            verticalArrangement = Arrangement.spacedBy(Layout.space8),
                        ) {
                            Text("RGB Presets", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                                verticalArrangement = Arrangement.spacedBy(Layout.space8),
                            ) {
                                presets.forEach { (label, hex) ->
                                    FilterChip(
                                        selected = devState?.rgbHex.equals(hex, ignoreCase = true),
                                        onClick = { onSetRgb(hex) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}
