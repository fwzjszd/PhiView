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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.data.QueryResult
import com.phigros.query.data.RksPoint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val TrendLineColor = Color(0xFF8B5CF6)

/**
 * "RKS 增长" card on the home screen. The curve is built from the RKS values
 * stored in every version of the player's TapTap cloud save.
 */
@Composable
internal fun RksTrendCard(
    result: QueryResult,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val points = result.rksHistory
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "RKS 增长",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${points.size} 次记录",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(4.dp))

            if (points.size < 2) {
                Text(
                    text = "记录不足 2 次，多查分几次即可绘制增长曲线。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                val delta = points.last().rks - points.first().rks
                Text(
                    text = "${formatRks4(points.first().rks)} → ${formatRks4(points.last().rks)}  " +
                        (if (delta >= 0) "+" else "") + formatRks4(delta),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (delta >= 0) StateSuccess else StateDanger,
                )
                Spacer(Modifier.height(10.dp))
                RksTrendChart(
                    points = points,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "含云存档历史与本机查分记录",
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun RksTrendChart(points: List<RksPoint>, modifier: Modifier) {
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.9f)
    val gridColor = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.16f)

    Canvas(modifier) {
        val left = 42.dp.toPx()
        val right = size.width - 4.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        val plotWidth = right - left
        val plotHeight = bottom - top
        if (plotWidth <= 0f || plotHeight <= 0f) return@Canvas

        val firstTime = points.first().timestamp
        val lastTime = points.last().timestamp
        val minRks = points.minOf { it.rks }
        val maxRks = points.maxOf { it.rks }
        val span = (maxRks - minRks).coerceAtLeast(0.05)
        val yMin = minRks - span * 0.15
        val yMax = maxRks + span * 0.15

        fun xOf(time: Long): Float = if (lastTime == firstTime) {
            left + plotWidth / 2f
        } else {
            left + (time - firstTime).toFloat() / (lastTime - firstTime).toFloat() * plotWidth
        }

        fun yOf(rks: Double): Float =
            bottom - ((rks - yMin) / (yMax - yMin)).toFloat() * plotHeight

        val textPaint = Paint().apply {
            isAntiAlias = true
            color = labelColor.toArgb()
            textSize = 9.sp.toPx()
        }
        val dateFormatter = DateTimeFormatter.ofPattern("yy/MM/dd")

        // Horizontal grid lines with value labels on the left.
        for (index in 0..2) {
            val value = yMax - (yMax - yMin) * index / 2.0
            val y = yOf(value)
            drawLine(
                color = gridColor,
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx(),
            )
            val label = String.format(Locale.US, "%.3f", value)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                left - textPaint.measureText(label) - 6.dp.toPx(),
                y + 3.dp.toPx(),
                textPaint,
            )
        }

        val line = Path()
        points.forEachIndexed { index, point ->
            val x = xOf(point.timestamp)
            val y = yOf(point.rks)
            if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }

        val area = Path().apply {
            addPath(line)
            lineTo(xOf(points.last().timestamp), bottom)
            lineTo(xOf(points.first().timestamp), bottom)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                colors = listOf(TrendLineColor.copy(alpha = 0.42f), Color.Transparent),
                startY = top,
                endY = bottom,
            ),
        )
        drawPath(
            path = line,
            color = TrendLineColor,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        drawCircle(
            color = TrendLineColor,
            radius = 3.dp.toPx(),
            center = Offset(xOf(points.first().timestamp), yOf(points.first().rks)),
        )
        drawCircle(
            color = TrendLineColor,
            radius = 3.5.dp.toPx(),
            center = Offset(xOf(points.last().timestamp), yOf(points.last().rks)),
        )

        val startLabel = Instant.ofEpochMilli(firstTime)
            .atZone(ZoneId.systemDefault())
            .format(dateFormatter)
        val endLabel = Instant.ofEpochMilli(lastTime)
            .atZone(ZoneId.systemDefault())
            .format(dateFormatter)
        drawContext.canvas.nativeCanvas.drawText(
            startLabel,
            left,
            size.height - 4.dp.toPx(),
            textPaint,
        )
        drawContext.canvas.nativeCanvas.drawText(
            endLabel,
            right - textPaint.measureText(endLabel),
            size.height - 4.dp.toPx(),
            textPaint,
        )
    }
}
