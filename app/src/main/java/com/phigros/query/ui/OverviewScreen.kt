package com.phigros.query.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kyant.backdrop.Backdrop
import com.phigros.query.AppViewModel
import com.phigros.query.R
import com.phigros.query.data.CoverRepository
import com.phigros.query.data.DifficultyStat
import com.phigros.query.data.QueryResult
import com.phigros.query.data.ScoreRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun OverviewScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onOpenSearch: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val result = viewModel.result
    val transparentTopBar = liquidGlass || hasBackground
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    var listBounds by remember { mutableStateOf<Rect?>(null) }
    var exporting by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = if (exporting) "正在生成图片…" else "概览",
                color = if (transparentTopBar) Color.Transparent else MiuixTheme.colorScheme.surface,
                scrollBehavior = scrollBehavior,
                actions = {
                    OverviewSearchButton(
                        glass = liquidGlass,
                        backdrop = backdrop,
                        onClick = onOpenSearch,
                    )
                },
            )
        },
        containerColor = if (transparentTopBar) Color.Transparent else MiuixTheme.colorScheme.surface,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .padding(padding)
                .onGloballyPositioned { listBounds = it.boundsInWindow() },
            contentPadding = PaddingValues(
                start = ScreenHorizontalPadding,
                end = ScreenHorizontalPadding,
                top = 16.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (result == null) {
                item {
                    EmptyOverviewCard(liquidGlass, hasBackground, backdrop)
                }
            } else {
                item {
                    OverviewSummaryCard(result, liquidGlass, hasBackground, backdrop)
                }
                item {
                    Best30Card(result, liquidGlass, hasBackground, backdrop)
                }
                item {
                    B30AnalysisCard(result, liquidGlass, hasBackground, backdrop)
                }
                if (!exporting) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LongImageButton(
                                exporting = exporting,
                                onClick = {
                                val bounds = listBounds
                                val window = context.findActivity()?.window
                                if (bounds == null || window == null) {
                                    showToast(context, "页面尚未完成布局，请稍后再试")
                                } else {
                                    // The floating dock (64dp + 8dp padding) sits above the
                                    // navigation bar; keep it out of the capture rect.
                                    val navBottom = ViewCompat.getRootWindowInsets(view)
                                        ?.getInsets(WindowInsetsCompat.Type.navigationBars())
                                        ?.bottom ?: 0
                                    val dockSpace = with(density) { 80.dp.roundToPx() }
                                    val bottomLimit =
                                        view.rootView.height - navBottom - dockSpace
                                    scope.launch {
                                        exporting = true
                                        withFrameNanos { }
                                        try {
                                            val bitmap = exportLongImage(
                                                window,
                                                listState,
                                                bottomLimit,
                                            ) { listBounds }
                                            val where = withContext(Dispatchers.IO) {
                                                saveLongImage(context, bitmap, result.playerName)
                                            }
                                            bitmap.recycle()
                                            showToast(context, "长图已保存：$where")
                                        } catch (t: Throwable) {
                                            showToast(context, "保存长图失败：${t.message ?: "未知错误"}")
                                        } finally {
                                            exporting = false
                                        }
                                    }
                                }
                            },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            )
                            SharePosterButton(
                                exporting = exporting,
                                onClick = {
                                    scope.launch {
                                        exporting = true
                                        try {
                                            val bitmap = withContext(Dispatchers.Default) {
                                                renderSharePoster(context, result)
                                            }
                                            val where = withContext(Dispatchers.IO) {
                                                savePosterToGallery(context, bitmap, result.playerName)
                                            }
                                            bitmap.recycle()
                                            showToast(context, "分享图已保存：$where")
                                        } catch (t: Throwable) {
                                            showToast(
                                                context,
                                                "保存分享图失败：${t.message ?: "未知错误"}",
                                            )
                                        } finally {
                                            exporting = false
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyOverviewCard(
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateAccent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Leaderboard,
                    contentDescription = null,
                    tint = StateAccent,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Text(
                    "BEST 30",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "回到首页完成一次查分，这里会展示你的 Best 30 与成绩概览。",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun OverviewSummaryCard(
    result: QueryResult,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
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
            Row(verticalAlignment = Alignment.Top) {
                PlayerAvatar(avatarId = result.avatar, playerName = result.playerName)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = result.playerName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "更新于 ${result.updatedAt}",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.Bottom),
                    horizontalAlignment = Alignment.End,
                ) {
                    if (result.challengeModeRank > 0) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "CLG MOD",
                                modifier = Modifier.padding(end = 4.dp),
                                fontSize = 9.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            ChallengeBadge(result.challengeModeRank)
                        }
                    }
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = "RKS",
                            modifier = Modifier.padding(bottom = 5.dp),
                            fontSize = 9.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = formatRks(result.rankingScore),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StateAccent,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "存档信息",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            ThinDivider()
            Spacer(Modifier.height(10.dp))
            DifficultyStatsTable(result.statsByDifficulty)
        }
    }
}

@Composable
internal fun PlayerAvatar(avatarId: String, playerName: String, size: androidx.compose.ui.unit.Dp = 50.dp) {
    val context = LocalContext.current
    val assetName = when (avatarId) {
        "Cipher : /2&//<|0" -> "Cipher1"
        "Oblivion: PHIN" -> "OblivionPHIN"
        else -> avatarId
    }
    val bitmap = remember(avatarId) {
        if (assetName.isBlank()) {
            null
        } else {
            runCatching {
                context.assets.open("avatars/$assetName.png").use(BitmapFactory::decodeStream)
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .width(size * 1.36f)
            .height(size)
            .shadow(
                elevation = 10.dp,
                shape = ParallelogramShape,
                ambientColor = StateAccent,
                spotColor = StatePurple,
            )
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.85f), StateAccent),
                ),
                shape = ParallelogramShape,
            )
            .padding(2.5.dp)
            .clip(ParallelogramShape)
            .background(Brush.linearGradient(listOf(StateAccent, StatePurple))),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "玩家头像",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = playerName.take(1).uppercase(),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}

/** 平行四边形：上下边水平，左右边向左下倾斜，与 Phigros 官方资料卡一致。 */
private val ParallelogramShape = GenericShape { size, _ ->
    val slant = size.width * 0.24f
    moveTo(slant, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

@Composable
private fun DifficultyStatsTable(stats: List<DifficultyStat>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1.1f))
            listOf("EZ", "HD", "IN", "AT").forEach { rank ->
                Text(
                    text = rank,
                    modifier = Modifier.weight(1f),
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        StatTableRow("C", stats.map { it.clearCount }, MiuixTheme.colorScheme.onSurface)
        StatTableRow("FC", stats.map { it.fullComboCount }, StateCyan)
        StatTableRow("AP", stats.map { it.phiCount }, StateWarning)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "C 通关 · FC Full Combo · AP All Perfect",
            fontSize = 9.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun StatTableRow(label: String, values: List<Int>, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1.1f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        values.forEach { value ->
            Text(
                text = value.toString(),
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Gold used for the P1-P3 slot labels in the Best 30 card. */
private val PhiSlotGold = Color(0xFFD4AF37)

@Composable
private fun Best30Card(
    result: QueryResult,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateAccent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "BEST 30",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "AVG ${formatRks(result.b30Average)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = StateAccent,
                )
            }
            Spacer(Modifier.height(6.dp))
            val slots = result.b30Slots.ifEmpty { result.best }
            if (slots.isEmpty()) {
                Text(
                    text = "存档中还没有可用的游玩记录。",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                ThinDivider()
                // P1-P3: the three highest-constant phi charts; B1-B27: top 27
                // records. A chart may appear in both sections.
                val phiCount = result.phiSlotCount.coerceIn(0, slots.size)
                slots.forEachIndexed { index, record ->
                    val isPhi = index < phiCount
                    BestRow(
                        label = if (isPhi) "P${index + 1}" else "B${index - phiCount + 1}",
                        labelColor = if (isPhi) PhiSlotGold else StateAccent,
                        record = record,
                    )
                    when {
                        index == phiCount - 1 && slots.size > phiCount -> HeavyDivider()
                        index != slots.lastIndex -> ThinDivider()
                    }
                }
                if (result.b30Extra.isNotEmpty()) {
                    HeavyDivider()
                    // B28-B30 are listed for reference and excluded from RKS.
                    result.b30Extra.forEachIndexed { index, record ->
                        BestRow(
                            label = "B${28 + index}",
                            labelColor = Color.White,
                            record = record,
                        )
                        if (index != result.b30Extra.lastIndex) ThinDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun DiamondCover(record: ScoreRecord) {
    val context = LocalContext.current
    val cover by produceState<Bitmap?>(initialValue = null, record.songId) {
        value = CoverRepository.load(context, record.songId)
    }
    Box(
        modifier = Modifier
            .width(56.dp)
            .height(42.dp)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        MiuixTheme.colorScheme.onSurface.copy(alpha = 0.30f),
                        StateAccent.copy(alpha = 0.85f),
                    ),
                ),
                shape = ParallelogramShape,
            )
            .padding(1.5.dp)
            .clip(ParallelogramShape)
            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = cover
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = record.songName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = record.songName.take(1).uppercase(),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** Sections P1-P3 and B1-B27 are separated by a heavier rule. */
@Composable
private fun HeavyDivider() {
    Box(
        modifier = Modifier
            .padding(vertical = 10.dp)
            .fillMaxWidth()
            .height(2.dp)
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.30f)),
    )
}

@Composable
private fun BestRow(label: String, labelColor: Color, record: ScoreRecord) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(28.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = labelColor,
        )
        Spacer(Modifier.width(6.dp))
        DiamondCover(record)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = record.songName,
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(6.dp))
                RankBadge(record.rank)
            }
            Text(
                text = "${record.composer.ifBlank { "未知作曲" }} · ${formatDifficulty(record.difficulty)}",
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatScore(record.score),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(3.dp))
                Image(
                    painter = painterResource(gradeRes(record)),
                    contentDescription = gradeLabel(record),
                    modifier = Modifier.size(19.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            Text(
                text = "${formatAccuracy(record.accuracy)} · ${formatRks(record.effectiveRks)}",
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** Official Phigros grade artwork (drawable-nodpi/rank_*). */
private fun gradeRes(record: ScoreRecord): Int = when {
    record.score >= 1_000_000 -> R.drawable.rank_phi
    record.score >= 960_000 -> if (record.fullCombo) R.drawable.rank_v_fc else R.drawable.rank_v
    record.score >= 920_000 -> R.drawable.rank_s
    record.score >= 880_000 -> R.drawable.rank_a
    record.score >= 820_000 -> R.drawable.rank_b
    record.score >= 700_000 -> R.drawable.rank_c
    else -> R.drawable.rank_f
}

private fun gradeLabel(record: ScoreRecord): String = when {
    record.score >= 1_000_000 -> "All Perfect"
    record.fullCombo -> "Full Combo"
    else -> "评级"
}

/** Circular search button in the overview title bar, same size as the dock settings button. */
@Composable
private fun OverviewSearchButton(
    glass: Boolean,
    backdrop: Backdrop,
    onClick: () -> Unit,
) {
    val modifier = Modifier
        .size(56.dp)
    if (glass) {
        GlassSurface(
            accent = StateAccent,
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            shape = CircleShape,
            pressedScale = 1.04f,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = "搜索",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    } else {
        Box(
            modifier
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.92f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = "搜索",
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
