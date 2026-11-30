package com.remoteplus

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.designsystem.RemoteSketch
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.nativebridge.NativeBridgeStatus

@Composable
internal fun DeviceStatusScreen(state: DeviceStatusUiState, onRefresh: () -> Unit) {
    val result = state as? DeviceStatusUiState.Result
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            val useInlineSketch = maxWidth >= Layout.maxContentWidth && maxHeight < Layout.shortWindowHeight
            Column(
                modifier = Modifier.widthIn(max = Layout.maxContentWidth).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(Layout.space24),
                verticalArrangement = Arrangement.spacedBy(Layout.space24),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    Text(
                        text = stringResource(R.string.devices_heading),
                        style = typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.devices_intro),
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                InfraredPanel(result?.infrared, result?.previousWorkPending == true, useInlineSketch, onRefresh)
                Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                    Text(
                        text = stringResource(R.string.empty_title),
                        style = typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.empty_help),
                        style = typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                LocalEnginePanel(result?.nativeBridge)
            }
        }
    }
}

@Composable
private fun InfraredPanel(
    capabilities: IrCapabilities?,
    previousWorkPending: Boolean,
    inlineSketch: Boolean,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val ready = capabilities as? IrCapabilities.Ready
    val checking = capabilities == null
    val title = when (capabilities) {
        null -> R.string.ir_checking
        IrCapabilities.NoEmitter -> R.string.ir_absent
        is IrCapabilities.Ready -> R.string.ir_ready
        is IrCapabilities.Unavailable -> if (capabilities.reason == IrCapabilityFailure.TIMED_OUT) {
            R.string.ir_timeout
        } else {
            R.string.ir_error
        }
    }
    val detail = when (capabilities) {
        null -> R.string.ir_checking_help
        IrCapabilities.NoEmitter -> R.string.ir_absent_help
        is IrCapabilities.Ready -> R.string.ir_ranges
        is IrCapabilities.Unavailable -> capabilities.reason.descriptionId
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (ready != null) colors.primaryContainer else colors.tertiaryContainer,
        contentColor = if (ready != null) colors.onPrimaryContainer else colors.onTertiaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(Layout.space20),
            verticalArrangement = Arrangement.spacedBy(Layout.space12),
        ) {
            if (!inlineSketch) RemoteSketch()
            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space16)) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Layout.space12),
                ) {
                    Text(stringResource(R.string.ir_hardware), style = typography.titleSmall)
                    Text(
                        text = stringResource(title),
                        style = typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                        Text(stringResource(detail), style = typography.bodyMedium)
                        ready?.carrierRanges?.forEach { range ->
                            val label = if (range.minHz == range.maxHz) {
                                stringResource(R.string.ir_single_frequency, range.minHz)
                            } else {
                                stringResource(R.string.ir_range, range.minHz, range.maxHz)
                            }
                            Text(label, style = typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (inlineSketch) RemoteSketch()
            }
            if (checking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (previousWorkPending) Text(stringResource(R.string.previous_check_pending), style = typography.bodyMedium)
            val buttonLabel = when {
                checking -> R.string.refreshing
                previousWorkPending -> R.string.refresh_wait
                else -> R.string.refresh
            }
            Button(
                onClick = onRefresh,
                enabled = !checking && !previousWorkPending,
                modifier = Modifier.heightIn(min = Layout.minTouch),
            ) {
                Text(stringResource(buttonLabel))
            }
        }
    }
}

@get:StringRes
private val IrCapabilityFailure.descriptionId: Int
    get() = when (this) {
        IrCapabilityFailure.SERVICE_UNAVAILABLE -> R.string.ir_error_service
        IrCapabilityFailure.CARRIER_RANGES_UNAVAILABLE -> R.string.ir_error_ranges
        IrCapabilityFailure.ACCESS_DENIED -> R.string.ir_error_access
        IrCapabilityFailure.PLATFORM_ERROR -> R.string.ir_error_platform
        IrCapabilityFailure.TIMED_OUT -> R.string.ir_timeout_detail
    }

@Composable
private fun LocalEnginePanel(status: NativeBridgeStatus?) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val detail = when (status) {
        null -> stringResource(R.string.engine_checking)
        is NativeBridgeStatus.Ready -> stringResource(R.string.engine_ready, status.abiVersion)
        NativeBridgeStatus.LibraryUnavailable -> stringResource(R.string.engine_library_error)
        NativeBridgeStatus.SymbolUnavailable -> stringResource(R.string.engine_symbol_error)
        is NativeBridgeStatus.IncompatibleAbi -> stringResource(R.string.engine_abi_error, status.actualVersion)
        NativeBridgeStatus.AccessDenied -> stringResource(R.string.engine_access_error)
        NativeBridgeStatus.CheckTimedOut -> stringResource(R.string.engine_timeout)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space4),
        ) {
            Text(stringResource(R.string.engine_heading), style = typography.titleSmall)
            Text(detail, style = typography.bodyMedium)
        }
    }
}

@Preview
@Preview(name = "Landscape, Indonesian, 130%", uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "id", fontScale = 1.3f, widthDp = 753, heightDp = 393)
@Preview(name = "Dark, Indonesian, 200%", uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "id", fontScale = 2f, widthDp = 360)
@Composable
private fun NoEmitterPreview() {
    RemotePlusTheme {
        DeviceStatusScreen(DeviceStatusUiState.Result(IrCapabilities.NoEmitter, NativeBridgeStatus.Ready(1))) {}
    }
}

@Preview(widthDp = 840, heightDp = 500)
@Composable
private fun ReadyPreview() {
    RemotePlusTheme {
        val hardware = IrCapabilities.Ready(listOf(CarrierRange(30000, 56000)))
        DeviceStatusScreen(DeviceStatusUiState.Result(hardware, NativeBridgeStatus.Ready(1))) {}
    }
}

@Preview
@Composable
private fun ErrorPreview() {
    RemotePlusTheme {
        val hardware = IrCapabilities.Unavailable(IrCapabilityFailure.SERVICE_UNAVAILABLE)
        DeviceStatusScreen(DeviceStatusUiState.Result(hardware, NativeBridgeStatus.LibraryUnavailable)) {}
    }
}

@Preview
@Composable
private fun CheckingPreview() {
    RemotePlusTheme { DeviceStatusScreen(DeviceStatusUiState.Checking) {} }
}
