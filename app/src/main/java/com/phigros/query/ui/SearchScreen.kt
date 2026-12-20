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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.Backdrop
import com.phigros.query.AppViewModel
import com.phigros.query.data.CoverRepository
import com.phigros.query.data.SmartQuery
import com.phigros.query.data.SmartSearch
import com.phigros.query.data.SmartSong
import com.phigros.query.data.SongDatabase
import com.phigros.query.data.SongDetailRepository
import com.phigros.query.data.SongInfo
import com.phigros.query.data.SpSong
import com.phigros.query.data.SpSongDatabase
import com.phigros.query.data.TagDatabase
import com.phigros.query.data.TagDefinition
import com.phigros.query.data.TagDimension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val SearchRanks = listOf("EZ", "HD", "IN", "AT", "LEGACY")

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
    var smartMode by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var detailSong by remember { mutableStateOf<SongInfo?>(null) }
    var detailSp by remember { mutableStateOf<SpSong?>(null) }
    var selectedTags by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var showTagFilter by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    // Hoisted so the list keeps its scroll position while a detail page is shown.
    val listState = rememberLazyListState()

    val tagDb = remember { TagDatabase(context.applicationContext) }
    val tagDefs by produceState<Map<Int, TagDefinition>>(initialValue = emptyMap()) {
        value = withContext(Dispatchers.IO) { tagDb.definitions() }
    }
    val tagDims by produceState<List<TagDimension>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) { tagDb.dimensions() }
    }

    val songs by produceState<List<SongInfo>>(initialValue = emptyList()) {
        val database = SongDatabase(context.applicationContext)
        value = withContext(Dispatchers.IO) {
            database.ensureLoaded()
            database.allSongs()
        }
        // Always pull the latest catalog when the search page opens.
        val refreshed = withContext(Dispatchers.IO) { database.refreshLatest() }
        if (refreshed) {
            value = withContext(Dispatchers.IO) { database.allSongs() }
        }
    }

    // Smart-search enrich index (BPM / duration / note counts / tags). Built
    // once off the main thread; re-built if the song list is refreshed.
    val smartIndex by produceState<List<SmartSong>>(initialValue = emptyList(), songs, tagDefs) {
        if (songs.isEmpty()) return@produceState
        value = withContext(Dispatchers.IO) {
            val details = SongDetailRepository.get(context)
            details.ensureLoaded()
            val tagDbForIndex = TagDatabase(context.applicationContext)
            SmartSearch.buildIndex(songs, details, tagDbForIndex)
        }
    }
    val parsedQuery = remember(smartMode, query, tagDefs) {
        if (smartMode && query.isNotBlank()) {
            SmartSearch.parse(query, tagDefs.values.map { it.name })
        } else {
            SmartQuery()
        }
    }
    val smartResults = remember(smartIndex, parsedQuery) {
        if (smartMode && query.isNotBlank()) SmartSearch.execute(smartIndex, parsedQuery) else emptyList()
    }

    // Special / April Fools songs are standalone entries, never merged into the
    // regular difficulty list.
    val spSongs by produceState<List<SpSong>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) {
            SpSongDatabase(context.applicationContext).all()
        }
    }

    val legacySongIds = remember(records) {
        records.asSequence()
            .filter { it.rank == "LEGACY" }
            .map { it.songId.removeSuffix(".0") }
            .toSet()
    }

    LaunchedEffect(Unit) { expanded = true }
    LaunchedEffect(songs.isNotEmpty()) {
        if (songs.isNotEmpty()) {
            delay(340)
            focusRequester.requestFocus()
        }
    }

    val tagSongIds = remember(selectedTags, tagDefs) {
        if (selectedTags.isEmpty()) {
            null
        } else {
            selectedTags
                .flatMap { tagId -> tagDb.taggedCharts(tagId) }
                .map { it.songId.removeSuffix(".0") }
                .toSet()
        }
    }

    val smartActive = smartMode && query.isNotBlank() && parsedQuery.hasStructure
    val filtered = remember(
        songs, query, rankFilter, tagSongIds, legacySongIds,
        smartMode, smartActive, smartResults,
    ) {
        if (smartActive) {
            smartResults.map { it.info }
        } else {
            songs.asSequence()
                .filter {
                    when (rankFilter) {
                        null -> true
                        "LEGACY" -> it.id.removeSuffix(".0") in legacySongIds
                        else -> it.difficulties.containsKey(rankFilter)
                    }
                }
                .filter { tagSongIds == null || it.id.removeSuffix(".0") in tagSongIds }
                .filter {
                    query.isBlank() ||
                        it.name.contains(query, ignoreCase = true) ||
                        it.composer.contains(query, ignoreCase = true) ||
                        it.id.contains(query, ignoreCase = true)
                }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
                .toList()
        }
    }

    // SP songs have no constants or community tags, so they only show in the
    // unfiltered (or text-only) search.
    val spFiltered = remember(spSongs, query, rankFilter, selectedTags, smartActive) {
        if (rankFilter != null || selectedTags.isNotEmpty() || smartActive) {
            emptyList()
        } else {
            spSongs.filter {
                query.isBlank() ||
                    it.name.contains(query, ignoreCase = true) ||
                    it.uiName.contains(query, ignoreCase = true) ||
                    it.composer.contains(query, ignoreCase = true)
            }
        }
    }

    val selectedSp = detailSp
    if (selectedSp != null) {
        SpSongDetailScreen(
            song = selectedSp,
            transparent = transparent,
            onBack = { detailSp = null },
        )
        return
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (smartMode) StateAccent else onSurface.copy(alpha = 0.06f))
                        .clickable {
                            smartMode = !smartMode
                            query = ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = if (smartMode) "关闭智能搜索" else "开启智能搜索",
                        tint = if (smartMode) Color.White else onSurface.copy(alpha = 0.75f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                SearchPill(
                    query = query,
                    onQueryChange = { query = it },
                    expanded = expanded,
                    focusRequester = focusRequester,
                    onClear = { query = "" },
                    hint = if (smartMode) "试试：bpm最接近138" else "搜索曲目或曲师",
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
                SearchFilterChip(
                    label = if (selectedTags.isEmpty()) "筛选" else "筛选 · ${selectedTags.size}",
                    selected = selectedTags.isNotEmpty(),
                ) { showTagFilter = true }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "共 ${filtered.size + spFiltered.size} 首",
                    fontSize = 12.sp,
                    color = secondary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (smartActive) "智能搜索 · 按匹配度排序" else "点击查看谱面详情",
                    fontSize = 11.sp,
                    color = StateAccent,
                )
            }

            if (smartActive && parsedQuery.explanation.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StateAccent.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = StateAccent,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "我理解为：${parsedQuery.explanation}",
                        fontSize = 11.sp,
                        color = onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            when {
                songs.isEmpty() -> SearchEmptyState(
                    title = "正在载入曲目…",
                    subtitle = "首次打开需要加载本地曲目表。",
                )
                smartMode && query.isNotBlank() && !parsedQuery.hasStructure -> SearchEmptyState(
                    title = "试试这样问",
                    subtitle = "bpm最接近138 / 定数13以上的IN / 时长超过3分钟 / 曲师是Frums",
                )
                filtered.isEmpty() && spFiltered.isEmpty() -> SearchEmptyState(
                    title = "没有找到匹配的曲目",
                    subtitle = if (smartActive) "换个说法或放宽条件试试。" else "换个关键词或难度筛选试试。",
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filtered, key = { it.id }) { song ->
                        SearchResultRow(
                            song = song,
                            hasLegacy = song.id.removeSuffix(".0") in legacySongIds,
                        ) { detailSong = song }
                    }
                    if (spFiltered.isNotEmpty()) {
                        item(key = "sp-header") {
                            Text(
                                text = "愚人节 / SP 特殊曲目",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = secondary,
                                modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
                            )
                        }
                        items(spFiltered, key = { it.id }) { sp ->
                            SpSearchRow(sp) { detailSp = sp }
                        }
                    }
                }
            }
        }

        if (showTagFilter) {
            TagFilterDialog(
                defs = tagDefs,
                dims = tagDims,
                selected = selectedTags,
                onToggle = { id ->
                    selectedTags = if (id in selectedTags) selectedTags - id else selectedTags + id
                },
                onClear = { selectedTags = emptySet() },
                onDismiss = { showTagFilter = false },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagFilterDialog(
    defs: Map<Int, TagDefinition>,
    dims: List<TagDimension>,
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val groups = remember(defs, dims) {
        val used = HashSet<Int>()
        val result = ArrayList<Pair<String, List<TagDefinition>>>()
        dims.forEach { dim ->
            val tags = defs.values
                .filter { it.id !in used && dim.id in it.parentIds }
                .sortedBy { it.name }
            tags.forEach { used += it.id }
            if (tags.isNotEmpty()) result += dim.name to tags
        }
        val rest = defs.values.filter { it.id !in used }.sortedBy { it.name }
        if (rest.isNotEmpty()) result += "其他" to rest
        result
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(surface)
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "筛选标签",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "重置",
                    fontSize = 13.sp,
                    color = StateAccent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onClear)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (selected.isEmpty()) {
                    "可多选，命中任一标签的曲目会显示"
                } else {
                    "已选 ${selected.size} 个标签"
                },
                fontSize = 11.sp,
                color = secondary,
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                groups.forEach { (title, tags) ->
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = secondary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tags.forEach { tag ->
                            TagToggleChip(
                                text = tag.name,
                                selected = tag.id in selected,
                                onClick = { onToggle(tag.id) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StateAccent)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "完成",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun TagToggleChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (selected) StateAccent else onSurface.copy(alpha = 0.06f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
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
private fun SearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    expanded: Boolean,
    focusRequester: FocusRequester,
    onClear: () -> Unit,
    hint: String = "搜索曲目或曲师",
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
                                    text = hint,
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
private fun SearchResultRow(song: SongInfo, hasLegacy: Boolean, onClick: () -> Unit) {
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
                if (hasLegacy) {
                    DifficultyBadge("LEGACY", null)
                }
            }
        }
    }
}

/** Per-difficulty accent colours (EZ green / HD blue / IN red / AT purple, LEGACY grey). */
internal fun difficultyBadgeColor(rank: String): Color = when (rank.uppercase(Locale.ROOT)) {
    "EZ" -> Color(0xFF4CC38A)
    "HD" -> Color(0xFF4A90E2)
    "IN" -> Color(0xFFE8556D)
    "AT" -> Color(0xFFA57BD9)
    "LEGACY" -> Color(0xFF6E737B)
    "SP" -> Color(0xFFB08948)
    else -> StateAccent
}

/**
 * Translucent difficulty pill showing rank + constant, colour-coded per
 * difficulty. Used by both the search list and the chart detail cards.
 */
@Composable
internal fun DifficultyBadge(rank: String, constant: Double?) {
    val at = rank.equals("AT", ignoreCase = true)
    // Solid fill in the difficulty colour (AT stays grey); text is white.
    val background = if (at) Color(0xFF6E737B) else difficultyBadgeColor(rank)
    val label = if (constant != null && constant > 0) {
        "$rank ${String.format(Locale.US, "%.1f", constant)}"
    } else {
        rank
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

@Composable
private fun SearchCover(song: SongInfo) {
    val context = LocalContext.current
    val cover by produceState<Bitmap?>(initialValue = null, song.id) {
        value = CoverRepository.load(context, song.id)
    }
    val bitmap = cover
    if (bitmap != null) {
        // No frame or clipping: show the whole cover, height slightly under the row height.
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = song.name,
            modifier = Modifier.height(56.dp),
            contentScale = ContentScale.Fit,
        )
    } else {
        Text(
            text = song.name.take(1).uppercase(),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(44.dp),
        )
    }
}

@Composable
private fun SpSearchRow(sp: SpSong, onClick: () -> Unit) {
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
        SpCover(sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AutoShrinkText(
                text = sp.name,
                modifier = Modifier.fillMaxWidth(),
                color = onSurface,
                fontSize = 14.sp,
                minFontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = sp.composer.ifBlank { "未知曲师" },
                fontSize = 11.sp,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DifficultyBadge("SP", null)
                Text(
                    text = "${sp.charts.size} 个特殊谱面",
                    fontSize = 10.sp,
                    color = secondary,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
    }
}

@Composable
private fun SpCover(sp: SpSong) {
    val context = LocalContext.current
    val cover by produceState<Bitmap?>(initialValue = null, sp.id) {
        value = CoverRepository.loadExternal(
            context = context,
            cacheKey = sp.id,
            urls = listOf(sp.illustration, sp.illustrationBig),
        )
    }
    val bitmap = cover
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = sp.name,
            modifier = Modifier.height(56.dp),
            contentScale = ContentScale.Fit,
        )
    } else {
        Text(
            text = sp.name.take(1).uppercase(),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(44.dp),
        )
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
