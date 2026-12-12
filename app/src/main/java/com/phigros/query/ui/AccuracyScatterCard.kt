package com.phigros.query.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.data.QueryResult
import com.phigros.query.data.ScoreRecord
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ScatterGold = Color(0xFFE6C56C)

/** 高难高准：定数 ≥ 15 且准度 ≥ 97%。 */
private const val HIGH_DIFF = 15.0
private const val HIGH_ACC = 97.0

/** 越级尝试：定数 ≥ 15 且准度 < 92%。 */
private const val LOW_ACC = 92.0

/**
 * Scatter plot of every played chart: x = chart constant, y = accuracy.
 * Gold rings mark "high level, high accuracy" charts, so overreaching and
 * comfortable ranges are visible at a glance. Tap a dot for its details.
 */
@Composable
internal fun AccuracyScatterCard(
    result: QueryResult,
    glass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val points = remember(result) {
        result.allRecords.filter {
            it.rank != "LEGACY" && it.difficulty > 0.0 && it.accuracy > 0.0
        }
    }
    var selected by remember(points) { mutableStateOf<ScoreRecord?>(null) }

    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateCyan,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "定数 × 准度分布",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text("共 ${points.size} 张", fontSize = 11.sp, color = secondary)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "横轴为谱面定数，纵轴为准度；点按点位查看单谱详情。",
                fontSize = 11.sp,
                color = secondary,
            )
            Spacer(Modifier.height(12.dp))

            if (points.isEmpty()) {
                Text("暂无已游玩的谱面。", fontSize = 12.sp, color = secondary)
            } else {
                ScatterPlot(
                    points = points,
                    selected = selected,
                    onSelect = { selected = it },
                )
                Spacer(Modifier.height(10.dp))
                ScatterLegend()
                Spacer(Modifier.height(8.dp))
                val current = selected
                if (current != null) {
                    SelectedChart(current)
                } else {
                    ScatterSummary(points)
                }
            }
        }
    }
}

@Composable
private fun ScatterPlot(
    points: List<ScoreRecord>,
    selected: ScoreRecord?,
    onSelect: (ScoreRecord?) -> Unit,
) {
    val density = LocalDensity.current
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val xMinRaw = floor(points.minOf { it.difficulty })
    val xMaxRaw = ceil(points.maxOf { it.difficulty })
    val xPad = (((xMaxRaw - xMinRaw) * 0.05).coerceAtLeast(0.2))
    val xMin = (xMinRaw - xPad).coerceAtLeast(0.0)
    val xMax = xMaxRaw + xPad
    val minAcc = points.minOf { it.accuracy }
    val yMin = when {
        minAcc >= 95.0 -> 95.0
        minAcc >= 90.0 -> 90.0
        else -> floor(minAcc / 5.0) * 5.0
    }
    val yMax = 100.0

    val leftPx = with(density) { 34.dp.toPx() }
    val topPx = with(density) { 8.dp.toPx() }
    val rightPx = with(density) { 8.dp.toPx() }
    val bottomPx = with(density) { 18.dp.toPx() }
    val dotRadius = with(density) { 3.dp.toPx() }
    val ringRadius = with(density) { 5.2.dp.toPx() }
    val tapRadius = with(density) { 22.dp.toPx() }
    val labelSize = with(density) { 9.sp.toPx() }
    val textColor = secondary.toArgb()

    fun geometry(width: Int, height: Int) = ScatterGeometry(
        left = leftPx,
        top = topPx,
        width = (width - leftPx - rightPx).coerceAtLeast(1f),
        height = (height - topPx - bottomPx).coerceAtLeast(1f),
        xMin = xMin,
        xMax = xMax,
        yMin = yMin,
        yMax = yMax,
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .onSizeChanged { canvasSize = it }
            .pointerInput(points, xMin, xMax, yMin) {
                detectTapGestures { offset ->
                    val geo = geometry(canvasSize.width, canvasSize.height)
                    var nearest: ScoreRecord? = null
                    var nearestDistance = Float.MAX_VALUE
                    points.forEach { record ->
                        val dx = geo.xOf(record.difficulty) - offset.x
                        val dy = geo.yOf(record.accuracy) - offset.y
                        val distance = sqrt(dx * dx + dy * dy)
                        if (distance < nearestDistance) {
                            nearestDistance = distance
                            nearest = record
                        }
                    }
                    onSelect(if (nearestDistance <= tapRadius) nearest else null)
                }
            },
    ) {
        val geo = geometry(size.width.toInt(), size.height.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = labelSize
            color = textColor
        }

        // Horizontal grid + accuracy labels.
        var accTick = ceil(yMin / 5.0) * 5.0
        while (accTick <= yMax + 0.01) {
            val y = geo.yOf(accTick)
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = androidx.compose.ui.geometry.Offset(geo.left, y),
                end = androidx.compose.ui.geometry.Offset(geo.left + geo.width, y),
                strokeWidth = 1f,
            )
            paint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f", accTick),
                geo.left - 6.dp.toPx(),
                y + labelSize * 0.35f,
                paint,
            )
            accTick += 5.0
        }

        // Vertical grid + constant labels.
        val step = if (xMaxRaw - xMinRaw <= 8) 1 else 2
        var diffTick = xMinRaw
        while (diffTick <= xMaxRaw) {
            val x = geo.xOf(diffTick)
            drawLine(
                color = Color.White.copy(alpha = 0.05f),
                start = androidx.compose.ui.geometry.Offset(x, geo.top),
                end = androidx.compose.ui.geometry.Offset(x, geo.top + geo.height),
                strokeWidth = 1f,
            )
            paint.textAlign = Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f", diffTick),
                x,
                geo.top + geo.height + labelSize * 1.6f,
                paint,
            )
            diffTick += step.toDouble()
        }

        // Dashed divider at 15 so the high-difficulty zone stands out.
        if (HIGH_DIFF in xMin..xMax) {
            val lineX = geo.xOf(HIGH_DIFF)
            drawLine(
                color = ScatterGold.copy(alpha = 0.35f),
                start = androidx.compose.ui.geometry.Offset(lineX, geo.top),
                end = androidx.compose.ui.geometry.Offset(lineX, geo.top + geo.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                ),
            )
        }

        // Points.
        points.forEach { record ->
            val center = androidx.compose.ui.geometry.Offset(
                geo.xOf(record.difficulty),
                geo.yOf(record.accuracy),
            )
            val isHighHigh = record.difficulty >= HIGH_DIFF && record.accuracy >= HIGH_ACC
            drawCircle(
                color = difficultyBadgeColor(record.rank).copy(alpha = 0.88f),
                radius = dotRadius,
                center = center,
            )
            if (isHighHigh) {
                drawCircle(
                    color = ScatterGold,
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }
        }

        // Selected point: white ring plus crosshair.
        selected?.let { record ->
            val center = androidx.compose.ui.geometry.Offset(
                geo.xOf(record.difficulty),
                geo.yOf(record.accuracy),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = androidx.compose.ui.geometry.Offset(geo.left, center.y),
                end = androidx.compose.ui.geometry.Offset(geo.left + geo.width, center.y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                ),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = androidx.compose.ui.geometry.Offset(center.x, geo.top),
                end = androidx.compose.ui.geometry.Offset(center.x, geo.top + geo.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                ),
            )
            drawCircle(
                color = Color.White,
                radius = ringRadius + 1.dp.toPx(),
                center = center,
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * Shared pixel geometry for drawing and hit testing. Kept outside composables
 * so the tap handler uses exactly the same mapping as the Canvas.
 */
private data class ScatterGeometry(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val xMin: Double,
    val xMax: Double,
    val yMin: Double,
    val yMax: Double,
) {
    fun xOf(value: Double): Float =
        left + ((value - xMin) / (xMax - xMin)).toFloat() * width

    fun yOf(value: Double): Float =
        top + (1f - ((value - yMin) / (yMax - yMin)).toFloat()) * height
}

@Composable
private fun ScatterLegend() {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            listOf("EZ", "HD", "IN", "AT").forEach { rank ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(difficultyBadgeColor(rank)),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(rank, fontSize = 10.sp, color = secondary)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LegendItem(ScatterGold, "高难高准（≥15 且 ≥97%）", ring = true)
            LegendItem(ScatterGold.copy(alpha = 0.6f), "15+ 分界线", dashed = true)
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
    ring: Boolean = false,
    dashed: Boolean = false,
) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            ring -> Box(
                Modifier
                    .size(8.dp)
                    .border(1.4.dp, color, CircleShape),
            )
            dashed -> Box(
                Modifier
                    .width(2.dp)
                    .height(9.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(color),
            )
            else -> Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 10.sp, color = secondary)
    }
}

@Composable
private fun ScatterSummary(points: List<ScoreRecord>) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val highHigh = points.count { it.difficulty >= HIGH_DIFF && it.accuracy >= HIGH_ACC }
    val overreach = points.count { it.difficulty >= HIGH_DIFF && it.accuracy < LOW_ACC }
    val highAcc = points.filter { it.difficulty >= HIGH_DIFF }
        .takeIf { it.isNotEmpty() }
        ?.map { it.accuracy }
        ?.average()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row {
            Text("高难高准 $highHigh 张", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = onSurface)
            Spacer(Modifier.weight(1f))
            Text(
                if (highAcc != null) {
                    "15+ 平均准度 ${String.format(Locale.US, "%.2f%%", highAcc)}"
                } else {
                    "暂无 15+ 谱面"
                },
                fontSize = 11.sp,
                color = secondary,
            )
        }
        if (overreach > 0) {
            Spacer(Modifier.height(3.dp))
            Text(
                "其中 $overreach 张准度低于 92%，可作为近期重点提升对象。",
                fontSize = 10.sp,
                color = secondary,
            )
        }
    }
}

@Composable
private fun SelectedChart(record: ScoreRecord) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(difficultyBadgeColor(record.rank)),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                record.songName,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("点击空白取消", fontSize = 9.sp, color = secondary)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${record.rank} ${String.format(Locale.US, "%.1f", record.difficulty)} · " +
                "${record.score} · ${String.format(Locale.US, "%.2f%%", record.accuracy)}",
            fontSize = 11.sp,
            color = secondary,
        )
    }
}
