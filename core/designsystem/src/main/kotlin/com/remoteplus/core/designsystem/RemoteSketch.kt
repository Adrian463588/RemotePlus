package com.remoteplus.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.remoteplus.core.model.WaveformEnvelope

@Composable
fun RemoteSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val body = remember { PathParser().parsePathString("M25 15 L62 10 Q70 10 73 18 L86 84 Q87 91 79 94 L43 101 Q35 101 33 94 L19 26 Q17 17 25 15 Z").toPath() }
    val keys = remember { PathParser().parsePathString("M36 23 L45 22 M56 19 L65 18 M39 78 L47 76 M51 75 L59 73 M63 72 L71 70 M41 85 L49 83 M54 82 L62 80 M66 79 L74 77").toPath() }
    val power = remember { PathParser().parsePathString("M47 60 Q34 54 38 43 Q42 32 54 34 Q66 35 68 46 Q69 56 59 61 Q53 64 47 60 Z M53 40 L55 48 M49 43 Q45 46 47 50 Q49 55 55 54 Q61 53 61 48 Q61 45 58 43").toPath() }
    val waves = remember { PathParser().parsePathString("M76 8 Q83 9 87 16 M81 3 Q91 5 96 14 M86 0 Q98 2 103 11 M14 69 L23 65 M12 75 L24 70 M11 81 L25 75 M92 78 L100 75 M92 84 L102 80").toPath() }
    Canvas(modifier.size(104.dp)) {
        val pen = Stroke(width = 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 104f, size.height / 104f, Offset.Zero) {
            drawPath(body, colors.background)
            drawPath(body, colors.onSurface, style = Stroke(width = 2f, cap = pen.cap, join = pen.join))
            drawPath(keys, colors.onSurface, style = pen)
            drawPath(power, colors.onSurface, style = pen)
            drawPath(waves, colors.primary, style = pen)
        }
    }
}

@Composable
fun AcSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val unit = remember { PathParser().parsePathString("M12 22 L92 22 Q96 22 96 28 L96 46 Q96 52 90 52 L14 52 Q8 52 8 46 L8 28 Q8 22 12 22 Z M16 42 L88 42").toPath() }
    val flow = remember { PathParser().parsePathString("M26 60 Q22 68 28 74 M52 60 Q48 68 54 74 M78 60 Q74 68 80 74").toPath() }
    Canvas(modifier.size(96.dp, 68.dp)) {
        val pen = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 104f, size.height / 82f, Offset.Zero) {
            drawPath(unit, colors.surface)
            drawPath(unit, colors.onSurface, style = pen)
            drawPath(flow, colors.primary, style = Stroke(width = 2f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun RobotSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val head = remember { PathParser().parsePathString("M22 28 Q22 18 32 18 L68 18 Q78 18 78 28 L78 58 Q78 68 68 68 L32 68 Q22 68 22 58 Z M50 18 L50 8 M36 40 L38 40 M62 40 L64 40 M38 54 Q50 60 62 54").toPath() }
    Canvas(modifier.size(72.dp)) {
        val pen = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 100f, size.height / 80f, Offset.Zero) {
            drawPath(head, colors.primaryContainer)
            drawPath(head, colors.onSurface, style = pen)
        }
    }
}

@Composable
fun WaveformPreviewCanvas(
    envelope: WaveformEnvelope?,
    caption: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.padding(RemotePlusLayout.space12),
            verticalArrangement = Arrangement.spacedBy(RemotePlusLayout.space8),
        ) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (envelope == null || envelope.totalDurationUs <= 0L) {
                Text(
                    text = "No encoded waveform frame yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else {
                val markColor = colors.primary
                val spaceColor = colors.secondaryContainer
                val baselineColor = colors.outline
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                ) {
                    val totalUs = envelope.totalDurationUs.toFloat().coerceAtLeast(1f)
                    val highY = size.height * 0.16f
                    val lowY = size.height * 0.82f
                    drawLine(baselineColor, Offset(0f, lowY), Offset(size.width, lowY), strokeWidth = 1f)
                    for (pulse in envelope.pulses) {
                        val x = (pulse.startUs.toFloat() / totalUs) * size.width
                        val w = ((pulse.durationUs.toFloat() / totalUs) * size.width).coerceAtLeast(1.5f)
                        if (pulse.isMark) {
                            drawRect(
                                color = markColor,
                                topLeft = Offset(x, highY),
                                size = Size(w, lowY - highY),
                            )
                        } else {
                            drawRect(
                                color = spaceColor,
                                topLeft = Offset(x, lowY - 6f),
                                size = Size(w, 6f),
                            )
                        }
                    }
                }
        Text(
                    text = "${envelope.carrierHz} Hz · ${envelope.pulses.size} pulses · ${envelope.totalDurationUs} µs (Encoded preview · Not measured physically)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun PlugSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val body = remember { PathParser().parsePathString("M22 18 L78 18 Q84 18 84 24 L84 78 Q84 84 78 84 L22 84 Q16 84 16 78 L16 24 Q16 18 22 18 Z").toPath() }
    val ring = remember { PathParser().parsePathString("M50 30 Q68 30 68 50 Q68 70 50 70 Q32 70 32 50 Q32 30 50 30 Z M41 48 L43 48 M57 48 L59 48 M50 32 L50 37 M50 63 L50 68").toPath() }
    Canvas(modifier.size(64.dp)) {
        val pen = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(body, colors.surface)
            drawPath(body, colors.onSurface, style = pen)
            drawPath(ring, colors.primaryContainer)
            drawPath(ring, colors.onSurface, style = pen)
        }
    }
}

@Composable
fun BulbSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val glass = remember { PathParser().parsePathString("M50 16 Q72 16 72 38 Q72 52 60 60 L60 72 L40 72 L40 60 Q28 52 28 38 Q28 16 50 16 Z M41 78 L59 78 M43 84 L57 84").toPath() }
    val rays = remember { PathParser().parsePathString("M50 4 L50 10 M16 22 L22 26 M84 22 L78 26 M10 42 L18 42 M82 42 L90 42").toPath() }
    Canvas(modifier.size(64.dp)) {
        val pen = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(glass, colors.tertiaryContainer)
            drawPath(glass, colors.onSurface, style = pen)
            drawPath(rays, colors.primary, style = Stroke(width = 2f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun EnergyHomeSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val house = remember { PathParser().parsePathString("M16 48 L50 18 L84 48 L78 48 L78 82 L22 82 L22 48 Z").toPath() }
    val bolt = remember { PathParser().parsePathString("M54 34 L42 54 L52 54 L46 72 L60 50 L50 50 Z").toPath() }
    Canvas(modifier.size(64.dp)) {
        val pen = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(house, colors.surface)
            drawPath(house, colors.onSurface, style = pen)
            drawPath(bolt, colors.primary)
        }
    }
}

@Composable
fun SceneSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val spark = remember { PathParser().parsePathString("M50 14 Q52 44 82 46 Q52 48 50 78 Q48 48 18 46 Q48 44 50 14 Z M76 16 L76 26 M71 21 L81 21").toPath() }
    Canvas(modifier.size(52.dp)) {
        val pen = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(spark, colors.secondaryContainer)
            drawPath(spark, colors.onSurface, style = pen)
        }
    }
}
