package com.phigros.query.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phigros.query.R
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val challengeFont = FontFamily(Font(R.font.saira_light, FontWeight.Normal))

/**
 * Phigros 课题模式徽标。
 *
 * 存档中的 challengeModeRank 是三位编码：
 * 第一位为颜色等级（1 绿 / 2 蓝 / 3 橙 / 4 金 / 5 彩），后两位为三张谱面定数之和。
 *
 * 数字基线落在斜杠高度处，因此数字整体高于斜杠；斜杠后方有一层淡橙色条带。
 */
@Composable
internal fun ChallengeBadge(
    code: Int,
    modifier: Modifier = Modifier,
    numberColor: Color = Color.Unspecified,
    slashHeight: Dp = 18.dp,
) {
    if (code <= 0) return
    val rank = code / 100
    val level = code % 100
    val textColor = if (numberColor == Color.Unspecified) {
        MiuixTheme.colorScheme.onSurface
    } else {
        numberColor
    }
    val slashBrush = challengeSlashBrush(rank)
    val bandColor = challengeBandColor(rank)
    val bandHorizontal = if (rank == 5) {
        Brush.horizontalGradient(
            listOf(
                Color(0xFFFF5C7A).copy(alpha = 0.10f),
                Color(0xFFFF5C7A).copy(alpha = 0.50f),
                Color(0xFFFFC845).copy(alpha = 0.50f),
                Color(0xFF5BE38A).copy(alpha = 0.50f),
                Color(0xFF4DA3FF).copy(alpha = 0.50f),
                Color(0xFFC06BFF).copy(alpha = 0.50f),
                Color(0xFFC06BFF).copy(alpha = 0.10f),
            ),
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                bandColor.copy(alpha = 0.02f),
                bandColor.copy(alpha = 0.34f),
                bandColor.copy(alpha = 0.34f),
                bandColor.copy(alpha = 0.02f),
            ),
        )
    }
    val bandVertical = Brush.verticalGradient(
        listOf(
            bandColor.copy(alpha = 0f),
            bandColor.copy(alpha = 0.30f),
            bandColor.copy(alpha = 0.30f),
            bandColor.copy(alpha = 0f),
        ),
    )
    val textMeasurer = rememberTextMeasurer()
    val textStyle = TextStyle(
        fontFamily = challengeFont,
        fontSize = (slashHeight.value * 1.43f).sp,
        fontStyle = FontStyle.Italic,
        color = textColor,
    )
    val textLayout = textMeasurer.measure(
        text = AnnotatedString(level.toString()),
        style = textStyle,
    )

    Canvas(
        modifier = modifier.size(
            width = slashHeight * 3f,
            height = slashHeight * 1.43f,
        ),
    ) {
        val h = slashHeight.toPx()
        val topInset = h * 0.08f
        val slashWidth = h * 0.167f
        val slant = h * 0.244f
        val slashTop = topInset + h * 0.32f
        val slashBottom = topInset + h * 1.32f

        val bandPath = Path().apply {
            moveTo(slant + slashWidth, slashTop)
            lineTo(size.width - slashWidth, slashTop)
            lineTo(size.width - slant - slashWidth, slashBottom)
            lineTo(slashWidth, slashBottom)
            close()
        }
        drawPath(bandPath, bandHorizontal)
        if (rank != 5) {
            drawPath(bandPath, bandVertical)
        }

        val left = Path().apply {
            moveTo(slant, slashTop)
            lineTo(slant + slashWidth, slashTop)
            lineTo(slashWidth, slashBottom)
            lineTo(0f, slashBottom)
            close()
        }
        val right = Path().apply {
            moveTo(size.width - slashWidth, slashTop)
            lineTo(size.width, slashTop)
            lineTo(size.width - slant, slashBottom)
            lineTo(size.width - slant - slashWidth, slashBottom)
            close()
        }
        drawPath(left, slashBrush)
        drawPath(right, slashBrush)

        withTransform({
            scale(
                scaleX = 0.92f,
                scaleY = 1f,
                pivot = Offset(size.width / 2f, 0f),
            )
        }) {
            drawText(
                textLayoutResult = textLayout,
                topLeft = Offset(
                    x = (size.width - textLayout.size.width) / 2f,
                    y = topInset + h - textLayout.firstBaseline,
                ),
            )
        }
    }
}

private fun challengeSlashBrush(rank: Int): Brush = when (rank) {
    1 -> SolidColor(Color(0xFF44D17C))
    2 -> SolidColor(Color(0xFF4DA3FF))
    3 -> SolidColor(Color(0xFFF47B2A))
    4 -> SolidColor(Color(0xFFFFC845))
    5 -> Brush.horizontalGradient(
        listOf(
            Color(0xFFFF5C7A),
            Color(0xFFFFC845),
            Color(0xFF5BE38A),
            Color(0xFF4DA3FF),
            Color(0xFFC06BFF),
        ),
    )
    else -> SolidColor(Color(0xFFB8B8B8))
}

private fun challengeBandColor(rank: Int): Color = when (rank) {
    1 -> Color(0xFF8EF0B4)
    2 -> Color(0xFF9CCBFF)
    3 -> Color(0xFFFFB482)
    4 -> Color(0xFFFFE0A0)
    5 -> Color(0xFFFFD0B0)
    else -> Color(0xFFD8D8D8)
}
