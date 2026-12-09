package com.phigros.query.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.AppViewModel
import com.phigros.query.data.CoverRepository
import com.phigros.query.data.SongDatabase
import com.phigros.query.data.SongInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val SearchRanks = listOf("EZ", "HD", "IN", "AT")

/**
 * Standalone song search page. The search pill starts at the position of the
 * circular button in the overview title bar (56dp) and expands leftwards while
 * the page slides in and the bottom dock slides away.
 *
 * One row per song; its available difficulties are listed underneath.
 */
@Composable
fun SearchScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val records = viewModel.result?.allRecords.orEmpty()
    val transparent = liquidGlass || hasBackground
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    var query by remember { mutableStateOf("") }
    var rankFilter by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var detailSong by remember { mutableStateOf<SongInfo?>(null) }
    val focusRequester = remember { FocusRequester() }

    val songs by produceState<List<SongInfo>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) {
            val database = SongDatabase(context.applicationContext)
            database.ensureLoaded()
            database.allSongs()
        }
    }

    LaunchedEffect(Unit) { expanded = true }
    LaunchedEffect(songs.isNotEmpty()) {
        if (songs.isNotEmpty()) {
            delay(340)
            focusRequester.requestFocus()
        }
    }

    val filtered = remember(songs, query, rankFilter) {
        songs.asSequence()
            .filter { rankFilter == null || it.difficulties.containsKey(rankFilter) }
            .filter {
                query.isBlank() ||
                    it.name.contains(query, ignoreCase = true) ||
                    it.composer.contains(query, ignoreCase = true) ||
                    it.id.contains(query, ignoreCase = true)
            }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
            .toList()
    }

    val selected = detailSong
    if (selected != null) {
        SongDetailScreen(
            song = selected,
            records = records,
            transparent = transparent,
            onBack = { detailSong = null },
        )
        return
    }

    Box(
        Modifier
            .fillMaxSize()
            .then(if (transparent) Modifier else Modifier.background(surface)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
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
                SearchPill(
                    query = query,
                    onQueryChange = { query = it },
                    expanded = expanded,
                    focusRequester = focusRequester,
                    onClear = { query = "" },
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchFilterChip("全部", rankFilter == null) { rankFilter = null }
                SearchRanks.forEach { rank ->
                    SearchFilterChip(rank, rankFilter == rank) {
                        rankFilter = if (rankFilter == rank) null else rank
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "共 ${filtered.size} 首",
                    fontSize = 12.sp,
                    color = secondary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "点击查看谱面详情",
                    fontSize = 11.sp,
                    color = secondary.copy(alpha = 0.8f),
                )
            }

            when {
                songs.isEmpty() -> SearchEmptyState(
                    title = "正在载入曲目…",
                    subtitle = "首次打开需要加载本地曲目表。",
                )
                filtered.isEmpty() -> SearchEmptyState(
                    title = "没有找到匹配的曲目",
                    subtitle = "换个关键词或难度筛选试试。",
                )
                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filtered, key = { it.id }) { song ->
                        SearchResultRow(song) { detailSong = song }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    expanded: Boolean,
    focusRequester: FocusRequester,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "searchExpand",
    )
    BoxWithConstraints(
        modifier = modifier.height(56.dp),
    ) {
        val width = 56.dp + (maxWidth - 56.dp) * progress
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(width)
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(surface.copy(alpha = 0.92f))
                .border(1.dp, onSurface.copy(alpha = 0.08f), RoundedCornerShape(28.dp))
                .padding(start = 18.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (progress > 0.35f) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = onSurface,
                        fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(StateAccent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) {
                                Text(
                                    text = "搜索曲目或曲师",
                                    fontSize = 15.sp,
                                    color = secondary.copy(alpha = 0.8f),
                                )
                            }
                            inner()
                        }
                    },
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (query.isNotEmpty() && progress > 0.5f) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = secondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = if (query.isEmpty()) secondary else StateAccent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SearchFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (selected) {
                    StateAccent
                } else {
                    MiuixTheme.colorScheme.surface.copy(alpha = 0.72f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else onSurface.copy(alpha = 0.08f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else onSurface.copy(alpha = 0.72f),
        )
    }
}

@Composable
private fun SearchResultRow(song: SongInfo, onClick: () -> Unit) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val onSurface = MiuixTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchCover(song)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AutoShrinkText(
                text = song.name,
                modifier = Modifier.fillMaxWidth(),
                color = onSurface,
                fontSize = 14.sp,
                minFontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.composer.ifBlank { "未知曲师" },
                fontSize = 11.sp,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SearchRanks.filter { song.difficulties.containsKey(it) }.forEach { rank ->
                    DifficultyBadge(rank, song.difficulties[rank])
                }
            }
        }
    }
}

/** Difficulty colour used by the merged badge (EZ green / HD blue / IN red / AT purple). */
internal fun difficultyBadgeColor(rank: String): Color = when (rank.uppercase(Locale.ROOT)) {
    "EZ" -> Color(0xFF4CC38A)
    "HD" -> Color(0xFF4A90E2)
    "IN" -> Color(0xFFE8556D)
    "AT" -> Color(0xFFA57BD9)
    else -> StateAccent
}

/**
 * Translucent difficulty pill showing rank + constant, colour-coded per
 * difficulty. Used by both the search list and the chart detail cards.
 */
@Composable
internal fun DifficultyBadge(rank: String, constant: Double?) {
    val at = rank.equals("AT", ignoreCase = true)
    val color = difficultyBadgeColor(rank)
    val label = if (constant != null && constant > 0) {
        "$rank ${String.format(Locale.US, "%.1f", constant)}"
    } else {
        rank
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (at) Color(0xFF6E737B) else color.copy(alpha = 0.18f))
            .border(
                1.dp,
                if (at) Color.Transparent else color.copy(alpha = 0.35f),
                RoundedCornerShape(7.dp),
            )
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (at) Color.White else color,
        )
    }
}

@Composable
private fun SearchCover(song: SongInfo) {
    val context = LocalContext.current
    val cover by produceState<Bitmap?>(initialValue = null, song.id) {
        value = CoverRepository.load(context, song.id)
    }
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = cover
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = song.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            Text(
                text = song.name.take(1).uppercase(),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun SearchEmptyState(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f),
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}
