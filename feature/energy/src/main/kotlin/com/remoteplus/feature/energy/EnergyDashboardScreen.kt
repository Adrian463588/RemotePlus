package com.remoteplus.feature.energy

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.remoteplus.core.designsystem.EnergyBarChart
import com.remoteplus.core.designsystem.EnergyHomeSketch
import com.remoteplus.core.designsystem.ReceiptBanner
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.RemoteTimeouts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun EnergyDashboardRoute(
    viewModel: EnergyDashboardViewModel,
    onOpenDevice: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val csv = viewModel.buildExportCsv()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.reportExportStatus("Energy CSV exported locally.")
            }.onFailure { err ->
                viewModel.reportExportStatus("Export failed: ${err.message}")
            }
        }
    }

    EnergyDashboardScreen(
        state = state,
        onSelectPeriod = viewModel::selectPeriod,
        onPreviousPeriod = viewModel::previousPeriod,
        onNextPeriod = viewModel::nextPeriod,
        onRefreshMeters = viewModel::refreshAllMeters,
        onExportCsv = { exportLauncher.launch("remoteplus-energy-${state.selectedPeriod.name.lowercase()}.csv") },
        onOpenDevice = onOpenDevice,
        onOpenSettings = onOpenSettings,
        onDismissBanner = viewModel::dismissBanner,
    )
}

@Composable
fun EnergyDashboardScreen(
    state: EnergyDashboardUiState,
    onSelectPeriod: (EnergyPeriod) -> Unit,
    onRefreshMeters: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenDevice: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    onPreviousPeriod: () -> Unit = {},
    onNextPeriod: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var selectedBucketIndex by remember(state.selectedPeriod, state.periodOffset) { mutableStateOf<Int?>(null) }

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
                            text = "Energy Monitor",
                            style = typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "${state.activeHomeName} · Tariff Rp${"%.0f".format(state.tariffIdrPerKwh)}/kWh",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    EnergyHomeSketch(modifier = Modifier.size(64.dp))
                }

                if (state.isLoading || state.isRefreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                state.statusBanner?.let { msg ->
                    ReceiptBanner(
                        title = "Energy monitor",
                        detail = msg,
                        isPositive = !msg.contains("failed", ignoreCase = true),
                    )
                    TextButton(
                        onClick = onDismissBanner,
                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                    ) {
                        Text("Dismiss")
                    }
                }

                // Period selector & < Prev / Next > navigation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    EnergyPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = state.selectedPeriod == period,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(period.labelEn) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onPreviousPeriod,
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("< Prev")
                    }
                    Text(
                        text = state.periodLabel,
                        style = typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = onNextPeriod,
                        enabled = state.periodOffset < 0,
                        modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Next >")
                    }
                }

                // Hero summary card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space20),
                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                    ) {
                        Text(
                            text = "${"%.3f".format(state.summary.totalKwh)} kWh",
                            style = typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.onPrimaryContainer,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MetricColumn("Current Load", "${"%.1f".format(state.summary.currentLoadWatts)} W")
                            MetricColumn("Peak Load", "${"%.1f".format(state.summary.peakWatts)} W")
                            MetricColumn("Est. Cost", "Rp${"%.0f".format(state.summary.estimatedCostIdr)}")
                        }
                        val sourceNote = buildString {
                            append("Estimated from ")
                            append(if (state.summary.isEstimated) "watt trapezoidal integration" else "device cumulative kWh")
                            append(" · user tariff")
                            if (state.summary.incompleteCoverage) append(" · partial offline gap")
                        }
                        Text(
                            text = sourceNote,
                            style = typography.bodySmall,
                            color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }

                // Bar chart
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(Layout.space16),
                        verticalArrangement = Arrangement.spacedBy(Layout.space12),
                    ) {
                        Text(
                            text = "Consumption (${state.selectedPeriod.labelEn} · ${state.periodLabel})",
                            style = typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        EnergyBarChart(
                            buckets = state.summary.buckets,
                            emptyMessage = "No recorded energy telemetry for this period yet.",
                            selectedIndex = selectedBucketIndex,
                            onSelectBucket = { idx ->
                                selectedBucketIndex = if (selectedBucketIndex == idx) null else idx
                            },
                        )
                    }
                }

                // Action controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Layout.space8),
                ) {
                    Button(
                        onClick = onRefreshMeters,
                        enabled = !state.isRefreshing,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Refresh Meters")
                    }
                    OutlinedButton(
                        onClick = onExportCsv,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = Layout.minTouch),
                    ) {
                        Text("Export CSV")
                    }
                }

                // Per-device breakdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Metered Devices (${state.meteredDevices.size})",
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.defaultMinSize(minWidth = Layout.minTouch, minHeight = Layout.minTouch),
                    ) {
                        Text("Edit Tariff")
                    }
                }

                if (state.meteredDevices.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                    ) {
                        Text(
                            text = "Pair a Tuya LAN metering plug or local power monitor to measure live Watt, Volt, Ampere, and kWh usage.",
                            style = typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(Layout.space16),
                        )
                    }
                } else {
                    val now = System.currentTimeMillis()
                    state.meteredDevices.forEach { row ->
                        val st = row.state
                        val isStale = st?.isStale(now, RemoteTimeouts.TELEMETRY_STALE_MS) != false
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDevice(row.device.id) },
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outline),
                        ) {
                            Column(
                                modifier = Modifier.padding(Layout.space16),
                                verticalArrangement = Arrangement.spacedBy(Layout.space4),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = row.device.name + if (row.device.isSubmeter) " (Submeter)" else "",
                                        style = typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = st?.activePowerW?.let { "${"%.1f".format(it)} W" } ?: "—",
                                        style = typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary,
                                    )
                                }
                                val meta = buildString {
                                    append("${row.device.room} · ${"%.3f".format(row.summary.totalKwh)} kWh · Rp${"%.0f".format(row.summary.estimatedCostIdr)}")
                                    if (row.summary.isEstimated) append(" · est.")
                                    if (st == null || !st.online) append(" · Offline") else if (isStale) append(" · Stale")
                                }
                                Text(
                                    text = meta,
                                    style = typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(Layout.space16))
            }
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}
