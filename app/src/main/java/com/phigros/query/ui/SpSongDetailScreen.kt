package com.phigros.query.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phigros.query.data.CoverRepository
import com.phigros.query.data.SpSong
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Detail page for an SP / April Fools song; it has no save records or constants. */
@Composable
internal fun SpSongDetailScreen(
    song: SpSong,
    transparent: Boolean,
    onBack: () -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    BackHandler { onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .then(if (transparent) Modifier else Modifier.background(surface)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = onSurface,
                    )
                }
                Text(
                    text = "特殊曲目",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                SpHeader(song)
                Spacer(Modifier.height(16.dp))
                SpInfoCard(song)
                if (song.note.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = song.note,
                        fontSize = 11.sp,
                        color = secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                            .padding(14.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = "谱面详情",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondary,
                )
                Spacer(Modifier.height(8.dp))
                song.charts.forEach { chart ->
                    SpChartCard(
                        name = chart.name,
                        level = chart.level,
                        difficulty = chart.difficulty,
                        combo = chart.combo,
                        charter = chart.charter,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SpHeader(song: SpSong) {
    val context = LocalContext.current
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val cover by produceState<Bitmap?>(initialValue = null, song.id) {
        value = CoverRepository.loadExternal(
            context = context,
            cacheKey = song.id,
            urls = listOf(song.illustrationBig, song.illustration),
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(secondary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = cover
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = song.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    text = song.name.take(1).uppercase(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondary,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            AutoShrinkText(
                text = song.name,
                modifier = Modifier.fillMaxWidth(),
                color = onSurface,
                fontSize = 18.sp,
                minFontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = song.composer.ifBlank { "未知曲师" },
                fontSize = 12.sp,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            DifficultyBadge("SP", null)
        }
    }
}

@Composable
private fun SpInfoCard(song: SpSong) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            SpMetaItem("BPM", song.bpm.ifBlank { "--" }, Modifier.weight(1f))
            SpMetaItem("时长", song.length.ifBlank { "--" }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            SpMetaItem("章节", song.chapter.ifBlank { "SP" }, Modifier.weight(1f))
            SpMetaItem("曲绘", song.illustrator.ifBlank { "--" }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SpMetaItem(label: String, value: String, modifier: Modifier = Modifier) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val onSurface = MiuixTheme.colorScheme.onSurface
    Column(modifier) {
        Text(text = label, fontSize = 10.sp, color = secondary)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpChartCard(
    name: String,
    level: String,
    difficulty: String,
    combo: Int,
    charter: String,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val accent = difficultyBadgeColor("SP")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name.ifBlank { "SP" },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = difficulty.ifBlank { level }.ifBlank { "?" },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "谱师 ${charter.ifBlank { "--" }}",
                fontSize = 11.sp,
                color = secondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "物量 ${if (combo > 0) combo.toString() else "--"}",
                fontSize = 11.sp,
                color = secondary,
            )
        }
    }
}
