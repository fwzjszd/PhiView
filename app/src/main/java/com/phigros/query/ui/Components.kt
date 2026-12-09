package com.phigros.query.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

val ScreenHorizontalPadding = 16.dp
val AppCardCorner = 18.dp

@Composable
fun RankBadge(rank: String) {
    val color = when (rank) {
        "EZ" -> Color(0xFF39C66B)
        "HD" -> Color(0xFF3D7BFF)
        "IN" -> Color(0xFFFF4D6D)
        "AT" -> Color(0xFFA869FF)
        else -> Color(0xFF8A8A8A)
    }
    Box(
        modifier = Modifier
            .background(color, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = rank,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

@Composable
fun ThinDivider() {
    Box(
        modifier = Modifier
            .padding(vertical = 2.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.18f)),
    )
}

/** Small banner above the home content, used for missing-token and query errors. */
@Composable
fun LoginNoticeBar(
    icon: ImageVector,
    text: String,
    accent: Color = StateAccent,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

fun formatScore(score: Int): String = String.format(Locale.US, "%,d", score)

/**
 * Text that shrinks its font size instead of ellipsizing when the available
 * space is too small (the official game shrinks long song titles the same way).
 */
@Composable
fun AutoShrinkText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color,
    fontSize: TextUnit = 14.sp,
    minFontSize: TextUnit = 10.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    maxLines: Int = 2,
) {
    var current by remember(text, fontSize) { mutableStateOf(fontSize) }
    Text(
        text = text,
        modifier = modifier,
        fontSize = current,
        fontWeight = fontWeight,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Clip,
        onTextLayout = { layout ->
            if (layout.hasVisualOverflow && current.value > minFontSize.value) {
                current = (current.value - 0.5f).coerceAtLeast(minFontSize.value).sp
            }
        },
    )
}

fun formatAccuracy(accuracy: Double): String = String.format(Locale.US, "%.2f%%", accuracy)

fun formatRks(value: Double): String = String.format(Locale.US, "%.2f", value)

fun formatRks4(value: Double): String = String.format(Locale.US, "%.4f", value)

fun formatDifficulty(value: Double): String =
    if (value <= 0.0) "--" else String.format(Locale.US, "%.1f", value)

fun maskToken(token: String): String {
    if (token.length <= 8) return "••••••"
    return token.take(4) + "••••" + token.takeLast(4)
}

fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
    }
}

fun showToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
