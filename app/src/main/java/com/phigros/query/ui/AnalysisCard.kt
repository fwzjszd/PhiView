package com.phigros.query.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.data.ChartAnalysis
import com.phigros.query.data.QueryResult
import com.phigros.query.data.TagScore
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * "B30 数据分析" card: tag based strength radar + effective RKS histogram,
 * computed locally from the bundled kyou.net.cn tag snapshot.
 */
@Composable
internal fun B30AnalysisCard(
    result: QueryResult,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val analysis = result.analysis
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StatePurple,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                Text(
                    text = "B30 数据分析",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                if (analysis != null) {
                    Text(
                        text = "样本 ${analysis.sampleCount} 张",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            if (analysis == null) {
                Text(
                    text = "存档中带标签的谱面不足，暂时无法生成实力雷达。",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                RadarChart(
                    analysis = analysis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp),
                )
                val estimatedNames = analysis.dimensions
                    .filter { it.estimated && it.value != null }
                    .map { it.name }
                if (estimatedNames.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "橙色区域：" + estimatedNames.joinToString("、") +
                            " 的社区标签样本不足，按本地统计估算",
                        fontSize = 10.sp,
                        color = StateWarning,
                    )
                }
                if (analysis.tags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    TagLine("擅长", analysis.strongTags, StateCyan)
                    TagLine(
                        "薄弱",
                        analysis.weakTags,
                        MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            ThinDivider()
            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                Text(
                    text = "等效 RKS 直方图",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "AVG ${formatRks(result.best27Average)}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = StateAccent,
                )
            }
            Spacer(Modifier.height(6.dp))
            RksHistogram(
                result = result,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(158.dp),
            )
            Spacer(Modifier.height(2.dp))

            val updated = analysis?.updatedAt?.takeIf { it.isNotBlank() } ?: "2026-12-01"
            Text(
                text = "标签来源 kyou.net.cn 社区投票 · $updated · 本地计算",
                fontSize = 9.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun TagLine(label: String, tags: List<TagScore>, valueColor: Color) {
    if (tags.isEmpty()) return
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = label,
            modifier = Modifier.padding(end = 8.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = tags.joinToString(" · ") { "${it.name} ${formatRks(it.value)}" },
            modifier = Modifier.weight(1f),
            fontSize = 11.sp,
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RadarChart(analysis: ChartAnalysis, modifier: Modifier) {
    val dims = analysis.dimensions
    if (dims.isEmpty()) return
    val accent = StatePurple
    val gridColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val axisColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val valueColor = MiuixTheme.colorScheme.onSurface
    val maxValue = dims.mapNotNull { it.value }.maxOrNull() ?: 0.0
    val scaleMax = max(16.0, ceil((maxValue + 0.3) * 2) / 2)

    Canvas(modifier) {
        val count = dims.size
        val center = Offset(size.width / 2f, size.height / 2f + 2.dp.toPx())
        val radius = min(size.width, size.height) / 2f - 36.dp.toPx()
        val step = 2.0 * PI / count

        fun point(index: Int, length: Float): Offset {
            val angle = -PI / 2 + index * step
            return Offset(
                center.x + (length * cos(angle)).toFloat(),
                center.y + (length * sin(angle)).toFloat(),
            )
        }

        for (ring in 1..4) {
            val ringRadius = radius * ring / 4f
            val path = Path()
            for (i in 0 until count) {
                val p = point(i, ringRadius)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, gridColor, style = Stroke(width = 1.dp.toPx()))
        }
        for (i in 0 until count) {
            drawLine(
                color = axisColor,
                start = center,
                end = point(i, radius),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val dataPath = Path()
        val points = ArrayList<Offset>(count)
        for (i in 0 until count) {
            val value = dims[i].value ?: 0.0
            val ratio = (value / scaleMax).coerceIn(0.0, 1.0).toFloat()
            points += point(i, radius * ratio)
        }
        for (i in 0 until count) {
            if (i == 0) dataPath.moveTo(points[i].x, points[i].y)
            else dataPath.lineTo(points[i].x, points[i].y)
        }
        dataPath.close()
        drawPath(dataPath, accent.copy(alpha = 0.24f))

        val warn = StateWarning
        val estimated = (0 until count).filter {
            dims[it].estimated && dims[it].value != null
        }
        estimated.forEach { i ->
            val prev = (i - 1 + count) % count
            val next = (i + 1) % count
            val wedge = Path().apply {
                moveTo(center.x, center.y)
                lineTo(points[prev].x, points[prev].y)
                lineTo(points[i].x, points[i].y)
                lineTo(points[next].x, points[next].y)
                close()
            }
            drawPath(wedge, warn.copy(alpha = 0.18f))
        }
        drawPath(
            dataPath,
            accent,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
        // Outer edge only: no spokes through the card, so the two blocks stay independent.
        estimated.forEach { i ->
            val prev = (i - 1 + count) % count
            val next = (i + 1) % count
            drawLine(
                color = warn,
                start = points[prev],
                end = points[i],
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = warn,
                start = points[i],
                end = points[next],
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        points.forEachIndexed { index, p ->
            val dot = if (dims[index].estimated && dims[index].value != null) warn else accent
            drawCircle(dot, radius = 2.6.dp.toPx(), center = p)
            drawCircle(Color.White, radius = 1.2.dp.toPx(), center = p)
        }

        val namePaint = Paint().apply {
            isAntiAlias = true
            textSize = 10.sp.toPx()
            color = labelColor.toArgb()
        }
        val valuePaint = Paint().apply {
            isAntiAlias = true
            textSize = 11.sp.toPx()
            color = valueColor.toArgb()
            isFakeBoldText = true
        }
        val canvas = drawContext.canvas.nativeCanvas
        for (i in 0 until count) {
            val dim = dims[i]
            val anchor = point(i, radius + 15.dp.toPx())
            val dx = anchor.x - center.x
            val dy = anchor.y - center.y
            val align = when {
                dx > radius * 0.35f -> Paint.Align.LEFT
                dx < -radius * 0.35f -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            namePaint.textAlign = align
            valuePaint.textAlign = align
            val offsetY = when {
                dy < -radius * 0.6f -> -14.dp.toPx()
                dy > radius * 0.6f -> 10.dp.toPx()
                else -> 0f
            }
            canvas.drawText(dim.name, anchor.x, anchor.y + offsetY, namePaint)
            val value = dim.value
            val valueText = if (value == null) "--" else formatRks(value)
            canvas.drawText(valueText, anchor.x, anchor.y + offsetY + 13.dp.toPx(), valuePaint)
        }
    }
}

@Composable
private fun RksHistogram(result: QueryResult, modifier: Modifier) {
    val bars = result.best
    if (bars.isEmpty()) return
    val accent = StateAccent
    val cyan = StateCyan
    val gridColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val averageLineColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    val values = bars.map { it.effectiveRks }
    val low = floor((values.min() - 0.25) * 2) / 2
    val high = max(highBound(values.max()), low + 0.5)

    Canvas(modifier) {
        val left = 30.dp.toPx()
        val right = 4.dp.toPx()
        val top = 6.dp.toPx()
        val bottom = 20.dp.toPx()
        val plotWidth = size.width - left - right
        val plotHeight = size.height - top - bottom
        val span = (high - low).toFloat().coerceAtLeast(0.1f)

        fun yOf(value: Double): Float =
            top + plotHeight * (1f - ((value - low).toFloat() / span).coerceIn(0f, 1f))

        listOf(high, (high + low) / 2, low).forEach { level ->
            val y = yOf(level)
            drawLine(
                color = gridColor,
                start = Offset(left, y),
                end = Offset(left + plotWidth, y),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val slot = plotWidth / bars.size
        val barWidth = (slot * 0.62f).coerceAtLeast(1.dp.toPx())
        bars.forEachIndexed { index, record ->
            val x = left + slot * index + (slot - barWidth) / 2f
            val topY = yOf(record.effectiveRks)
            drawRoundRect(
                color = if (index < 3) cyan else accent.copy(alpha = 0.82f),
                topLeft = Offset(x, topY),
                size = Size(barWidth, top + plotHeight - topY),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
            )
        }

        val averageY = yOf(result.best27Average)
        drawLine(
            color = averageLineColor,
            start = Offset(left, averageY),
            end = Offset(left + plotWidth, averageY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
        )

        val paint = Paint().apply {
            isAntiAlias = true
            textSize = 9.sp.toPx()
            color = labelColor.toArgb()
        }
        val canvas = drawContext.canvas.nativeCanvas
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(String.format(java.util.Locale.US, "%.1f", high), left - 4.dp.toPx(), yOf(high) + 3.dp.toPx(), paint)
        canvas.drawText(String.format(java.util.Locale.US, "%.1f", low), left - 4.dp.toPx(), yOf(low) + 3.dp.toPx(), paint)

        paint.textAlign = Paint.Align.CENTER
        val baseline = size.height - 4.dp.toPx()
        if (bars.size > 3) {
            val p3Center = left + slot * 1.5f
            canvas.drawText("P1-P3", p3Center, baseline, paint)
            val bStart = left + slot * 3
            val bCenter = bStart + (plotWidth - slot * 3) / 2f
            canvas.drawText("B1-B${bars.size - 3}", bCenter, baseline, paint)
        } else {
            canvas.drawText(
                "P1-P${bars.size}",
                left + plotWidth / 2f,
                baseline,
                paint,
            )
        }
    }
}

private fun highBound(value: Double): Double = ceil((value + 0.15) * 2) / 2
