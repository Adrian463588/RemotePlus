package com.remoteplus.feature.remote

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemoteKeyButton
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.designsystem.RemotePlusTheme
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.TvAction
import com.remoteplus.core.model.TvProfile
import com.remoteplus.core.model.TvSignal
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.IrSendReceipt
import com.remoteplus.core.remote.detailResId
import com.remoteplus.core.remote.isTransmitted
import com.remoteplus.core.remote.titleResId

@Composable
fun TvRemoteRoute(
    viewModel: TvRemoteViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TvRemoteScreen(
        state = state,
        onBack = onBack,
        onSendSignal = viewModel::sendSignal,
    )
}

@Composable
fun TvRemoteScreen(
    state: TvRemoteUiState,
    onBack: () -> Unit,
    onSendSignal: (TvSignal) -> Unit,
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
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                ) {
                    Text(stringResource(R.string.remote_back))
                }

                when (state) {
                    TvRemoteUiState.Loading -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.remote_loading), style = typography.bodyMedium)
                    }
                    TvRemoteUiState.MissingDevice -> ReceiptBanner(
                        title = stringResource(R.string.remote_back),
                        detail = stringResource(R.string.remote_missing_device),
                        isPositive = false,
                    )
                    is TvRemoteUiState.ProfileError -> ReceiptBanner(
                        title = stringResource(R.string.remote_back),
                        detail = stringResource(
                            if (state.bridgeUnavailable) R.string.remote_bridge_error else R.string.remote_profile_error,
                        ),
                        isPositive = false,
                    )
                    is TvRemoteUiState.Ready -> {
                        val profile = state.profile
                        val device = state.device
                        val controlsEnabled = state.activeSignalName == null

                        Column(verticalArrangement = Arrangement.spacedBy(Layout.space4)) {
                            Text(
                                text = device.name,
                                style = typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = stringResource(
                                    R.string.remote_subtitle,
                                    device.brand,
                                    device.model,
                                    device.room,
                                    profile.entry.protocolLabel,
                                ),
                                style = typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }

                        state.activeSignalName?.let { sendingName ->
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = stringResource(R.string.remote_sending, sendingName),
                                style = typography.bodySmall,
                            )
                        }

                        val lastReceipt = state.lastReceipt
                        if (lastReceipt == null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.outline),
                            ) {
                                Text(
                                    text = stringResource(R.string.remote_no_receipt_yet),
                                    style = typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(Layout.space16),
                                )
                            }
                        } else {
                            ReceiptBanner(
                                title = stringResource(
                                    R.string.remote_receipt_header,
                                    lastReceipt.signalName,
                                    stringResource(lastReceipt.receipt.titleResId),
                                ),
                                detail = stringResource(lastReceipt.receipt.detailResId),
                                isPositive = lastReceipt.receipt.isTransmitted,
                            )
                        }

                        val usedSignals = HashSet<String>()
                        PrimaryRowSection(profile, controlsEnabled, usedSignals, onSendSignal)
                        VolumeChannelSection(profile, controlsEnabled, usedSignals, onSendSignal)
                        DpadAndNavSection(profile, controlsEnabled, usedSignals, onSendSignal)
                        NumericKeypadSection(profile, controlsEnabled, usedSignals, onSendSignal)
                        ExtraKeysSection(profile, controlsEnabled, usedSignals, onSendSignal)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryRowSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val actions = listOf(TvAction.POWER, TvAction.INPUT, TvAction.MUTE)
    val signals = actions.mapNotNull { action ->
        profile.findSignal(action)?.also { usedSignals.add(it.name) }
    }
    if (signals.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_primary))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
    ) {
        signals.forEach { signal ->
            val label = actionLabel(signal)
            RemoteKeyButton(
                label = label,
                emphasized = signal.action == TvAction.POWER,
                enabled = enabled,
                onClick = { onSendSignal(signal) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VolumeChannelSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val volUp = profile.findSignal(TvAction.VOL_UP)?.also { usedSignals.add(it.name) }
    val volDown = profile.findSignal(TvAction.VOL_DOWN)?.also { usedSignals.add(it.name) }
    val chUp = profile.findSignal(TvAction.CH_UP)?.also { usedSignals.add(it.name) }
    val chDown = profile.findSignal(TvAction.CH_DOWN)?.also { usedSignals.add(it.name) }

    val volButtons = listOfNotNull(volUp, volDown)
    val chButtons = listOfNotNull(chUp, chDown)
    if (volButtons.isEmpty() && chButtons.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_media))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Layout.space12),
    ) {
        if (volButtons.isNotEmpty()) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                volButtons.forEach { signal ->
                    RemoteKeyButton(
                        label = actionLabel(signal),
                        enabled = enabled,
                        onClick = { onSendSignal(signal) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (chButtons.isNotEmpty()) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                chButtons.forEach { signal ->
                    RemoteKeyButton(
                        label = actionLabel(signal),
                        enabled = enabled,
                        onClick = { onSendSignal(signal) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DpadAndNavSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val up = profile.findSignal(TvAction.UP)?.also { usedSignals.add(it.name) }
    val down = profile.findSignal(TvAction.DOWN)?.also { usedSignals.add(it.name) }
    val left = profile.findSignal(TvAction.LEFT)?.also { usedSignals.add(it.name) }
    val right = profile.findSignal(TvAction.RIGHT)?.also { usedSignals.add(it.name) }
    val ok = profile.findSignal(TvAction.OK)?.also { usedSignals.add(it.name) }

    val navActions = listOf(TvAction.MENU, TvAction.HOME, TvAction.EXIT, TvAction.SETTINGS)
    val navSignals = navActions.mapNotNull { action ->
        profile.findSignal(action)?.also { usedSignals.add(it.name) }
    }

    val hasDpad = listOfNotNull(up, down, left, right, ok).isNotEmpty()
    if (!hasDpad && navSignals.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_dpad))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(Layout.space16),
            verticalArrangement = Arrangement.spacedBy(Layout.space8),
        ) {
            if (hasDpad) {
                if (up != null) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        RemoteKeyButton(
                            label = actionLabel(up),
                            enabled = enabled,
                            onClick = { onSendSignal(up) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
                if (left != null || ok != null || right != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                    ) {
                        DpadSlot(left, enabled, onSendSignal, Modifier.weight(1f))
                        DpadSlot(ok, enabled, onSendSignal, Modifier.weight(1f), emphasized = true)
                        DpadSlot(right, enabled, onSendSignal, Modifier.weight(1f))
                    }
                }
                if (down != null) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        RemoteKeyButton(
                            label = actionLabel(down),
                            enabled = enabled,
                            onClick = { onSendSignal(down) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (navSignals.isNotEmpty()) {
                SignalGridRows(
                    signals = navSignals,
                    columns = 2,
                    enabled = enabled,
                    onSendSignal = onSendSignal,
                )
            }
        }
    }
}

@Composable
private fun DpadSlot(
    signal: TvSignal?,
    enabled: Boolean,
    onSendSignal: (TvSignal) -> Unit,
    modifier: Modifier,
    emphasized: Boolean = false,
) {
    if (signal != null) {
        RemoteKeyButton(
            label = actionLabel(signal),
            emphasized = emphasized,
            enabled = enabled,
            onClick = { onSendSignal(signal) },
            modifier = modifier,
        )
    } else {
        Box(modifier)
    }
}

@Composable
private fun NumericKeypadSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: MutableSet<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val digitActions = listOf(
        TvAction.DIGIT_1, TvAction.DIGIT_2, TvAction.DIGIT_3,
        TvAction.DIGIT_4, TvAction.DIGIT_5, TvAction.DIGIT_6,
        TvAction.DIGIT_7, TvAction.DIGIT_8, TvAction.DIGIT_9,
        TvAction.DIGIT_0,
    )
    val digits = digitActions.mapNotNull { action ->
        profile.findSignal(action)?.also { usedSignals.add(it.name) }
    }
    if (digits.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_digits))
    val oneToNine = digits.filter { it.action != TvAction.DIGIT_0 }
    val zero = digits.firstOrNull { it.action == TvAction.DIGIT_0 }
    Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
        SignalGridRows(
            signals = oneToNine,
            columns = 3,
            enabled = enabled,
            onSendSignal = onSendSignal,
        )
        if (zero != null) {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                RemoteKeyButton(
                    label = actionLabel(zero),
                    enabled = enabled,
                    onClick = { onSendSignal(zero) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ExtraKeysSection(
    profile: TvProfile,
    enabled: Boolean,
    usedSignals: Set<String>,
    onSendSignal: (TvSignal) -> Unit,
) {
    val extras = profile.signals.filterNot { it.name in usedSignals }
    if (extras.isEmpty()) return

    SectionLabel(stringResource(R.string.remote_section_extra))
    SignalGridRows(
        signals = extras,
        columns = 2,
        enabled = enabled,
        onSendSignal = onSendSignal,
    )
}

@Composable
private fun SignalGridRows(
    signals: List<TvSignal>,
    columns: Int,
    enabled: Boolean,
    onSendSignal: (TvSignal) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
        signals.chunked(columns).forEach { rowSignals ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Layout.space8),
            ) {
                rowSignals.forEach { signal ->
                    RemoteKeyButton(
                        label = actionLabel(signal),
                        enabled = enabled,
                        onClick = { onSendSignal(signal) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowSignals.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun actionLabel(signal: TvSignal): String = when (signal.action) {
    TvAction.POWER -> stringResource(R.string.key_power)
    TvAction.INPUT -> stringResource(R.string.key_input)
    TvAction.MUTE -> stringResource(R.string.key_mute)
    TvAction.VOL_UP -> stringResource(R.string.key_vol_up)
    TvAction.VOL_DOWN -> stringResource(R.string.key_vol_down)
    TvAction.CH_UP -> stringResource(R.string.key_ch_up)
    TvAction.CH_DOWN -> stringResource(R.string.key_ch_down)
    TvAction.UP -> stringResource(R.string.key_up)
    TvAction.DOWN -> stringResource(R.string.key_down)
    TvAction.LEFT -> stringResource(R.string.key_left)
    TvAction.RIGHT -> stringResource(R.string.key_right)
    TvAction.OK -> stringResource(R.string.key_ok)
    TvAction.MENU -> stringResource(R.string.key_menu)
    TvAction.HOME -> stringResource(R.string.key_home)
    TvAction.EXIT -> stringResource(R.string.key_exit)
    TvAction.SETTINGS -> stringResource(R.string.key_settings)
    TvAction.SLEEP -> stringResource(R.string.key_sleep)
    TvAction.CAPTION -> stringResource(R.string.key_caption)
    TvAction.DISPLAY -> stringResource(R.string.key_display)
    TvAction.RECALL -> stringResource(R.string.key_recall)
    TvAction.RESET -> stringResource(R.string.key_reset)
    TvAction.V_GUIDE -> stringResource(R.string.key_v_guide)
    TvAction.APP_MENU -> stringResource(R.string.key_app_menu)
    TvAction.ACCOUNT -> stringResource(R.string.key_account)
    TvAction.RECORD -> stringResource(R.string.key_record)
    TvAction.USB -> stringResource(R.string.key_usb)
    TvAction.SATELLITE -> stringResource(R.string.key_satellite)
    TvAction.NETFLIX -> stringResource(R.string.key_netflix)
    TvAction.YOUTUBE -> stringResource(R.string.key_youtube)
    TvAction.PRIME_VIDEO -> stringResource(R.string.key_prime_video)
    TvAction.DISNEY_PLUS -> stringResource(R.string.key_disney_plus)
    TvAction.PAIR_REMOTE -> stringResource(R.string.key_pair_remote)
    TvAction.DIGIT_0 -> "0"
    TvAction.DIGIT_1 -> "1"
    TvAction.DIGIT_2 -> "2"
    TvAction.DIGIT_3 -> "3"
    TvAction.DIGIT_4 -> "4"
    TvAction.DIGIT_5 -> "5"
    TvAction.DIGIT_6 -> "6"
    TvAction.DIGIT_7 -> "7"
    TvAction.DIGIT_8 -> "8"
    TvAction.DIGIT_9 -> "9"
    null -> signal.name.replace('_', ' ')
}

@Preview
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TvRemoteReadyPreview() {
    RemotePlusTheme {
        val sample = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))
        val entry = BundledTvCatalog.STARTER_ENTRIES.first()
        TvRemoteScreen(
            state = TvRemoteUiState.Ready(
                device = PairedDevice(
                    id = 1L,
                    pairingId = "p1",
                    profileId = entry.id,
                    brand = entry.brand,
                    model = entry.model,
                    name = "Living Room TV",
                    room = "Living Room",
                    createdAtEpochMs = 1L,
                ),
                profile = TvProfile(
                    entry = entry,
                    signals = listOf(
                        TvSignal("Power", TvAction.POWER, sample),
                        TvSignal("Input", TvAction.INPUT, sample),
                        TvSignal("Mute", TvAction.MUTE, sample),
                        TvSignal("Vol_up", TvAction.VOL_UP, sample),
                        TvSignal("Vol_dn", TvAction.VOL_DOWN, sample),
                        TvSignal("Ch_next", TvAction.CH_UP, sample),
                        TvSignal("Up", TvAction.UP, sample),
                        TvSignal("Down", TvAction.DOWN, sample),
                        TvSignal("Left", TvAction.LEFT, sample),
                        TvSignal("Right", TvAction.RIGHT, sample),
                        TvSignal("OK", TvAction.OK, sample),
                        TvSignal("Home", TvAction.HOME, sample),
                    ),
                ),
                lastReceipt = RemoteSessionReceipt("Vol_up", IrSendReceipt.SENT_UNVERIFIED),
            ),
            onBack = {},
            onSendSignal = {},
        )
    }
}
