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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.WaveformEnvelope

/** Deterministic dual-stroke hand-drawn crayon outline without per-frame randomness. */
private fun DrawScope.drawCrayonStroke(
    path: Path,
    inkColor: Color,
    strokeWidth: Float = 2.2f,
) {
    val whisperStroke = Stroke(width = strokeWidth * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val inkStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    translate(0.75f, 0.85f) {
        drawPath(path, inkColor.copy(alpha = 0.22f), style = whisperStroke)
    }
    drawPath(path, inkColor, style = inkStroke)
}

@Composable
fun RemoteSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val body = remember { PathParser().parsePathString("M25 15 L62 10 Q70 10 73 18 L86 84 Q87 91 79 94 L43 101 Q35 101 33 94 L19 26 Q17 17 25 15 Z").toPath() }
    val keys = remember { PathParser().parsePathString("M36 23 L45 22 M56 19 L65 18 M39 78 L47 76 M51 75 L59 73 M63 72 L71 70 M41 85 L49 83 M54 82 L62 80 M66 79 L74 77").toPath() }
    val power = remember { PathParser().parsePathString("M47 60 Q34 54 38 43 Q42 32 54 34 Q66 35 68 46 Q69 56 59 61 Q53 64 47 60 Z M53 40 L55 48 M49 43 Q45 46 47 50 Q49 55 55 54 Q61 53 61 48 Q61 45 58 43").toPath() }
    val waves = remember { PathParser().parsePathString("M76 8 Q83 9 87 16 M81 3 Q91 5 96 14 M86 0 Q98 2 103 11 M14 69 L23 65 M12 75 L24 70 M11 81 L25 75 M92 78 L100 75 M92 84 L102 80").toPath() }
    Canvas(modifier.size(84.dp)) {
        scale(size.width / 104f, size.height / 104f, Offset.Zero) {
            drawPath(body, colors.primaryContainer.copy(alpha = 0.65f))
            drawCrayonStroke(body, colors.onSurface, strokeWidth = 2.2f)
            drawCrayonStroke(keys, colors.onSurface, strokeWidth = 1.7f)
            drawCrayonStroke(power, colors.onSurface, strokeWidth = 1.8f)
            drawCrayonStroke(waves, colors.primary, strokeWidth = 1.8f)
        }
    }
}

@Composable
fun AcSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val unit = remember { PathParser().parsePathString("M12 22 L92 22 Q96 22 96 28 L96 46 Q96 52 90 52 L14 52 Q8 52 8 46 L8 28 Q8 22 12 22 Z M16 42 L88 42").toPath() }
    val flow = remember { PathParser().parsePathString("M26 60 Q22 68 28 74 M52 60 Q48 68 54 74 M78 60 Q74 68 80 74").toPath() }
    Canvas(modifier.size(72.dp, 52.dp)) {
        scale(size.width / 104f, size.height / 82f, Offset.Zero) {
            drawPath(unit, colors.surface)
            drawCrayonStroke(unit, colors.onSurface, strokeWidth = 2.2f)
            drawCrayonStroke(flow, colors.primary, strokeWidth = 2.0f)
        }
    }
}

@Composable
fun RobotSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val head = remember { PathParser().parsePathString("M22 28 Q22 18 32 18 L68 18 Q78 18 78 28 L78 58 Q78 68 68 68 L32 68 Q22 68 22 58 Z M50 18 L50 8 M36 40 L38 40 M62 40 L64 40 M38 54 Q50 60 62 54").toPath() }
    Canvas(modifier.size(44.dp)) {
        scale(size.width / 100f, size.height / 80f, Offset.Zero) {
            drawPath(head, colors.primaryContainer)
            drawCrayonStroke(head, colors.onSurface, strokeWidth = 2.3f)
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
        border = BorderStroke(1.dp, colors.outlineVariant),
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
                val baselineColor = colors.outlineVariant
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
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumeralStyle),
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
    Canvas(modifier.size(44.dp)) {
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(body, colors.surface)
            drawCrayonStroke(body, colors.onSurface, strokeWidth = 2.2f)
            drawPath(ring, colors.primaryContainer)
            drawCrayonStroke(ring, colors.onSurface, strokeWidth = 2.2f)
        }
    }
}

@Composable
fun BulbSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val glass = remember { PathParser().parsePathString("M50 16 Q72 16 72 38 Q72 52 60 60 L60 72 L40 72 L40 60 Q28 52 28 38 Q28 16 50 16 Z M41 78 L59 78 M43 84 L57 84").toPath() }
    val rays = remember { PathParser().parsePathString("M50 4 L50 10 M16 22 L22 26 M84 22 L78 26 M10 42 L18 42 M82 42 L90 42").toPath() }
    Canvas(modifier.size(44.dp)) {
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(glass, colors.tertiaryContainer)
            drawCrayonStroke(glass, colors.onSurface, strokeWidth = 2.2f)
            drawCrayonStroke(rays, colors.primary, strokeWidth = 2.0f)
        }
    }
}

@Composable
fun EnergyHomeSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val house = remember { PathParser().parsePathString("M16 48 L50 18 L84 48 L78 48 L78 82 L22 82 L22 48 Z").toPath() }
    val bolt = remember { PathParser().parsePathString("M54 34 L42 54 L52 54 L46 72 L60 50 L50 50 Z").toPath() }
    Canvas(modifier.size(44.dp)) {
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(house, colors.surface)
            drawCrayonStroke(house, colors.onSurface, strokeWidth = 2.2f)
            drawPath(bolt, colors.primary)
        }
    }
}

@Composable
fun SceneSketch(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val spark = remember { PathParser().parsePathString("M50 14 Q52 44 82 46 Q52 48 50 78 Q48 48 18 46 Q48 44 50 14 Z M76 16 L76 26 M71 21 L81 21").toPath() }
    Canvas(modifier.size(40.dp)) {
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(spark, colors.secondaryContainer)
            drawCrayonStroke(spark, colors.onSurface, strokeWidth = 2.2f)
        }
    }
}

@Composable
fun CategorySketch(
    category: DeviceCategory,
    modifier: Modifier = Modifier.size(38.dp),
) {
    val colors = MaterialTheme.colorScheme
    val bodyPathData = remember(category) {
        when (category) {
            DeviceCategory.MI_TV_BOX -> "M12 18 L82 18 Q86 18 86 22 L86 64 Q86 68 82 68 L12 68 Q8 68 8 64 L8 22 Q8 18 12 18 Z M60 56 L88 56 Q92 56 92 60 L92 80 Q92 84 88 84 L60 84 Q56 84 56 80 L56 60 Q56 56 60 56 Z"
            DeviceCategory.TV -> "M14 22 L86 22 Q90 22 90 26 L90 68 Q90 72 86 72 L14 72 Q10 72 10 68 L10 26 Q10 22 14 22 Z M42 72 L36 84 M58 72 L64 84 M30 84 L70 84"
            DeviceCategory.SET_TOP_BOX -> "M12 40 L88 40 Q92 40 92 45 L92 65 Q92 70 88 70 L12 70 Q8 70 8 65 L8 45 Q8 40 12 40 Z M22 52 L48 52 L48 58 L22 58 Z M70 55 A3 3 0 1 0 76 55 A3 3 0 1 0 70 55"
            DeviceCategory.AC -> "M12 24 L88 24 Q92 24 92 30 L92 48 Q92 54 86 54 L14 54 Q8 54 8 48 L8 30 Q8 24 12 24 Z M16 44 L84 44"
            DeviceCategory.FAN -> "M50 14 A28 28 0 1 0 50 70 A28 28 0 1 0 50 14 Z M50 70 L50 86 M32 86 L68 86"
            DeviceCategory.SMART_BOX -> "M26 28 L74 28 Q82 28 82 36 L82 66 Q82 74 74 74 L26 74 Q18 74 18 66 L18 36 Q18 28 26 28 Z M34 52 L66 52 M46 62 L54 62"
            DeviceCategory.AV_RECEIVER -> "M10 34 L90 34 Q94 34 94 38 L94 68 Q94 72 90 72 L10 72 Q6 72 6 68 L6 38 Q6 34 10 34 Z M20 53 A8 8 0 1 0 36 53 A8 8 0 1 0 20 53 M64 53 A8 8 0 1 0 80 53 A8 8 0 1 0 64 53 M42 46 L58 46"
            DeviceCategory.DVD_BLURAY -> "M10 38 L90 38 Q94 38 94 42 L94 66 Q94 70 90 70 L10 70 Q6 70 6 66 L6 42 Q6 38 10 38 Z M22 48 L64 48 L64 54 L22 54 Z M76 52 A5 5 0 1 0 86 52 A5 5 0 1 0 76 52"
            DeviceCategory.PROJECTOR -> "M14 36 L86 36 Q90 36 90 40 L90 66 Q90 70 86 70 L14 70 Q10 70 10 66 L10 40 Q10 36 14 36 Z M60 53 A11 11 0 1 0 82 53 A11 11 0 1 0 60 53 M20 48 L42 48 M20 56 L36 56"
            DeviceCategory.CHINESE_SATELLITE_TV -> "M24 22 Q20 62 60 66 Q44 40 24 22 Z M44 44 L66 26 M26 78 L58 78 M42 63 L42 78"
            DeviceCategory.CAMERA -> "M16 32 L34 32 L40 22 L60 22 L66 32 L84 32 Q88 32 88 36 L88 74 Q88 78 84 78 L16 78 Q12 78 12 74 L12 36 Q12 32 16 32 Z M36 55 A14 14 0 1 0 64 55 A14 14 0 1 0 36 55"
            DeviceCategory.SOUNDBAR -> "M8 42 L92 42 Q96 42 96 48 L96 60 Q96 66 92 66 L8 66 Q4 66 4 60 L4 48 Q4 42 8 42 Z M20 54 A4 4 0 1 0 28 54 A4 4 0 1 0 20 54 M46 54 A4 4 0 1 0 54 54 A4 4 0 1 0 46 54 M72 54 A4 4 0 1 0 80 54 A4 4 0 1 0 72 54"
            DeviceCategory.HOME_THEATER -> "M28 42 L72 42 L72 72 L28 72 Z M8 24 L22 24 L22 76 L8 76 Z M78 24 L92 24 L92 76 L78 76 Z M42 57 A8 8 0 1 0 58 57 A8 8 0 1 0 42 57"
            DeviceCategory.HDMI_SWITCH -> "M14 38 L86 38 Q90 38 90 42 L90 66 Q90 70 86 70 L14 70 Q10 70 10 66 L10 42 Q10 38 14 38 Z M22 50 L36 50 L33 58 L25 58 Z M44 50 L58 50 L55 58 L47 58 Z M66 50 L80 50 L77 58 L69 58 Z"
            DeviceCategory.LIGHTING -> "M50 12 L50 28 M24 54 Q26 28 50 28 Q74 28 76 54 Z M42 54 Q50 64 58 54"
            DeviceCategory.AIR_PURIFIER -> "M30 14 L70 14 Q74 14 74 20 L74 82 Q74 86 70 86 L30 86 Q26 86 26 82 L26 20 Q26 14 30 14 Z M38 30 L62 30 M38 38 L62 38 M38 46 L62 46"
            DeviceCategory.WATER_HEATER -> "M22 18 L78 18 Q84 18 84 24 L84 68 Q84 74 78 74 L22 74 Q16 74 16 68 L16 24 Q16 18 22 18 Z M40 46 A10 10 0 1 0 60 46 A10 10 0 1 0 40 46"
            DeviceCategory.CUSTOM -> "M34 16 L66 16 Q72 16 72 22 L72 82 Q72 88 66 88 L34 88 Q28 88 28 82 L28 22 Q28 16 34 16 Z M42 36 A8 8 0 1 0 58 36 A8 8 0 1 0 42 36 M40 62 L60 62 M40 72 L52 72"
            DeviceCategory.SMART_PLUG, DeviceCategory.SMART_STRIP -> "M28 26 L72 26 Q78 26 78 32 L78 72 Q78 78 72 78 L28 78 Q22 78 22 72 L22 32 Q22 26 28 26 Z M39 44 A4 4 0 1 0 47 44 M57 44 A4 4 0 1 0 65 44"
            DeviceCategory.SMART_BULB -> "M50 18 Q30 18 30 38 Q30 50 40 58 L40 70 L60 70 L60 58 Q70 50 70 38 Q70 18 50 18 Z M42 78 L58 78"
            DeviceCategory.SMART_SWITCH, DeviceCategory.SMART_CURTAIN -> "M22 20 L78 20 Q84 20 84 26 L84 74 Q84 80 78 80 L22 80 Q16 80 16 74 L16 26 Q16 20 22 20 Z M50 28 L50 72"
            DeviceCategory.SENSOR_TEMP, DeviceCategory.SENSOR_MOTION, DeviceCategory.SENSOR_CONTACT, DeviceCategory.SENSOR_MULTI -> "M26 26 Q50 14 74 26 L74 70 Q50 84 26 70 Z M44 46 A6 6 0 1 0 56 46 A6 6 0 1 0 44 46"
            DeviceCategory.SMART_PUMP -> "M22 44 A24 24 0 1 0 70 44 A24 24 0 1 0 22 44 M46 20 L46 8 L66 8 M70 44 L86 44 L86 64 M20 76 L72 76"
            DeviceCategory.SMART_DOOR_LOCK -> "M30 44 L70 44 Q76 44 76 50 L76 80 Q76 86 70 86 L30 86 Q24 86 24 80 L24 50 Q24 44 30 44 Z M36 44 L36 30 Q36 16 50 16 Q64 16 64 30 L64 44 M46 64 A4 4 0 1 0 54 64 L50 76"
            DeviceCategory.SMART_GARAGE_DOOR, DeviceCategory.SMART_CIRCUIT_BREAKER -> "M14 24 L86 24 L86 82 L14 82 Z M22 38 L78 38 M22 54 L78 54 M22 70 L78 70"
            DeviceCategory.SMART_OVEN -> "M18 22 L82 22 L82 82 L18 82 Z M28 42 L72 42 L72 72 L28 72 Z M32 30 A3 3 0 1 0 38 30 M47 30 A3 3 0 1 0 53 30 M62 30 A3 3 0 1 0 68 30"
            DeviceCategory.SMART_GAS_VALVE, DeviceCategory.EV_CHARGER -> "M26 22 L66 22 Q72 22 72 28 L72 82 L20 82 L20 28 Q20 22 26 22 Z M72 44 L86 44 L86 24 M34 38 L58 38 L58 54 L34 54 Z"
            DeviceCategory.SMART_THERMOSTAT -> "M24 24 Q50 12 76 24 Q88 50 76 76 Q50 88 24 76 Q12 50 24 24 Z M36 50 A14 14 0 1 0 64 50 A14 14 0 1 0 36 50"
            DeviceCategory.ROBOT_VACUUM -> "M20 50 A30 30 0 1 0 80 50 A30 30 0 1 0 20 50 M38 50 A12 12 0 1 0 62 50 A12 12 0 1 0 38 50 M50 24 L50 32"
            DeviceCategory.IOT_GATEWAY, DeviceCategory.SMART_IR_BRIDGE -> "M18 30 L82 30 Q88 30 88 36 L88 74 Q88 80 82 80 L18 80 Q12 80 12 74 L12 36 Q12 30 18 30 Z M32 55 A4 4 0 1 0 40 55 A4 4 0 1 0 32 55 M60 55 A4 4 0 1 0 68 55 A4 4 0 1 0 60 55"
            else -> "M34 16 L66 16 Q72 16 72 22 L72 82 Q72 88 66 88 L34 88 Q28 88 28 82 L28 22 Q28 16 34 16 Z M42 36 A8 8 0 1 0 58 36 A8 8 0 1 0 42 36 M40 62 L60 62 M40 72 L52 72"
        }
    }
    val accentPathData = remember(category) {
        when (category) {
            DeviceCategory.MI_TV_BOX -> "M24 38 L36 38 M24 46 L46 46 M72 68 L76 68"
            DeviceCategory.AC -> "M26 62 Q22 70 28 76 M50 62 Q46 70 52 76 M74 62 Q70 70 76 76"
            DeviceCategory.FAN -> "M50 42 Q64 26 68 40 Q58 46 50 42 Q66 56 52 60 Q46 50 50 42 Q34 56 32 42 Q42 36 50 42"
            DeviceCategory.CHINESE_SATELLITE_TV -> "M68 18 Q80 22 84 34 M74 12 Q88 18 92 32"
            DeviceCategory.LIGHTING -> "M34 68 L30 78 M50 70 L50 82 M66 68 L70 78"
            DeviceCategory.AIR_PURIFIER -> "M36 66 Q50 60 64 66 M36 74 Q50 68 64 74"
            DeviceCategory.WATER_HEATER -> "M32 76 L32 86 M50 76 L50 86 M68 76 L68 86"
            DeviceCategory.PROJECTOR -> "M86 44 L96 38 M86 58 L96 64"
            DeviceCategory.CUSTOM -> "M42 10 Q50 6 58 10 M38 4 Q50 -2 62 4"
            DeviceCategory.SMART_PUMP -> "M40 44 L52 44 M46 38 L46 50 M18 84 Q50 78 82 84"
            DeviceCategory.IOT_GATEWAY -> "M36 20 Q50 10 64 20 M28 12 Q50 -2 72 12"
            else -> ""
        }
    }
    val fillTint = when (category) {
        DeviceCategory.AC, DeviceCategory.AIR_PURIFIER, DeviceCategory.FAN, DeviceCategory.SMART_PLUG, DeviceCategory.SMART_PUMP -> colors.primaryContainer
        DeviceCategory.TV, DeviceCategory.MI_TV_BOX, DeviceCategory.PROJECTOR, DeviceCategory.SET_TOP_BOX, DeviceCategory.CHINESE_SATELLITE_TV, DeviceCategory.SMART_BOX, DeviceCategory.IOT_GATEWAY -> colors.secondaryContainer
        DeviceCategory.LIGHTING, DeviceCategory.WATER_HEATER, DeviceCategory.CAMERA, DeviceCategory.SMART_BULB -> colors.tertiaryContainer
        else -> colors.surfaceVariant
    }
    val bodyPath = remember(bodyPathData) { PathParser().parsePathString(bodyPathData).toPath() }
    val accentPath = remember(accentPathData) {
        if (accentPathData.isBlank()) null else PathParser().parsePathString(accentPathData).toPath()
    }
    Canvas(modifier) {
        scale(size.width / 100f, size.height / 100f, Offset.Zero) {
            drawPath(bodyPath, fillTint)
            drawCrayonStroke(bodyPath, colors.onSurface, strokeWidth = 2.3f)
            accentPath?.let { drawCrayonStroke(it, colors.primary, strokeWidth = 2.0f) }
        }
    }
}

@Composable
fun CurtainPreviewSketch(
    openPct: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val pct = openPct.coerceIn(0, 100)
    Canvas(modifier.size(width = 148.dp, height = 104.dp)) {
        val w = size.width
        val h = size.height
        val pad = w * 0.08f
        val railY = h * 0.14f
        val panelTop = railY + 6f
        val panelH = h * 0.74f
        val spanW = w - pad * 2f

        // Window glass & crossbars behind drapes
        drawRect(
            color = colors.surfaceVariant.copy(alpha = 0.5f),
            topLeft = Offset(pad, panelTop),
            size = Size(spanW, panelH),
        )
        drawLine(colors.outlineVariant, Offset(w / 2f, panelTop), Offset(w / 2f, panelTop + panelH), strokeWidth = 2f)
        drawLine(colors.outlineVariant, Offset(pad, panelTop + panelH / 2f), Offset(w - pad, panelTop + panelH / 2f), strokeWidth = 2f)

        // Left & right drapes shrink proportionally as openPct increases (0% = closed, 100% = parked at edges)
        val closedFraction = (100 - pct) / 100f
        val drapeW = (spanW * 0.49f * closedFraction).coerceAtLeast(spanW * 0.09f)
        val drapeFill = colors.secondaryContainer
        val drapeStroke = colors.onSurface

        // Left drape
        drawRect(drapeFill, Offset(pad, panelTop), Size(drapeW, panelH))
        drawRect(drapeStroke, Offset(pad, panelTop), Size(drapeW, panelH), style = Stroke(width = 2.2f))
        // Right drape
        drawRect(drapeFill, Offset(w - pad - drapeW, panelTop), Size(drapeW, panelH))
        drawRect(drapeStroke, Offset(w - pad - drapeW, panelTop), Size(drapeW, panelH), style = Stroke(width = 2.2f))

        // Vertical pleats
        for (i in 1..2) {
            val offset = drapeW * (i / 3f)
            drawLine(drapeStroke.copy(alpha = 0.35f), Offset(pad + offset, panelTop + 4f), Offset(pad + offset, panelTop + panelH - 4f), 1.5f)
            drawLine(drapeStroke.copy(alpha = 0.35f), Offset(w - pad - drapeW + offset, panelTop + 4f), Offset(w - pad - drapeW + offset, panelTop + panelH - 4f), 1.5f)
        }

        // Curtain rail rod on top
        drawLine(
            color = drapeStroke,
            start = Offset(pad * 0.5f, railY),
            end = Offset(w - pad * 0.5f, railY),
            strokeWidth = 4f,
            cap = StrokeCap.Round,
        )
    }
}
