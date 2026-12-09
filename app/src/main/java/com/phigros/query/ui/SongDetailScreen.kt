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
import androidx.compose.runtime.remember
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
import com.phigros.query.data.NoteCounts
import com.phigros.query.data.ScoreRecord
import com.phigros.query.data.SongDetailRepository
import com.phigros.query.data.SongInfo
import com.phigros.query.data.SongMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val DetailPhiGold = Color(0xFFE8B54D)

/** Full-screen chart details for one song: constants, charters, note counts, scores. */
@Composable
internal fun SongDetailScreen(
    song: SongInfo,
    records: List<ScoreRecord>,
    highlightRank: String,
    transparent: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val meta by produceState<SongMeta?>(initialValue = null, song.id) {
        value = withContext(Dispatchers.IO) {
            SongDetailRepository.get(context).meta(song.id)
        }
    }
    val played = remember(records, song.id) {
        records.filter { it.songId.removeSuffix(".0") == song.id }
            .associateBy { it.rank }
    }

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
                    text = "曲目详情",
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
                SongHeader(song)
                Spacer(Modifier.height(16.dp))
                SongMetaBlock(meta)
                Spacer(Modifier.height(20.dp))

                Text(
                    text = "难度详情",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondary,
                )
                Spacer(Modifier.height(8.dp))

                val ranks = SearchRanks.filter {
                    song.difficulties.containsKey(it) || meta?.notes?.containsKey(it) == true
                }
                ranks.forEach { rank ->
                    ChartCard(
                        rank = rank,
                        constant = song.difficulties[rank],
                        meta = meta,
                        record = played[rank],
                        highlighted = rank == highlightRank,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SongHeader(song: SongInfo) {
    val context = LocalContext.current
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val cover by produceState<Bitmap?>(initialValue = null, song.id) {
        value = CoverRepository.load(context, song.id)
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
            Text(
                text = song.name,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = song.composer.ifBlank { "未知曲师" },
                fontSize = 12.sp,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SongMetaBlock(meta: SongMeta?) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(16.dp),
    ) {
        if (meta == null) {
            Text(
                text = "正在获取谱面数据…",
                fontSize = 12.sp,
                color = secondary,
            )
            return@Column
        }
        Row(Modifier.fillMaxWidth()) {
            MetaItem("BPM", meta.bpm.ifBlank { "--" }, Modifier.weight(1f))
            MetaItem("时长", meta.length.ifBlank { "--" }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            MetaItem("章节", meta.chapter.ifBlank { "--" }, Modifier.weight(1f))
            MetaItem("曲绘", meta.illustrator.ifBlank { "--" }, Modifier.weight(1f))
        }
        if (meta.notes.isEmpty() && meta.charters.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "谱面数据暂不可用，请检查网络后重试。",
                fontSize = 11.sp,
                color = secondary.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun MetaItem(label: String, value: String, modifier: Modifier = Modifier) {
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
private fun ChartCard(
    rank: String,
    constant: Double?,
    meta: SongMeta?,
    record: ScoreRecord?,
    highlighted: Boolean,
) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val onSurface = MiuixTheme.colorScheme.onSurface
    val notes: NoteCounts? = meta?.notes?.get(rank)
    val charter = meta?.charters?.get(rank).orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                MiuixTheme.colorScheme.surface.copy(alpha = if (highlighted) 0.86f else 0.68f),
            )
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchBadge(
                text = "${rank} ${if (constant != null && constant > 0) String.format(Locale.US, "%.1f", constant) else "--"}",
                color = StateAccent,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "定数 ${if (constant != null && constant > 0) String.format(Locale.US, "%.1f", constant) else "--"}",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
            )
            Spacer(Modifier.weight(1f))
            when {
                record == null -> Text("未游玩", fontSize = 12.sp, color = secondary)
                record.isPhi -> Text("PHI", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DetailPhiGold)
                record.fullCombo -> Text("FC", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StateSuccess)
            }
        }
        if (charter.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "谱师 $charter",
                fontSize = 11.sp,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NoteItem("Tap", notes?.tap, Modifier.weight(1f))
            NoteItem("Hold", notes?.hold, Modifier.weight(1f))
            NoteItem("Flick", notes?.flick, Modifier.weight(1f))
            NoteItem("Drag", notes?.drag, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "物量 ${notes?.total?.toString() ?: "--"}",
                fontSize = 11.sp,
                color = secondary,
            )
            Spacer(Modifier.weight(1f))
            if (record != null) {
                Text(
                    text = "${String.format(Locale.US, "%,d", record.score)} · ${
                        String.format(Locale.US, "%.2f%%", record.accuracy)
                    }",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = onSurface,
                )
            }
        }
    }
}

@Composable
private fun NoteItem(label: String, value: Int?, modifier: Modifier = Modifier) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val onSurface = MiuixTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(onSurface.copy(alpha = 0.04f))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = label, fontSize = 9.sp, color = secondary)
        Spacer(Modifier.height(1.dp))
        Text(
            text = value?.toString() ?: "--",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = onSurface,
        )
    }
}
