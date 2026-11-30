package com.remoteplus.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.remoteplus.core.model.EnergyBucket

fun Modifier.tactilePressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val reduced = RemotePlusMotion.isReducedMotionEnabled()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !reduced) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (reduced) 0 else RemotePlusMotion.fastMs),
        label = "pressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun RemoteTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backContentDescription: String = "Back",
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RemotePlusLayout.topBarHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RemotePlusLayout.space4),
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.defaultMinSize(
                    minWidth = RemotePlusLayout.minTouch,
                    minHeight = RemotePlusLayout.minTouch,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = backContentDescription,
                    tint = colors.onSurface,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = if (onBack == null) 0.dp else RemotePlusLayout.space4),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RemotePlusLayout.space4),
            content = actions,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val typography = MaterialTheme.typography
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        trailing?.invoke()
    }
}

@Composable
fun SegmentedToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val reduced = RemotePlusMotion.isReducedMotionEnabled()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(RemotePlusLayout.space4),
            horizontalArrangement = Arrangement.spacedBy(RemotePlusLayout.space4),
        ) {
            options.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                val bg by animateColorAsState(
                    targetValue = if (isSelected) colors.surface else colors.surfaceVariant,
                    animationSpec = tween(durationMillis = if (reduced) 0 else RemotePlusMotion.fastMs),
                    label = "segBg",
                )
                Surface(
                    selected = isSelected,
                    onClick = { onSelect(idx) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = RemotePlusLayout.minTouch)
                        .semantics { role = Role.Tab },
                    shape = MaterialTheme.shapes.small,
                    color = bg,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = RemotePlusLayout.space8),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) colors.primary else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RemotePlusLayout.space8),
    ) {
        Text(
            text = title,
            style = typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.primary,
            modifier = Modifier
                .padding(horizontal = RemotePlusLayout.space4)
                .semantics { heading() },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingText: String? = null,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column(modifier = modifier.fillMaxWidth()) {
        val rowMod = Modifier
            .fillMaxWidth()
            .heightIn(min = RemotePlusLayout.minTouch)
            .let { base -> if (onClick != null) base.clickable(role = Role.Button, onClick = onClick) else base }
            .padding(horizontal = RemotePlusLayout.space16, vertical = RemotePlusLayout.space12)
        Row(
            modifier = rowMod,
            horizontalArrangement = Arrangement.spacedBy(RemotePlusLayout.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (trailingContent != null) {
                trailingContent()
            } else if (!trailingText.isNullOrBlank() || onClick != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RemotePlusLayout.space4),
                ) {
                    if (!trailingText.isNullOrBlank()) {
                        Text(
                            text = trailingText,
                            style = typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (onClick != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = RemotePlusLayout.space16),
                color = colors.outlineVariant.copy(alpha = 0.7f),
            )
        }
    }
}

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
        color = if (isPositive) colors.secondaryContainer.copy(alpha = 0.85f) else colors.tertiaryContainer,
        contentColor = if (isPositive) colors.onSecondaryContainer else colors.onTertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = RemotePlusLayout.space12, vertical = RemotePlusLayout.space10),
            horizontalArrangement = Arrangement.spacedBy(RemotePlusLayout.space10),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = if (isPositive) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = detail,
                    style = typography.bodySmall,
                )
            }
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
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val semanticsModifier = modifier
        .tactilePressScale(interactionSource, enabled)
        .let { base ->
            if (accessibilityLabel != null) base.semantics { contentDescription = accessibilityLabel } else base
        }
    val wrappedClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
    if (emphasized) {
        Button(
            onClick = wrappedClick,
            enabled = enabled,
            interactionSource = interactionSource,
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
            onClick = wrappedClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colors.outlineVariant),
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
        border = BorderStroke(1.dp, colors.outlineVariant),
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
                val baseline = colors.outlineVariant
                Text(
                    text = "${selectedBucket.label} · ${"%.3f".format(selectedBucket.energyKwh)} kWh · Peak ${"%.1f".format(selectedBucket.peakPowerW)} W",
                    style = typography.labelMedium.merge(TabularNumeralStyle),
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
        border = BorderStroke(1.dp, colors.outlineVariant),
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
                val baseline = colors.outlineVariant
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Min ${"%.1f".format(minVal)} $unit", style = typography.labelSmall.merge(TabularNumeralStyle), color = colors.onSurfaceVariant)
                    Text("Peak ${"%.1f".format(maxVal)} $unit", style = typography.labelSmall.merge(TabularNumeralStyle), color = colors.primary)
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
