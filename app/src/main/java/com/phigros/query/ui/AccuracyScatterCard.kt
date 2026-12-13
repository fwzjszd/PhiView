package com.phigros.query.ui

import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.data.QueryResult
import com.phigros.query.data.ScoreAnalysisReport
import com.phigros.query.data.ScoreRecord
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ScatterGold = Color(0xFFE6C56C)

/** 高难谱面：定数 ≥ 15。 */
private const val HIGH_DIFF = 15.0

/** 越级线：准度低于 98.5% 视为越级，不建议优先推分。 */
private const val PASS_ACC = 98.5

/** 绿色安全区起点。 */
private const val SAFE_ACC = 99.0

private val ZoneRed = Color(0xFFE8556D)
private val ZoneYellow = Color(0xFFE6C56C)
private val ZoneGreen = Color(0xFF4CC38A)

/**
 * Scatter plot of every played chart: x = chart constant, y = accuracy.
 * Gold rings mark the three charts recommended for pushing score, so the best
 * next targets are visible at a glance. Tap a dot for its details.
 */
@Composable
internal fun AccuracyScatterCard(
    result: QueryResult,
    report: ScoreAnalysisReport,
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
    val recommended = remember(report) {
        report.pushCandidates.map { it.songName to it.rank }.toSet()
    }
    var selected by remember(points) { mutableStateOf<List<ScoreRecord>>(emptyList()) }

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
                "横轴为谱面定数，纵轴为准度；98.5% 以下为越级区，金圈为推荐推分的三张谱面。",
                fontSize = 11.sp,
                color = secondary,
            )
            Spacer(Modifier.height(12.dp))

            if (points.isEmpty()) {
                Text("暂无已游玩的谱面。", fontSize = 12.sp, color = secondary)
            } else {
                ScatterPlot(
                    points = points,
                    recommended = recommended,
                    selected = selected,
                    onSelect = { selected = it },
                )
                Spacer(Modifier.height(10.dp))
                ScatterLegend()
                Spacer(Modifier.height(8.dp))
                val current = selected
                if (current.isNotEmpty()) {
                    SelectedCharts(current)
                } else {
                    ScatterSummary(points, report.pushCandidates.map { it.songName })
                }
            }
        }
    }
}

@Composable
private fun ScatterPlot(
    points: List<ScoreRecord>,
    recommended: Set<Pair<String, String>>,
    selected: List<ScoreRecord>,
    onSelect: (List<ScoreRecord>) -> Unit,
) {
    val density = LocalDensity.current
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val onSurfaceColor = MiuixTheme.colorScheme.onSurface
    // Charts sharing the same constant and accuracy collapse into one stack so a
    // single dot can stand for several songs.
    val stacks = remember(points) {
        points.groupBy { it.difficulty to it.accuracy }.values.toList()
    }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    val xMinRaw = floor(points.minOf { it.difficulty })
    val xPad = (((ceil(points.maxOf { it.difficulty }) - xMinRaw) * 0.05).coerceAtLeast(0.2))
    // Keep a safe ring around the data so edge ticks never sit exactly on the frame.
    val xMin = xMinRaw - xPad
    // The hardest chart in the game is 18.0, so the axis tops out at 18.5.
    val xMax = maxOf(18.5, ceil(points.maxOf { it.difficulty }))
    val minAcc = points.minOf { it.accuracy }
    val yFloor = when {
        minAcc >= 95.0 -> 95.0
        minAcc >= 90.0 -> 90.0
        else -> floor(minAcc / 5.0) * 5.0
    }
    // The extra half-percent on both ends means 0% and 100% labels and dots are
    // drawn inside the frame instead of flickering on its border.
    val yMin = yFloor - 0.5
    val yMax = 100.5

    val leftPx = with(density) { 34.dp.toPx() }
    val topPx = with(density) { 8.dp.toPx() }
    val rightPx = with(density) { 8.dp.toPx() }
    val bottomPx = with(density) { 18.dp.toPx() }
    val dotRadius = with(density) { 3.dp.toPx() }
    val ringRadius = with(density) { 5.2.dp.toPx() }
    val tapRadius = with(density) { 22.dp.toPx() }
    val labelSize = with(density) { 9.sp.toPx() }
    val textColor = secondary.toArgb()
    val nameColor = onSurfaceColor.toArgb()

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

    /** Keeps the zoomed content covering the plot instead of drifting away. */
    fun clampPan(raw: Offset, scale: Float): Offset {
        if (canvasSize.width == 0 || canvasSize.height == 0) return raw
        val geo = geometry(canvasSize.width, canvasSize.height)
        val maxX = (scale - 1f) * geo.width * 0.5f
        val maxY = (scale - 1f) * geo.height * 0.5f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    Column {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .onSizeChanged { canvasSize = it }
            .pointerInput(points, xMin, xMax, yMin) {
                detectTapGestures(
                    onDoubleTap = {
                        zoom = 1f
                        pan = Offset.Zero
                        onSelect(emptyList())
                    },
                    onTap = { offset ->
                        val geo = geometry(canvasSize.width, canvasSize.height)
                        val baseX = geo.centerX() + (offset.x - geo.centerX() - pan.x) / zoom
                        val baseY = geo.centerY() + (offset.y - geo.centerY() - pan.y) / zoom
                        var nearest: List<ScoreRecord>? = null
                        var nearestDistance = Float.MAX_VALUE
                        stacks.forEach { stack ->
                            val record = stack.first()
                            val dx = geo.xOf(record.difficulty) - baseX
                            val dy = geo.yOf(record.accuracy) - baseY
                            val distance = sqrt(dx * dx + dy * dy)
                            if (distance < nearestDistance) {
                                nearestDistance = distance
                                nearest = stack
                            }
                        }
                        val threshold = tapRadius / zoom
                        onSelect(if (nearestDistance <= threshold) nearest.orEmpty() else emptyList())
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, panChange, zoomChange, _ ->
                    val previous = zoom
                    val next = (zoom * zoomChange).coerceIn(1f, 16f)
                    val geo = geometry(canvasSize.width, canvasSize.height)
                    // Anchor the pinch centroid so zooming feels natural.
                    val anchorX = centroid.x - geo.centerX() - (pan.x + panChange.x)
                    val anchorY = centroid.y - geo.centerY() - (pan.y + panChange.y)
                    val ratio = next / previous
                    val nextPan = Offset(
                        centroid.x - geo.centerX() - anchorX * ratio,
                        centroid.y - geo.centerY() - anchorY * ratio,
                    )
                    zoom = next
                    pan = clampPan(nextPan, next)
                }
            },
    ) {
        val geo = geometry(size.width.toInt(), size.height.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = labelSize
            color = textColor
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.sp.toPx()
            color = nameColor
        }
        val scaleFactor = (1f + (zoom - 1f) * 0.16f).coerceAtMost(2.2f)
        val pointRadius = dotRadius * scaleFactor
        val pointRing = ringRadius * scaleFactor

        fun sx(baseX: Float): Float = geo.centerX() + (baseX - geo.centerX()) * zoom + pan.x
        fun sy(baseY: Float): Float = geo.centerY() + (baseY - geo.centerY()) * zoom + pan.y

        // Axes stay fixed; only the tick values follow the zoom level.
        val plotLeft = geo.left
        val plotRight = geo.left + geo.width
        val plotTop = geo.top
        val plotBottom = geo.top + geo.height

        val visibleXRange = (geo.xMax - geo.xMin) / zoom
        val visibleYRange = (geo.yMax - geo.yMin) / zoom
        val xStep = if (visibleXRange > 8.0) 2 else 1
        val yStep = niceStep(visibleYRange / 5.0)
        val yDecimals = if (yStep < 1.0) 1 else 0

        // A visible fixed frame so zoomed content never bleeds into the card.
        drawRect(
            color = Color.White.copy(alpha = 0.10f),
            topLeft = Offset(plotLeft, plotTop),
            size = Size(geo.width, geo.height),
            style = Stroke(width = 1.dp.toPx()),
        )

        clipRect(left = plotLeft, top = plotTop, right = plotRight, bottom = plotBottom) {
            // Accuracy zones: red below the "越级线", yellow 98.5–99%, green ≥99%.
            val passY = sy(geo.yOf(PASS_ACC)).coerceIn(plotTop, plotBottom)
            val safeY = sy(geo.yOf(SAFE_ACC)).coerceIn(plotTop, plotBottom)
            // Green (top).
            if (safeY > plotTop) {
                drawRect(
                    color = ZoneGreen.copy(alpha = 0.09f),
                    topLeft = Offset(plotLeft, plotTop),
                    size = Size(geo.width, safeY - plotTop),
                )
            }
            // Yellow band.
            if (passY > safeY) {
                drawRect(
                    color = ZoneYellow.copy(alpha = 0.10f),
                    topLeft = Offset(plotLeft, safeY),
                    size = Size(geo.width, passY - safeY),
                )
            }
            // Red (below the line).
            if (plotBottom > passY) {
                drawRect(
                    color = ZoneRed.copy(alpha = 0.11f),
                    topLeft = Offset(plotLeft, passY),
                    size = Size(geo.width, plotBottom - passY),
                )
            }

            // Horizontal grid: ticks anchored to absolute values, so the set never
            // jumps around while panning.
            var accIndex = ceil(geo.yMin / yStep).toInt()
            val accEnd = floor(geo.yMax / yStep).toInt()
            while (accIndex <= accEnd) {
                val y = sy(geo.yOf(accIndex * yStep))
                if (y in plotTop..plotBottom) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(plotLeft, y),
                        end = Offset(plotRight, y),
                        strokeWidth = 1f,
                    )
                }
                accIndex++
            }

            // Vertical grid.
            var diffIndex = ceil(geo.xMin / xStep.toDouble()).toInt()
            val diffEnd = floor(geo.xMax / xStep.toDouble()).toInt()
            while (diffIndex <= diffEnd) {
                val x = sx(geo.xOf(diffIndex * xStep.toDouble()))
                if (x !in plotLeft..plotRight) {
                    diffIndex++
                    continue
                }
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(x, plotTop),
                    end = Offset(x, plotBottom),
                    strokeWidth = 1f,
                )
                diffIndex++
            }

            // "越级线" at 98.5%: everything below it is not recommended for pushing.
            val passLineY = sy(geo.yOf(PASS_ACC))
            if (passLineY in plotTop..plotBottom) {
                drawLine(
                    color = ZoneRed.copy(alpha = 0.75f),
                    start = Offset(plotLeft, passLineY),
                    end = Offset(plotRight, passLineY),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                    ),
                )
                val zoneLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = labelSize
                    color = ZoneRed.toArgb()
                    textAlign = Paint.Align.RIGHT
                }
                val labelY = if (passLineY - 4.dp.toPx() > plotTop + labelSize * 0.6f) {
                    passLineY - 4.dp.toPx()
                } else {
                    passLineY + labelSize + 4.dp.toPx()
                }
                drawContext.canvas.nativeCanvas.drawText(
                    "越级线 98.5%",
                    plotRight - 4.dp.toPx(),
                    labelY,
                    zoneLabel,
                )
            }

            // Points, plus song names once the chart is zoomed past 600%.
            stacks.forEach { stack ->
                val record = stack.first()
                val center = Offset(
                    sx(geo.xOf(record.difficulty)),
                    sy(geo.yOf(record.accuracy)),
                )
                val visible = center.x in plotLeft..plotRight && center.y in plotTop..plotBottom
                if (!visible) return@forEach
                val isRecommended = (record.songName to record.rank) in recommended
                drawCircle(
                    color = difficultyBadgeColor(record.rank).copy(alpha = 0.88f),
                    radius = pointRadius,
                    center = center,
                )
                if (stack.size > 1) {
                    // A halo signals that several charts share this coordinate.
                    drawCircle(
                        color = Color.White.copy(alpha = 0.55f),
                        radius = pointRadius + 1.2.dp.toPx(),
                        center = center,
                        style = Stroke(width = 0.9.dp.toPx()),
                    )
                }
                if (isRecommended) {
                    drawCircle(
                        color = ScatterGold,
                        radius = pointRing,
                        center = center,
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                }
                if (zoom >= 6f) {
                    val suffix = if (stack.size > 1) " 等${stack.size}首" else ""
                    val label = TextUtils.ellipsize(
                        record.songName + suffix,
                        namePaint,
                        108.dp.toPx(),
                        TextUtils.TruncateAt.END,
                    ).toString()
                    val aboveY = center.y - pointRadius - 3.dp.toPx()
                    namePaint.textAlign = Paint.Align.CENTER
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        center.x,
                        if (aboveY > plotTop) {
                            aboveY
                        } else {
                            center.y + pointRadius + 3.dp.toPx() + namePaint.textSize
                        },
                        namePaint,
                    )
                }
            }


        // Selected point: white ring plus crosshair. All charts in the stack share
        // the same coordinate, so one marker is enough.
        selected.firstOrNull()?.let { record ->
            val center = Offset(
                sx(geo.xOf(record.difficulty)),
                sy(geo.yOf(record.accuracy)),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(plotLeft, center.y),
                end = Offset(plotRight, center.y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                ),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(center.x, plotTop),
                end = Offset(center.x, plotBottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                ),
            )
            drawCircle(
                color = Color.White,
                radius = pointRing + 1.dp.toPx(),
                center = center,
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        }

        // Fixed axis labels: the axes stay put, only the numbers follow the scale.
        // Positions are clamped inside the plot so edge ticks (0 / 100 / 18) stay
        // fully readable instead of flickering or being cut off at the border.
        var accLabelIndex = ceil(geo.yMin / yStep).toInt()
        val accLabelEnd = floor(geo.yMax / yStep).toInt()
        while (accLabelIndex <= accLabelEnd) {
            val value = accLabelIndex * yStep
            val y = sy(geo.yOf(value))
            if (y in plotTop..plotBottom) {
                paint.textAlign = Paint.Align.RIGHT
                drawContext.canvas.nativeCanvas.drawText(
                    String.format(Locale.US, "%.${yDecimals}f", value),
                    plotLeft - 6.dp.toPx(),
                    y.coerceIn(plotTop + labelSize * 0.45f, plotBottom) + labelSize * 0.35f,
                    paint,
                )
            }
            accLabelIndex++
        }
        var diffLabelIndex = ceil(geo.xMin / xStep.toDouble()).toInt()
        val diffLabelEnd = floor(geo.xMax / xStep.toDouble()).toInt()
        while (diffLabelIndex <= diffLabelEnd) {
            val value = diffLabelIndex * xStep.toDouble()
            val x = sx(geo.xOf(value))
            if (x in plotLeft..plotRight) {
                val text = String.format(Locale.US, "%.0f", value)
                paint.textAlign = Paint.Align.CENTER
                val half = paint.measureText(text) / 2f
                drawContext.canvas.nativeCanvas.drawText(
                    text,
                    x.coerceIn(plotLeft + half, plotRight - half),
                    plotBottom + labelSize * 1.6f,
                    paint,
                )
            }
            diffLabelIndex++
        }
    }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (zoom > 1f) "双指拖动 · 双击复位" else "双指缩放查看细节",
                fontSize = 10.sp,
                color = secondary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "${(zoom * 100).roundToInt()}%",
                fontSize = 10.sp,
                color = secondary,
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

    fun centerX(): Float = left + width / 2f

    fun centerY(): Float = top + height / 2f
}

/** Rounds a raw tick interval to a readable 1 / 2 / 5 × 10ⁿ step. */
private fun niceStep(raw: Double): Double {
    if (raw <= 0.0) return 1.0
    val exponent = floor(log10(raw))
    val base = 10.0.pow(exponent)
    val fraction = raw / base
    val nice = when {
        fraction <= 1.0 -> 1.0
        fraction <= 2.0 -> 2.0
        fraction <= 5.0 -> 5.0
        else -> 10.0
    }
    return nice * base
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
            LegendItem(ScatterGold, "推荐推分 Top3", ring = true)
            LegendItem(ZoneRed.copy(alpha = 0.8f), "越级线 98.5%", dashed = true)
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LegendItem(ZoneRed.copy(alpha = 0.55f), "越级 <98.5%")
            LegendItem(ZoneYellow.copy(alpha = 0.7f), "98.5–99%")
            LegendItem(ZoneGreen.copy(alpha = 0.7f), "≥99%")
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
private fun ScatterSummary(points: List<ScoreRecord>, recommendedNames: List<String>) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val overreach = points.count { it.accuracy < PASS_ACC }
    val yellow = points.count { it.accuracy >= PASS_ACC && it.accuracy < SAFE_ACC }
    val green = points.count { it.accuracy >= SAFE_ACC }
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
            Text("推分推荐", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = onSurface)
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
        Spacer(Modifier.height(3.dp))
        Text(
            if (recommendedNames.isEmpty()) {
                "暂无推荐谱面，先稳住准度再考虑新曲。"
            } else {
                recommendedNames.mapIndexed { index, name -> "${index + 1}. $name" }.joinToString(" · ")
            },
            fontSize = 10.sp,
            lineHeight = 15.sp,
            color = secondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (overreach > 0) {
            Spacer(Modifier.height(3.dp))
            Text(
                "越级区 $overreach 张（<98.5%），不建议优先推分；黄色 $yellow 张，绿色 $green 张。",
                fontSize = 10.sp,
                color = secondary,
            )
        } else {
            Spacer(Modifier.height(3.dp))
            Text(
                "暂无越级谱面；黄色 $yellow 张，绿色 $green 张。",
                fontSize = 10.sp,
                color = secondary,
            )
        }
    }
}

@Composable
private fun SelectedCharts(records: List<ScoreRecord>) {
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
            Text(
                if (records.size > 1) {
                    "同一坐标 · ${records.size} 首谱面"
                } else {
                    records.first().songName
                },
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
        if (records.size == 1) {
            val record = records.first()
            Text(
                "${record.rank} ${String.format(Locale.US, "%.1f", record.difficulty)} · " +
                    "${record.score} · ${String.format(Locale.US, "%.2f%%", record.accuracy)}",
                fontSize = 11.sp,
                color = secondary,
            )
        } else {
            records.sortedByDescending { it.score }.forEachIndexed { index, record ->
                if (index > 0) Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(difficultyBadgeColor(record.rank)),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        record.songName,
                        fontSize = 11.sp,
                        color = onSurface,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${record.rank} ${String.format(Locale.US, "%.1f", record.difficulty)} · ${record.score}",
                        fontSize = 10.sp,
                        color = secondary,
                    )
                }
            }
        }
    }
}
