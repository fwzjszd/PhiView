package com.phigros.query.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.AppViewModel
import com.phigros.query.data.CoverRepository
import com.phigros.query.data.SongDatabase
import com.phigros.query.data.SongDetailRepository
import com.phigros.query.data.SongInfo
import com.phigros.query.data.SongMeta
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** A single chart entry: song + difficulty + its constant. */
private data class RandomPick(val song: SongInfo, val rank: String, val constant: Double)

/** Inclusive constant window used by the random draw. */
private data class RandomRange(val label: String, val min: Double, val max: Double)

private val RandomRanges = listOf(
    RandomRange("全部", 0.0, 99.0),
    RandomRange("≤ 12", 0.0, 12.0),
    RandomRange("12 – 14", 12.0, 14.0),
    RandomRange("14 – 16", 14.0, 16.0),
    RandomRange("≥ 16", 16.0, 99.0),
)

private val RandomRanks = listOf("EZ", "HD", "IN", "AT")

/** "工具" tab: a list of tool entries; tapping one opens its own page. */
@Composable
fun ToolsScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onOpenSearch: () -> Unit,
    onOpenRandomDraw: () -> Unit,
    onOpenPushSimulator: () -> Unit,
    onOpenChartTool: () -> Unit,
    onOpenTermDictionary: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val transparentTopBar = liquidGlass || hasBackground
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = "工具",
                color = if (transparentTopBar) Color.Transparent else MiuixTheme.colorScheme.surface,
                scrollBehavior = scrollBehavior,
            )
        },
        containerColor = if (transparentTopBar) Color.Transparent else MiuixTheme.colorScheme.surface,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .padding(padding),
            contentPadding = PaddingValues(
                start = ScreenHorizontalPadding,
                end = ScreenHorizontalPadding,
                top = 16.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "全部工具",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = secondary,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                )
            }
            item {
                ToolEntryRow(
                    icon = Icons.Rounded.Search,
                    title = "曲目查询",
                    subtitle = "按曲名、曲师或标签搜索曲目并查看详情",
                    accent = StateAccent,
                    onClick = onOpenSearch,
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                ToolEntryRow(
                    icon = Icons.Rounded.Casino,
                    title = "随机抽歌",
                    subtitle = "按难度与定数范围随机抽取一张谱面",
                    accent = StatePurple,
                    onClick = onOpenRandomDraw,
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                ToolEntryRow(
                    icon = Icons.Rounded.MenuBook,
                    title = "术语词典",
                    subtitle = "按两期教学视频的说法展示常见键型，并附可播放的示例谱面",
                    accent = StateWarning,
                    onClick = onOpenTermDictionary,
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                ToolEntryRow(
                    icon = Icons.Rounded.PlayCircle,
                    title = "谱面预览",
                    subtitle = "导入本地谱面文件并在内置模拟器中播放，附带示例谱面",
                    accent = StateSuccess,
                    onClick = onOpenChartTool,
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                ToolEntryRow(
                    icon = Icons.Rounded.TrendingUp,
                    title = "推分模拟器",
                    subtitle = "设定目标分数或 RKS，预估 B30 与总 RKS 变化",
                    accent = StateCyan,
                    onClick = onOpenPushSimulator,
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
        }
    }
}

/** One tappable row: icon, title, subtitle and a chevron. */
@Composable
private fun ToolEntryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = accent,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = secondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Dedicated page for the random draw, opened as a root sub-page. */
@Composable
internal fun RandomToolScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val records = viewModel.result?.allRecords.orEmpty()

    val songs by produceState<List<SongInfo>>(initialValue = emptyList()) {
        val database = SongDatabase(context.applicationContext)
        value = withContext(Dispatchers.IO) {
            database.ensureLoaded()
            database.allSongs()
        }
        val refreshed = withContext(Dispatchers.IO) { database.refreshLatest() }
        if (refreshed) value = withContext(Dispatchers.IO) { database.allSongs() }
    }

    var selectedRanks by remember { mutableStateOf(RandomRanks.toSet()) }
    var rangeIndex by remember { mutableIntStateOf(0) }
    var pick by remember { mutableStateOf<RandomPick?>(null) }
    var emptyHint by remember { mutableStateOf(false) }

    val range = RandomRanges[rangeIndex]
    val pool = remember(songs, selectedRanks, rangeIndex) {
        songs.flatMap { song ->
            song.difficulties.mapNotNull { (rank, constant) ->
                if (rank in selectedRanks && constant >= range.min && constant <= range.max) {
                    RandomPick(song, rank, constant)
                } else {
                    null
                }
            }
        }
    }

    fun draw() {
        if (pool.isEmpty()) {
            emptyHint = true
            pick = null
        } else {
            emptyHint = false
            pick = pool.random()
        }
    }

    BackHandler { onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .then(if (liquidGlass || hasBackground) Modifier else Modifier.background(surface)),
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
                    text = "随机抽歌",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .scrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = ScreenHorizontalPadding,
                    end = ScreenHorizontalPadding,
                    top = 8.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    RandomDrawCard(
                        selectedRanks = selectedRanks,
                        onToggleRank = { rank ->
                            selectedRanks = if (rank in selectedRanks) {
                                if (selectedRanks.size > 1) selectedRanks - rank else selectedRanks
                            } else {
                                selectedRanks + rank
                            }
                            emptyHint = false
                        },
                        rangeIndex = rangeIndex,
                        onRangeChange = {
                            rangeIndex = it
                            emptyHint = false
                        },
                        poolSize = pool.size,
                        emptyHint = emptyHint,
                        hasPicked = pick != null,
                        onDraw = ::draw,
                        liquidGlass = liquidGlass,
                        hasBackground = hasBackground,
                        backdrop = backdrop,
                    )
                }
                pick?.let { current ->
                    item {
                        RandomResultCard(
                            pick = current,
                            records = records,
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                        )
                    }
                }
                item { ToolsDisclaimer() }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RandomDrawCard(
    selectedRanks: Set<String>,
    onToggleRank: (String) -> Unit,
    rangeIndex: Int,
    onRangeChange: (Int) -> Unit,
    poolSize: Int,
    emptyHint: Boolean,
    hasPicked: Boolean,
    onDraw: () -> Unit,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StatePurple,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(StatePurple.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = StatePurple,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "抽选条件",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                    )
                    Text(
                        "按“谱面”均匀随机，可先缩小范围",
                        fontSize = 11.sp,
                        color = secondary,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("难度", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = secondary)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RandomRanks.forEach { rank ->
                    ToolChip(
                        text = rank,
                        selected = rank in selectedRanks,
                        accent = difficultyBadgeColor(rank),
                        onClick = { onToggleRank(rank) },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("定数范围", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = secondary)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RandomRanges.forEachIndexed { index, item ->
                    ToolChip(
                        text = item.label,
                        selected = index == rangeIndex,
                        accent = StateCyan,
                        onClick = { onRangeChange(index) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (emptyHint) "当前条件下没有谱面，请放宽筛选。" else "当前候选 $poolSize 张谱面",
                    fontSize = 11.sp,
                    color = if (emptyHint) Color(0xFFE8556D) else secondary,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onDraw,
                    colors = ButtonDefaults.buttonColors(
                        color = StatePurple,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (hasPicked) "再抽一次" else "抽一张",
                        fontSize = 13.sp,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun RandomResultCard(
    pick: RandomPick,
    records: List<com.phigros.query.data.ScoreRecord>,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val context = LocalContext.current
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val meta by produceState<SongMeta?>(initialValue = null, pick) {
        value = withContext(Dispatchers.IO) {
            SongDetailRepository.get(context).meta(pick.song.id)
        }
    }
    val cover by produceState<Bitmap?>(initialValue = null, pick) {
        value = withContext(Dispatchers.IO) {
            // A few songs ship one illustration per difficulty.
            val variant = if (pick.song.id.startsWith("WhatdoyouwantmorethanaHappyending", true)) {
                CoverRepository.loadRankVariant(context, pick.song.name, pick.rank)
            } else {
                null
            }
            variant ?: CoverRepository.loadHighRes(context, pick.song.id)
        }
    }
    val played = remember(records, pick) {
        records.firstOrNull {
            it.songId.removeSuffix(".0") == pick.song.id && it.rank == pick.rank
        }
    }
    val charter = meta?.charters?.get(pick.rank).orEmpty().ifBlank { "—" }
    val illustrator = meta?.illustrator.orEmpty().ifBlank { "—" }
    val notes = meta?.notes?.get(pick.rank)

    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StatePurple,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(196.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
            ) {
                val bitmap = cover
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = pick.song.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(StatePurple.copy(alpha = 0.5f), StateCyan.copy(alpha = 0.35f)),
                                ),
                            ),
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.45f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.82f),
                            ),
                        ),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp),
                ) {
                    Text(
                        text = pick.song.name,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = pick.song.composer,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.94f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f", pick.constant),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF16181C),
                    )
                    Text(
                        text = pick.rank,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF5B6068),
                    )
                }
            }

            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    InfoPair("CHART", charter, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    InfoPair("ILLUSTRATION", illustrator, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    InfoPair("BPM", meta?.bpm.orEmpty().ifBlank { "—" }, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    InfoPair("时长", meta?.length.orEmpty().ifBlank { "—" }, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    InfoPair("物量", notes?.total?.toString() ?: "—", Modifier.weight(1f))
                }

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("你的成绩", fontSize = 11.sp, color = secondary)
                    Spacer(Modifier.width(8.dp))
                    if (played != null) {
                        Image(
                            painter = painterResource(songGradeRes(played)),
                            contentDescription = null,
                            modifier = Modifier.height(24.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = String.format(Locale.US, "%d · %.2f%%", played.score, played.accuracy),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurface,
                        )
                    } else {
                        Text("未游玩", fontSize = 13.sp, color = secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoPair(label: String, value: String, modifier: Modifier = Modifier) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(modifier) {
        Text(label, fontSize = 9.sp, color = secondary, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ToolChip(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) accent else onSurface.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else onSurface.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun ToolsDisclaimer() {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Text(
        text = "随机抽歌按“谱面”均匀抽取，定数与谱面信息来自本地曲库；部分新曲需要联网补全。",
        fontSize = 11.sp,
        color = secondary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
    )
}
