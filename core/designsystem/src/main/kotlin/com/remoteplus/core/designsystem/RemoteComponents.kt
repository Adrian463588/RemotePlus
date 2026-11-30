package com.remoteplus.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.remoteplus.core.model.EnergyBucket

@Composable
fun ReceiptBanner(
    title: String,
    detail: String,
    isPositive: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = if (isPositive) colors.secondaryContainer else colors.tertiaryContainer,
        contentColor = if (isPositive) colors.onSecondaryContainer else colors.onTertiaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(RemotePlusLayout.space16),
            verticalArrangement = Arrangement.spacedBy(RemotePlusLayout.space4),
        ) {
            Text(
                text = title,
                style = typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = detail,
                style = typography.bodyMedium,
            )
        }
    }
}

@Composable
fun RemoteKeyButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    accessibilityLabel: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val semanticsModifier = if (accessibilityLabel != null) {
        modifier.semantics { contentDescription = accessibilityLabel }
    } else {
        modifier
    }
    if (emphasized) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = semanticsModifier.defaultMinSize(
                minWidth = RemotePlusLayout.minTouch,
                minHeight = RemotePlusLayout.minTouch,
            ),
        ) {
            Text(
                text = label,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colors.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.surface,
                contentColor = colors.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = semanticsModifier.defaultMinSize(
                minWidth = RemotePlusLayout.minTouch,
                minHeight = RemotePlusLayout.minTouch,
            ),
        ) {
            Text(
                text = label,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun EnergyBarChart(
    buckets: List<EnergyBucket>,
    emptyMessage: String,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    onSelectBucket: ((Int) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.padding(RemotePlusLayout.space16),
            verticalArrangement = Arrangement.spacedBy(RemotePlusLayout.space8),
        ) {
            if (buckets.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else {
                val displayBuckets = buckets.takeLast(12)
                val activeIdx = (selectedIndex ?: displayBuckets.lastIndex).coerceIn(0, displayBuckets.lastIndex)
                val selectedBucket = displayBuckets[activeIdx]
                val maxKwh = (displayBuckets.maxOfOrNull { it.energyKwh } ?: 0.0).coerceAtLeast(0.001)
                val barColor = colors.primaryContainer
                val highlightColor = colors.primary
                val baseline = colors.outline
                Text(
                    text = "${selectedBucket.label} · ${"%.3f".format(selectedBucket.energyKwh)} kWh · Peak ${"%.1f".format(selectedBucket.peakPowerW)} W",
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp)
                        .let { base ->
                            if (onSelectBucket != null) {
                                base.pointerInput(displayBuckets) {
                                    detectTapGestures { offset ->
                                        val slotW = size.width / displayBuckets.size.toFloat()
                                        val tapped = (offset.x / slotW).toInt().coerceIn(0, displayBuckets.lastIndex)
                                        onSelectBucket(tapped)
                                    }
                                }
                            } else {
                                base
                            }
                        }
                        .semantics {
                            contentDescription = "Energy bar chart across ${displayBuckets.size} periods, selected ${selectedBucket.label} ${"%.3f".format(selectedBucket.energyKwh)} kWh"
                        },
                ) {
                    val slotW = size.width / displayBuckets.size.toFloat()
                    val barW = (slotW * 0.56f).coerceAtLeast(8f)
                    val bottomY = size.height - 6f
                    drawLine(baseline, Offset(0f, bottomY), Offset(size.width, bottomY), strokeWidth = 1.2f)
                    displayBuckets.forEachIndexed { idx, b ->
                        val ratio = (b.energyKwh / maxKwh).toFloat().coerceIn(0f, 1f)
                        val barH = (bottomY * 0.88f * ratio).coerceAtLeast(if (b.energyKwh > 0.0) 4f else 1.5f)
                        val x = idx * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = if (idx == activeIdx) highlightColor else barColor,
                            topLeft = Offset(x, bottomY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = displayBuckets.first().label,
                        style = typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (displayBuckets.size > 2) {
                        Text(
                            text = displayBuckets[displayBuckets.size / 2].label,
                            style = typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = displayBuckets.last().label,
                        style = typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun TelemetryTrendChart(
    points: List<Pair<Long, Double>>,
    unit: String = "W",
    emptyMessage: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.padding(RemotePlusLayout.space16),
            verticalArrangement = Arrangement.spacedBy(RemotePlusLayout.space8),
        ) {
            if (points.size < 2) {
                Text(
                    text = emptyMessage,
                    style = typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else {
                val minVal = points.minOf { it.second }
                val maxVal = points.maxOf { it.second }
                val span = (maxVal - minVal).coerceAtLeast(1.0)
                val lineColor = colors.primary
                val baseline = colors.outline
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Min ${"%.1f".format(minVal)} $unit", style = typography.labelSmall, color = colors.onSurfaceVariant)
                    Text("Peak ${"%.1f".format(maxVal)} $unit", style = typography.labelSmall, color = colors.primary)
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .semantics {
                            contentDescription = "Operation telemetry trend chart across ${points.size} points, min ${"%.1f".format(minVal)} $unit, peak ${"%.1f".format(maxVal)} $unit"
                        },
                ) {
                    val bottomY = size.height - 6f
                    val topY = 8f
                    drawLine(baseline, Offset(0f, bottomY), Offset(size.width, bottomY), strokeWidth = 1f)
                    val path = Path()
                    val stepX = size.width / (points.size - 1).coerceAtLeast(1).toFloat()
                    points.forEachIndexed { idx, (_, v) ->
                        val x = idx * stepX
                        val norm = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                        val y = bottomY - (bottomY - topY) * norm
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = lineColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
