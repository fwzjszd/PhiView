package com.phigros.query.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.phigros.query.R
import com.phigros.query.data.ChartTags
import com.phigros.query.data.CoverRepository
import com.phigros.query.data.NoteCounts
import com.phigros.query.data.ScoreRecord
import com.phigros.query.data.SongDetailRepository
import com.phigros.query.data.SongInfo
import com.phigros.query.data.SongMeta
import com.phigros.query.data.TagDatabase
import java.util.Locale
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Full-screen chart details for one song: constants, charters, note counts, scores. */
@Composable
internal fun SongDetailScreen(
    song: SongInfo,
    records: List<ScoreRecord>,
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
    val tagDb = remember { TagDatabase(context.applicationContext) }
    var showViewer by remember { mutableStateOf(false) }
    // 0 = overview, 1 = chart preview.
    var tab by remember(song.id) { mutableStateOf(0) }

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

            SongDetailTabs(selected = tab, onSelect = { tab = it })

            if (tab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    SongHeader(song) { showViewer = true }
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
                        song.difficulties.containsKey(it) ||
                            meta?.notes?.containsKey(it) == true ||
                            played.containsKey(it)
                    }
                    ranks.forEach { rank ->
                        ChartCard(
                            songId = song.id,
                            rank = rank,
                            constant = song.difficulties[rank],
                            meta = meta,
                            record = played[rank],
                            tagDb = tagDb,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                }
            } else {
                ChartPreviewTab(
                    song = song,
                    records = records,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showViewer) {
        CoverViewerDialog(
            song = song,
            onDismiss = { showViewer = false },
        )
    }
}

/** One page of the viewer: a rank-specific illustration, or the default song art. */
private data class CoverPage(val label: String, val bitmap: Bitmap?)

@Composable
private fun CoverViewerDialog(song: SongInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val ranks = remember(song) {
        listOf("EZ", "HD", "IN", "AT").filter { song.difficulties.containsKey(it) }
    }
    val pages by produceState(initialValue = listOf(CoverPage("", null)), song.id) {
        val base = withContext(Dispatchers.IO) { CoverRepository.loadHighRes(context, song.id) }
        value = listOf(CoverPage("", base))
        if (ranks.size > 1) {
            // Only a few songs have per-difficulty art; others fall back to the default cover.
            val variants = coroutineScope {
                ranks.map { rank ->
                    async(Dispatchers.IO) {
                        CoverRepository.loadRankVariant(context, song.name, rank)
                            ?.let { CoverPage(rank, it) }
                    }
                }.awaitAll()
            }.filterNotNull()
            if (variants.isNotEmpty()) value = variants
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                CoverZoomPage(page = pages[page], name = song.name)
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.4f))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = Color.White,
                    )
                }
            }

            Text(
                text = if (pages.size > 1) {
                    val label = pages[pagerState.currentPage.coerceIn(pages.indices)].label
                    val prefix = if (label.isBlank()) "" else "$label · "
                    "$prefix${pagerState.currentPage + 1} / ${pages.size} · 双指缩放"
                } else {
                    "完整曲绘 · 双指缩放，放大后拖动"
                },
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
            )
        }
    }
}

/** Continuous pinch zoom cap; panning is enabled only while the cover is enlarged. */
private const val MAX_COVER_ZOOM = 32f

@Composable
private fun CoverZoomPage(page: CoverPage, name: String) {
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val image = page.bitmap
        if (image != null) {
            var scale by remember(image) { mutableFloatStateOf(1f) }
            var translation by remember(image) { mutableStateOf(Offset.Zero) }
            var viewportSize by remember(image) { mutableStateOf(IntSize.Zero) }
            val transformState = rememberTransformableState { centroid, zoomChange, panChange, _ ->
                val nextScale = (scale * zoomChange).coerceIn(1f, MAX_COVER_ZOOM)
                val appliedZoom = nextScale / scale
                val focalX = centroid.x - viewportSize.width / 2f
                val focalY = centroid.y - viewportSize.height / 2f
                val fitScale = if (viewportSize.width > 0 && viewportSize.height > 0) {
                    min(
                        viewportSize.width.toFloat() / image.width,
                        viewportSize.height.toFloat() / image.height,
                    )
                } else {
                    0f
                }
                val maxX = ((image.width * fitScale * nextScale - viewportSize.width) / 2f)
                    .coerceAtLeast(0f)
                val maxY = ((image.height * fitScale * nextScale - viewportSize.height) / 2f)
                    .coerceAtLeast(0f)
                val nextTranslation = Offset(
                    x = translation.x * appliedZoom +
                        focalX * (1f - appliedZoom) + panChange.x,
                    y = translation.y * appliedZoom +
                        focalY * (1f - appliedZoom) + panChange.y,
                )
                scale = nextScale
                translation = if (nextScale <= 1.001f) {
                    Offset.Zero
                } else {
                    Offset(
                        x = nextTranslation.x.coerceIn(-maxX, maxX),
                        y = nextTranslation.y.coerceIn(-maxY, maxY),
                    )
                }
            }

            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = name,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { viewportSize = it }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = translation.x
                        translationY = translation.y
                    }
                    .transformable(
                        state = transformState,
                        // Keep horizontal page swipes available while the cover is at fit size.
                        canPan = { scale > 1.001f },
                    ),
                contentScale = ContentScale.Fit,
            )
            if (scale > 1.001f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable {
                            scale = 1f
                            translation = Offset.Zero
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("还原", fontSize = 12.sp, color = Color.White)
                }
            }
        } else {
            Text(
                text = "正在加载大图…",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun SongHeader(song: SongInfo, onCoverClick: () -> Unit) {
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
                .background(secondary.copy(alpha = 0.18f))
                .clickable(onClick = onCoverClick),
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
    songId: String,
    rank: String,
    constant: Double?,
    meta: SongMeta?,
    record: ScoreRecord?,
    tagDb: TagDatabase,
) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val onSurface = MiuixTheme.colorScheme.onSurface
    val notes: NoteCounts? = meta?.notes?.get(rank)
    val charter = meta?.charters?.get(rank).orEmpty()
    val tagItems = remember(tagDb, songId, rank) {
        val definitions = tagDb.definitions()
        val chart = runCatching { tagDb.chart(songId, rank) }.getOrNull()
        if (chart == null || chart.totalVotes < ChartTags.MIN_CHART_VOTES) {
            emptyList()
        } else {
            chart.votes.asSequence()
                .filter { it.value >= ChartTags.MIN_TAG_VOTES }
                .sortedByDescending { it.value }
                .mapNotNull { (id, votes) ->
                    definitions[id]?.name?.let { name -> name to votes }
                }
                .toList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.68f))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DifficultyBadge(rank, constant)
            Spacer(Modifier.weight(1f))
            if (record == null) {
                Text("未游玩", fontSize = 12.sp, color = secondary)
            } else {
                Image(
                    painter = painterResource(songGradeRes(record)),
                    contentDescription = null,
                    modifier = Modifier.height(20.dp),
                )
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
        if (rank != "LEGACY") {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "标签", fontSize = 10.sp, color = secondary)
                if (tagItems.isEmpty()) {
                    Text(
                        text = "投票过少，暂无法给出标签",
                        fontSize = 10.sp,
                        color = secondary.copy(alpha = 0.75f),
                    )
                } else {
                    tagItems.forEach { (name, votes) ->
                        TagChip("$name ×$votes")
                    }
                }
            }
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

/** Official Phigros grade artwork (drawable-nodpi/rank_*), same mapping as the overview. */
internal fun songGradeRes(record: ScoreRecord): Int = when {
    record.score >= 1_000_000 -> R.drawable.rank_phi
    record.score >= 960_000 -> if (record.fullCombo) R.drawable.rank_v_fc else R.drawable.rank_v
    record.score >= 920_000 -> R.drawable.rank_s
    record.score >= 880_000 -> R.drawable.rank_a
    record.score >= 820_000 -> R.drawable.rank_b
    record.score >= 700_000 -> R.drawable.rank_c
    else -> R.drawable.rank_f
}

@Composable
private fun TagChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(StateAccent.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = StateAccent,
        )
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
