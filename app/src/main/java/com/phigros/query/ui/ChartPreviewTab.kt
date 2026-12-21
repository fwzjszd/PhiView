package com.phigros.query.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phigros.query.R
import com.phigros.query.data.ChartLoadResult
import com.phigros.query.data.ChartPreview
import com.phigros.query.data.ChartRepository
import com.phigros.query.data.NoteType
import com.phigros.query.data.PreviewBlockArea
import com.phigros.query.data.PreviewLine
import com.phigros.query.data.PreviewNote
import com.phigros.query.data.ScoreRecord
import com.phigros.query.data.SettingsStore
import com.phigros.query.data.SongInfo
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Overview / chart preview switch shown under the song detail title. */
@Composable
internal fun SongDetailTabs(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        listOf("概览", "谱面预览").forEachIndexed { index, label ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) StateAccent else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) Color.White else onSurface.copy(alpha = 0.7f),
                )
            }
        }
    }
}

/**
 * Chart preview tab of the song detail page.
 *
 * Charts are fetched from the official chart JSON source (see
 * [ChartRepository]) the first time a difficulty is opened and then cached, so
 * the page also works offline.
 */
@Composable
internal fun ChartPreviewTab(
    song: SongInfo,
    records: List<ScoreRecord>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val played = remember(records, song.id) {
        records.filter { it.songId.removeSuffix(".0") == song.id }.associateBy { it.rank }
    }
    val ranks = remember(song, played) {
        SearchRanks.filter { song.difficulties.containsKey(it) || played.containsKey(it) }
    }
    var rank by remember(song.id) { mutableStateOf(ranks.lastOrNull() ?: "IN") }
    // Bumped by the retry / refresh buttons; any value above zero bypasses the
    // cached chart file so a broken download can be fetched again.
    var refresh by remember(song.id) { mutableStateOf(0) }
    var result by remember(song.id, rank) { mutableStateOf<ChartLoadResult?>(null) }

    LaunchedEffect(song.id, rank, refresh) {
        result = null
        result = ChartRepository.get(context).load(song.id, rank, refresh = refresh > 0)
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (ranks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "暂无可用谱面。",
                    fontSize = 12.sp,
                    color = secondary,
                )
            }
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ranks.forEach { item ->
                ChartRankChip(
                    rank = item,
                    constant = song.difficulties[item],
                    selected = item == rank,
                    onClick = { if (item != rank) rank = item },
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        when (val state = result) {
            null -> ChartLoading(Modifier.weight(1f))
            is ChartLoadResult.Failure -> ChartMessage(
                message = state.message,
                onRetry = { refresh++ },
                modifier = Modifier.weight(1f),
            )
            is ChartLoadResult.Success -> ChartPlayer(
                chart = state.chart,
                fromCache = state.fromCache,
                onRefresh = { refresh++ },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ChartRankChip(
    rank: String,
    constant: Double?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val color = difficultyBadgeColor(rank)
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) color else MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else onSurface.copy(alpha = 0.08f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = rank,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Color.White else onSurface.copy(alpha = 0.72f),
        )
        if (constant != null && constant > 0) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = String.format(Locale.US, "%.1f", constant),
                fontSize = 10.sp,
                color = if (selected) Color.White.copy(alpha = 0.85f) else onSurface.copy(alpha = 0.55f),
            )
        }
    }
}

@Composable
private fun ChartLoading(modifier: Modifier = Modifier) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                color = StateAccent,
                strokeWidth = 2.5.dp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "正在获取谱面文件…",
                fontSize = 12.sp,
                color = secondary,
            )
        }
    }
}

@Composable
private fun ChartMessage(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Text(
                text = message,
                fontSize = 12.sp,
                color = secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(StateAccent)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "重试",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
internal fun ChartPlayer(
    chart: ChartPreview,
    fromCache: Boolean = true,
    onRefresh: (() -> Unit)? = null,
    hint: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val textures = rememberNoteTextures()
    val soundPlayer = remember(context) { HitSoundPlayer(context.applicationContext) }
    DisposableEffect(soundPlayer) {
        onDispose { soundPlayer.release() }
    }
    val hitPoints = remember(chart) { buildHitPoints(chart) }
    // A held note's impact effect keeps looping until its tail; look back far
    // enough to still find a hold whose head landed seconds before [time].
    val hitFxLookback = remember(hitPoints) {
        (hitPoints.maxOfOrNull { it.holdDuration } ?: 0f) + HIT_FX_DURATION
    }
    val duration = chart.duration.coerceAtLeast(1f)
    var time by remember(chart) { mutableFloatStateOf(0f) }
    var playing by remember(chart) { mutableStateOf(false) }
    // Width / height of the visible play field. Phigros renders 16:9..4:3;
    // default to 16:9 (the aspect of a typical phone in landscape).
    var ratio by remember(chart) { mutableFloatStateOf(16f / 9f) }
    var ratioExpanded by remember(chart) { mutableStateOf(false) }
    // Horizontal mirror of the whole chart (left ↔ right).
    var mirrored by remember(chart) { mutableStateOf(false) }
    // Simulated hits: official click animation + hit sound when notes reach
    // their judge line. Off by default.
    var simulateClicks by remember(chart) { mutableStateOf(false) }
    // Green glow on the note(s) whose hit moment is nearest to the current
    // preview time. Off by default.
    var highlightNearest by remember(chart) { mutableStateOf(false) }

    // Hit-feedback timing offset: positive delays the simulation (sound + hit
    // effect) behind the falling notes, negative advances it. The chart's own
    // root `offset` is folded in so every chart keeps its base timing.
    val settingsStore = remember(context) { SettingsStore(context.applicationContext) }
    var offsetMs by remember { mutableStateOf(settingsStore.chartAudioOffsetMs) }
    val offsetSec = (offsetMs + chart.offsetSec * 1000f) / 1000f
    var offsetExpanded by remember { mutableStateOf(false) }
    fun updateOffset(ms: Int) {
        offsetMs = ms.coerceIn(-SettingsStore.MAX_CHART_OFFSET_MS, SettingsStore.MAX_CHART_OFFSET_MS)
        settingsStore.chartAudioOffsetMs = offsetMs
    }

    // Triggers the hit sounds for notes whose hit time falls in (fromTime, toTime].
    // Long jumps (seeks) are ignored so scrubbing never bursts the sound pool.
    // [offsetSec] shifts the feedback window against the (unshifted) picture.
    val triggerHits: (Float, Float) -> Unit = remember(hitPoints, soundPlayer, offsetSec) {
        { fromTime, toTime ->
            if (toTime > fromTime && toTime - fromTime <= MAX_HIT_TRIGGER_SECONDS) {
                val start = upperBound(hitPoints, fromTime - offsetSec)
                val end = upperBound(hitPoints, toTime - offsetSec)
                if (end > start) {
                    var taps = 0
                    var drags = 0
                    var flicks = 0
                    for (index in start until end) {
                        when (hitPoints[index].type) {
                            NoteType.DRAG -> drags++
                            NoteType.FLICK -> flicks++
                            else -> taps++
                        }
                    }
                    if (taps > 0) soundPlayer.play(NoteType.TAP, taps)
                    if (drags > 0) soundPlayer.play(NoteType.DRAG, drags)
                    if (flicks > 0) soundPlayer.play(NoteType.FLICK, flicks)
                }
            }
        }
    }

    // Playback: advance the preview clock with the frame callback so the
    // scrolling matches real time; when simulated clicks are enabled the same
    // clock fires the hit sounds and paints the hit animation.
    LaunchedEffect(playing, chart, triggerHits, simulateClicks) {
        if (!playing) return@LaunchedEffect
        var last = 0L
        while (isActive) {
            withFrameNanos { frame ->
                if (last != 0L) {
                    val old = time
                    val next = old + (frame - last) / 1_000_000_000f
                    val target = next.coerceAtMost(duration)
                    if (simulateClicks) triggerHits(old, target)
                    time = target
                    if (next >= duration) {
                        playing = false
                    }
                }
                last = frame
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        // The preview surface itself is exactly the selected aspect ratio, so
        // there is no dead band above or below it: the canvas *is* the visible
        // play field. If the ratio would need more height than the column has
        // left, it is fitted to that height and centred instead.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            contentAlignment = Alignment.Center,
        ) {
            val byWidth = maxWidth / ratio
            val canvasHeight = if (byWidth <= maxHeight) byWidth else maxHeight
            val canvasWidth = canvasHeight * ratio
            Box(
                modifier = Modifier
                    .size(canvasWidth, canvasHeight)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ChartBackground)
                    .pointerInput(chart) {
                        detectVerticalDragGestures { _, dragAmount ->
                            playing = false
                            val delta = dragAmount / size.height * SECONDS_PER_SCREEN
                            time = (time - delta).coerceIn(0f, duration)
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawChart(
                        chart = chart,
                        time = time,
                        textures = textures,
                        ratio = ratio,
                        mirrored = mirrored,
                        simulateClicks = simulateClicks,
                        hitPoints = hitPoints,
                        hitFxLookback = hitFxLookback,
                        highlightNearest = highlightNearest,
                        hitFxOffsetSec = offsetSec,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        RatioSelector(
            ratio = ratio,
            expanded = ratioExpanded,
            onToggle = { ratioExpanded = !ratioExpanded },
            onRatioChange = { ratio = it },
        )
        Spacer(Modifier.height(6.dp))
        MirrorButton(
            mirrored = mirrored,
            onToggle = { mirrored = !mirrored },
        )
        Spacer(Modifier.height(6.dp))
        SimulateClickButton(
            enabled = simulateClicks,
            onToggle = { simulateClicks = !simulateClicks },
        )
        Spacer(Modifier.height(6.dp))
        NearestHighlightButton(
            enabled = highlightNearest,
            onToggle = { highlightNearest = !highlightNearest },
        )
        Spacer(Modifier.height(6.dp))
        OffsetSelector(
            offsetMs = offsetMs,
            chartOffsetMs = (chart.offsetSec * 1000f).roundToInt(),
            expanded = offsetExpanded,
            onToggle = { offsetExpanded = !offsetExpanded },
            onOffsetChange = { updateOffset(it) },
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (!playing && time >= duration - 0.001f) time = 0f
                playing = !playing
            }) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "暂停" else "播放",
                    tint = onSurface,
                )
            }
            Text(
                text = "${formatClock(time)} / ${formatClock(duration)}",
                fontSize = 12.sp,
                color = secondary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "物量 ${chart.noteCount} · BPM ${formatBpm(chart.bpm)}",
                fontSize = 11.sp,
                color = secondary,
            )
            if (onRefresh != null) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "重新下载谱面",
                        tint = secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Slider(
            value = time,
            onValueChange = {
                playing = false
                time = it
            },
            valueRange = 0f..duration,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = StateAccent,
                activeTrackColor = StateAccent,
                inactiveTrackColor = onSurface.copy(alpha = 0.16f),
            ),
        )
        Text(
            text = hint ?: if (fromCache) {
                "上下拖动浏览谱面 · 点按“屏幕比例”可切换显示区"
            } else {
                "上下拖动浏览谱面 · 点按“屏幕比例”可切换显示区 · 首次预览需下载约 1 MB 谱面文件"
            },
            fontSize = 10.sp,
            color = secondary.copy(alpha = 0.8f),
        )
    }
}

/** Full-width toggle bar for mirroring the chart left ↔ right. */
@Composable
private fun MirrorButton(
    mirrored: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (mirrored) StateAccent else MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .clickable(onClick = onToggle)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "谱面镜像",
            fontSize = 12.sp,
            fontWeight = if (mirrored) FontWeight.SemiBold else FontWeight.Normal,
            color = if (mirrored) Color.White else onSurface.copy(alpha = 0.55f),
        )
    }
}

/** Full-width toggle bar for the simulated hit animation + hit sounds. */
@Composable
private fun SimulateClickButton(
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) StateAccent else MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .clickable(onClick = onToggle)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "模拟点击",
            fontSize = 12.sp,
            fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
            color = if (enabled) Color.White else onSurface.copy(alpha = 0.55f),
        )
    }
}

/** Full-width toggle bar for the green highlight on the nearest notes. */
@Composable
private fun NearestHighlightButton(
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) StateAccent else MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .clickable(onClick = onToggle)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "最近 note 高亮",
            fontSize = 12.sp,
            fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
            color = if (enabled) Color.White else onSurface.copy(alpha = 0.55f),
        )
    }
}

/** Rizline-style non-uniform offset step: ±100 → 1ms, ±200 → 2ms, else 5ms. */
private fun offsetStep(ms: Int): Int = when (kotlin.math.abs(ms)) {
    in 0..100 -> 1
    in 101..200 -> 2
    else -> 5
}

/** Snap an arbitrary slider value (ms) onto the non-uniform step grid. */
private fun snapOffset(ms: Float): Int {
    val clamped = ms.roundToInt().coerceIn(-SettingsStore.MAX_CHART_OFFSET_MS, SettingsStore.MAX_CHART_OFFSET_MS)
    val step = offsetStep(clamped)
    return (clamped / step) * step
}

private fun formatOffsetMs(ms: Int): String = when {
    ms > 0 -> "+$ms ms"
    else -> "$ms ms"
}

/**
 * The "延迟调整" control: a header chip showing the effective value and — when
 * expanded — a ±500 ms slider with fine −/+ steps and a reset button. Automatic
 * calibration lives on the Settings page. [chartOffsetMs] is the chart's own
 * root offset, folded in for display only (the slider edits the user's global
 * [offsetMs]).
 */
@Composable
private fun OffsetSelector(
    offsetMs: Int,
    chartOffsetMs: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOffsetChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val effective = offsetMs + chartOffsetMs
    Column(modifier.fillMaxWidth()) {
        Row(modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "延迟调整", fontSize = 12.sp, color = onSurface)
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatOffsetMs(effective),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = StateAccent,
            )
            if (chartOffsetMs != 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "(含谱面 ${formatOffsetMs(chartOffsetMs)})",
                    fontSize = 9.sp,
                    color = secondary,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "自动校准在设置页",
                fontSize = 9.sp,
                color = secondary,
            )
            Spacer(Modifier.width(8.dp))
            Text(text = if (expanded) "收起 ▲" else "展开 ▼", fontSize = 10.sp, color = secondary)
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "-${SettingsStore.MAX_CHART_OFFSET_MS}", fontSize = 10.sp, color = secondary)
                Slider(
                    value = offsetMs.toFloat(),
                    onValueChange = { onOffsetChange(snapOffset(it)) },
                    valueRange = -SettingsStore.MAX_CHART_OFFSET_MS.toFloat()..SettingsStore.MAX_CHART_OFFSET_MS.toFloat(),
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = StateAccent,
                        activeTrackColor = StateAccent,
                        inactiveTrackColor = onSurface.copy(alpha = 0.16f),
                    ),
                )
                Text(text = "+${SettingsStore.MAX_CHART_OFFSET_MS}", fontSize = 10.sp, color = secondary)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val step = offsetStep(offsetMs)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .clickable { onOffsetChange((offsetMs - step).coerceIn(-SettingsStore.MAX_CHART_OFFSET_MS, SettingsStore.MAX_CHART_OFFSET_MS)) }
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(text = "-$step", fontSize = 11.sp, color = onSurface) }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .clickable { onOffsetChange((offsetMs + step).coerceIn(-SettingsStore.MAX_CHART_OFFSET_MS, SettingsStore.MAX_CHART_OFFSET_MS)) }
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(text = "+$step", fontSize = 11.sp, color = onSurface) }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .clickable { onOffsetChange(0) }
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(text = "归零", fontSize = 11.sp, color = onSurface) }
                Spacer(Modifier.weight(1f))
                Text(text = "正值=反馈延后", fontSize = 9.sp, color = secondary)
            }
        }
    }
}

private const val CALIB_BPM = 120f
private const val CALIB_BEAT_NS = 60_000_000_000L / CALIB_BPM.toLong() // 500 ms
private const val CALIB_SAMPLE_COUNT = 4
/**
 * A tap is attributed to the beat whose sound most recently played ("floor"
 * attribution), so audio-output delay + reaction time is measured as a positive
 * (late) deviation instead of being rounded into the next beat. If a tap lands
 * this late (ms) inside a beat, attribute it to the NEXT beat instead — this
 * keeps taps that anticipate the next beat from reading as a ~500 ms late tap.
 * Must stay strictly below one beat (500 ms).
 */
private const val CALIB_LATE_SPLIT_MS = 350f
/** How long a falling calibration note is visible before reaching the line. */
private const val CALIB_APPROACH_SEC = 1.5f
/** Beats per calibration bar (4/4). */
private const val CALIB_BEATS_PER_BAR = 4
/** The last beat of a bar (index 3, the 4th note) is the accent (reference) beat. */
private const val CALIB_ACCENT_BEAT = 3
/** White tap marker lifetime, in nanoseconds. */
private const val CALIB_MARKER_NS = 600_000_000L
/** A fading white marker left on the judge line by a tap. */
private data class CalibMarker(val xRatio: Float, val bornNano: Long)

/**
 * 参照 Phigros「谱面延时」官方界面的随节拍校准：
 * 黄色判定线 + note 从上方落下 + 落线时播放击打音；玩家跟着节拍，在 note
 * 落到判定线的瞬间点击，可在判定线上留下白色标记（与官方白线一致）。
 * 采集每次「重音 note」点击相对其落线时刻的偏差，取平均后吸附到步进网格。
 *
 * 关键：节拍音、note 落线与点击偏差都基于同一个 System.nanoTime() 单调时钟
 * （在第一个 frame 里把 Choreographer 时钟锚定到 nanoTime），因此采样值包含
 * 设备的音频输出延迟 + 触控延迟——这正是延迟补偿要测的量。玩家跟连续节拍
 * 预判点击（而非对单声做刺激-反应），可压低人为反应时间的影响。
 */
@Composable
internal fun CalibrationPanel(
    currentOffsetMs: Int,
    chartOffsetMs: Int,
    soundPlayer: HitSoundPlayer,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    var running by remember { mutableIntStateOf(0) } // 0 idle, 1 running, 2 done
    val samples = remember { mutableStateListOf<Float>() }
    var suggestion by remember { mutableIntStateOf(0) }

    // Live preview clock (nanoseconds) drives the falling notes; updated each frame.
    // Uses System.nanoTime() so taps and note timing share one monotonic base.
    var nowNanos by remember { mutableLongStateOf(0L) }
    // One sample per beat: track which beats have already been sampled. Every
    // beat is a valid sample opportunity (not just the accent), so audio delay
    // can never leave the user with zero samples.
    val tappedBeats = remember { mutableStateListOf<Int>() }
    // White marker lines the player's taps leave on the judge line: (xRatio, bornNano).
    val markers = remember { mutableStateListOf<CalibMarker>() }

    // Metronome + note-fall clock. Both the beat instants (when notes hit the
    // line and the click sound fires) and the player's taps use System.nanoTime()
    // as a single monotonic base, so the measured deviation reflects device
    // audio-output + touch latency rather than a clock-offset artifact.
    var startNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        if (running != 1) return@LaunchedEffect
        samples.clear()
        tappedBeats.clear()
        markers.clear()
        startNanos = 0L
        var lastBeat = -1
        while (isActive && running == 1) {
            withFrameNanos { _ ->
                val now = System.nanoTime()
                if (startNanos == 0L) startNanos = now
                nowNanos = now - startNanos
                val beat = (nowNanos / CALIB_BEAT_NS).toInt()
                if (beat > lastBeat) {
                    val from = maxOf(lastBeat + 1, beat - 1)
                    for (b in from..beat) {
                        // Every beat clicks; accents use a brighter crystal sound.
                        soundPlayer.play(if (b % CALIB_BEATS_PER_BAR == CALIB_ACCENT_BEAT) NoteType.FLICK else NoteType.TAP)
                    }
                    lastBeat = beat
                }
                // Drop expired white markers.
                val cutoff = now - CALIB_MARKER_NS
                while (markers.isNotEmpty() && markers[0].bornNano < cutoff) {
                    markers.removeAt(0)
                }
            }
        }
    }

    // Current beat index, derived from the same clock as the tap timestamp.
    val currentBeat = (nowNanos / CALIB_BEAT_NS).toInt()

    Column(
        modifier = modifier.padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "随节拍校准", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "跟着节拍点击：每一拍落线时点一下，最亮的那拍是重音。系统会记录每次点击相对节拍的偏差，采满 $CALIB_SAMPLE_COUNT 次给出建议值。点得越贴判定线越准。",
            fontSize = 12.sp,
            color = secondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))

        // Judge-line playfield, modelled on the official calibration screen.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ChartBackground)
                .pointerInput(running) {
                    detectTapGestures { offset ->
                        if (running != 1) {
                            if (running == 0) running = 1
                            return@detectTapGestures
                        }
                        // Tap timestamp read at the exact touch instant, on the
                        // same nanoTime base as the beat clock.
                        val tapNanos = System.nanoTime() - startNanos
                        // Attribute the tap to the beat whose sound most recently
                        // played (floor), NOT the geometrically nearest beat. With
                        // audio-output delay + reaction time a tap lands late; floor
                        // keeps that as a positive deviation on the correct beat.
                        // Only taps anticipating the upcoming beat (landing in the
                        // last CALIB_LATE_SPLIT_MS of a beat) roll forward.
                        var beat = tapNanos / CALIB_BEAT_NS
                        var deviationMs = (tapNanos - beat * CALIB_BEAT_NS) / 1_000_000f
                        if (deviationMs > CALIB_LATE_SPLIT_MS) {
                            beat += 1
                            deviationMs = (tapNanos - beat * CALIB_BEAT_NS) / 1_000_000f
                        }
                        val beatInt = beat.toInt()
                        if (beatInt in tappedBeats) return@detectTapGestures
                        tappedBeats.add(beatInt)
                        // Any tap is now a valid sample; no ±half-beat rejection,
                        // so even a heavily delayed device can complete sampling.
                        markers.add(CalibMarker(offset.x / size.width.coerceAtLeast(1), System.nanoTime()))
                        samples.add(deviationMs)
                        if (samples.size >= CALIB_SAMPLE_COUNT) {
                            suggestion = snapOffset(samples.sum() / samples.size)
                            running = 2
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val lineY = size.height * 0.72f
                val noteW = 26.dp.toPx()
                val noteH = 18.dp.toPx()

                // Falling notes: draw the ones whose approach window is on screen.
                val approachNanos = (CALIB_APPROACH_SEC * 1_000_000_000f).toLong()
                val firstBeat = maxOf(0, currentBeat - 1)
                val lastBeat = currentBeat + 3
                for (b in firstBeat..lastBeat) {
                    val hitNanos = b * CALIB_BEAT_NS
                    val age = nowNanos - hitNanos // >0 = already passed the line
                    val y = lineY + age.toFloat() / approachNanos * lineY
                    if (y < -noteH || y > size.height + noteH) continue
                    val accent = b % CALIB_BEATS_PER_BAR == CALIB_ACCENT_BEAT
                    // Alternating x lanes, deterministic.
                    val lane = ((b % 4) + 4) % 4
                    val x = size.width * (0.2f + 0.2f * lane)
                    val color = if (accent) Color(0xFFFFD54F) else Color(0xFFE6C86A)
                    drawRect(
                        color = color,
                        topLeft = Offset(x - noteW / 2f, y - noteH / 2f),
                        size = Size(noteW, noteH),
                    )
                }

                // Horizontal judge line (yellow, like the official screen).
                drawLine(
                    color = Color(0xFFFFE082),
                    start = Offset(0f, lineY),
                    end = Offset(size.width, lineY),
                    strokeWidth = 3.dp.toPx(),
                )

                // White tap markers, fading out.
                val nowNano = System.nanoTime()
                for (m in markers) {
                    val ageNs = nowNano - m.bornNano
                    val alpha = (1f - ageNs.toFloat() / CALIB_MARKER_NS).coerceIn(0f, 1f)
                    if (alpha <= 0f) continue
                    val x = m.xRatio * size.width
                    drawLine(
                        color = Color.White.copy(alpha = alpha),
                        start = Offset(x, lineY - 22.dp.toPx()),
                        end = Offset(x, lineY + 22.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }

            if (running == 0) {
                Text(
                    text = "点击开始",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else if (running == 1) {
                Text(
                    text = "已采样 ${samples.size} / $CALIB_SAMPLE_COUNT",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (samples.isNotEmpty()) {
            Text(
                text = "采样：" + samples.joinToString("  ") { formatOffsetMs(it.roundToInt()) },
                fontSize = 11.sp,
                color = secondary,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (running == 2) {
            Text(
                text = "建议偏移 ${formatOffsetMs(suggestion)}" +
                    if (chartOffsetMs != 0) "（谱面另含 ${formatOffsetMs(chartOffsetMs)}）" else "",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = StateAccent,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(StateAccent)
                        .clickable { onApply(suggestion) }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(text = "应用", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.SemiBold) }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .clickable { samples.clear(); tappedBeats.clear(); markers.clear(); nowNanos = 0L; running = 1 }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(text = "重来", fontSize = 13.sp, color = onSurface) }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "当前偏移 ${formatOffsetMs(currentOffsetMs + chartOffsetMs)}",
            fontSize = 11.sp,
            color = secondary,
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 22.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) { Text(text = "返回", fontSize = 12.sp, color = onSurface) }
    }
}

/** A named landscape aspect ratio offered in the "屏幕比例" selector. */
private data class RatioPreset(val label: String, val value: Float)

/**
 * Common landscape aspect ratios within the range Phigros actually renders:
 * from 16:9 (widest) to 4:3 (tallest). No "adaptive" / ultra-wide option —
 * anything outside this band would show geometry the game never displays.
 * 16:9 is the default and matches the phone screenshot/video frame.
 */
private val RATIO_PRESETS = listOf(
    RatioPreset("16:9", 16f / 9f),
    RatioPreset("游戏 88:52", 880f / 520f),
    RatioPreset("16:10", 16f / 10f),
    RatioPreset("3:2", 3f / 2f),
    RatioPreset("4:3", 4f / 3f),
)

/** Phigros only ever renders between 16:9 and 4:3. */
private const val RATIO_MIN = 4f / 3f
private const val RATIO_MAX = 16f / 9f

/** Human label for the currently selected ratio. */
private fun formatRatio(ratio: Float): String {
    RATIO_PRESETS.firstOrNull { kotlin.math.abs(it.value - ratio) < 0.005f }?.let { return it.label }
    return String.format(Locale.US, "%.2f", ratio)
}

/** The "屏幕比例" control: a toggle chip, a row of presets and a free slider. */
@Composable
private fun RatioSelector(
    ratio: Float,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRatioChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "屏幕比例",
                fontSize = 12.sp,
                color = onSurface,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatRatio(ratio),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = StateAccent,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (expanded) "收起 ▲" else "展开 ▼",
                fontSize = 10.sp,
                color = secondary,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RATIO_PRESETS.forEach { preset ->
                    val active = kotlin.math.abs(preset.value - ratio) < 0.005f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) StateAccent else MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                            .clickable { onRatioChange(preset.value) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = preset.label,
                            fontSize = 11.sp,
                            color = if (active) Color.White else onSurface.copy(alpha = 0.75f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "4:3", fontSize = 10.sp, color = secondary)
                Slider(
                    value = ratio.coerceIn(RATIO_MIN, RATIO_MAX),
                    onValueChange = onRatioChange,
                    valueRange = RATIO_MIN..RATIO_MAX,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = StateAccent,
                        activeTrackColor = StateAccent,
                        inactiveTrackColor = onSurface.copy(alpha = 0.16f),
                    ),
                )
                Text(text = "16:9", fontSize = 10.sp, color = secondary)
            }
        }
    }
}

private val ChartBackground = Color(0xFF0C1017)

// Palette of the Phigros 4.0.0 noise field ("噪域"), tuned against the official
// AE template (region.aep, shipped by HL_Storia): its solid layers are a
// near-black maroon #2F0304, an ember orange #98350A and white, run through
// fractal noise → mosaic → levels → find edges → Deep Glow. The result reads
// as a dark red static sheet with ember/white-hot grains and a pale boiling
// rim wrapped in a hot red halo.
private val BlockBaseColor = Color(0xFF551213)
private val BlockEdgeColor = Color(0xFFFFD9CC)
private val BlockGlowColor = Color(0xFFD0202F)
private val BlockReadyColor = Color(0xFFFF7A88)

/** Gold used for judge lines that are currently active (visible) on screen. */
private val JudgeLineGold = Color(0xFFFFD04A)

/** Bright green glow used to mark the note(s) closest to their judge line. */
private val NearestHighlightGreen = Color(0xFF3DFF7A)

/** Seconds a block blinks in its "ready" phase right before it activates. */
private const val BLOCK_READY_SECONDS = 0.5f

/**
 * Official note sprites (PigeonGames) as shipped by public renderers such as
 * PhiStudio. Heights below follow the texture aspect ratio so the notes keep the
 * proportions they have in game.
 */
private const val TAP_RATIO = 100f / 989f
private const val DRAG_RATIO = 60f / 989f
private const val FLICK_RATIO = 200f / 989f

/** Official note sprites, noise-field frames and hit-effect frames, built once per screen. */
private class NoteTextures(
    val tap: ImageBitmap?,
    val drag: ImageBitmap?,
    val flick: ImageBitmap?,
    val hold: ImageBitmap?,
    val tapHl: ImageBitmap?,
    val dragHl: ImageBitmap?,
    val flickHl: ImageBitmap?,
    val holdHl: ImageBitmap?,
    val noise: List<ImageBitmap>,
    val hitFx: List<ImageBitmap>,
)

/**
 * Geometry of the official multi-press ("双押") highlight sprites. Each HL
 * texture is the base note texture plus a 50 px glow margin on every side
 * (tap: 989×100 → 1089×200, drag: 989×60 → 1089×160, flick: 989×200 →
 * 1089×300; hold: 989×2000 → 1062×2048), so it is drawn around the normal
 * note rect with these factors to keep the note itself in place.
 */
private const val HL_WIDTH_SCALE = 1089f / 989f
private const val HL_TAP_HEIGHT_SCALE = 200f / 100f
private const val HL_DRAG_HEIGHT_SCALE = 160f / 60f
private const val HL_FLICK_HEIGHT_SCALE = 300f / 200f
private const val HL_HOLD_WIDTH_SCALE = 1062f / 989f
private const val HL_HOLD_HEIGHT_SCALE = 2048f / 2000f
private const val HL_HOLD_TOP_PAD = 49f / 2000f

/** Highlight state of one note in the current frame. */
private enum class NoteHighlight { NONE, GREEN, YELLOW, BOTH }

/** Tolerance for treating two hit times as simultaneous (seconds). */
private const val MULTI_HIT_TOLERANCE = 0.002f

/** Tolerance for picking every note tied as nearest to the judge line (seconds). */
private const val NEAREST_HIT_TOLERANCE = 0.001f

/**
 * Official hit-effect animation ("NewHitFx"): 30 frames played at 60 fps,
 * 0.5 seconds in total. The frames are a white alpha mask tinted by the
 * SpriteRenderer colour in game (Perfect: #FFECA0 @ 0.8824).
 */
private const val HIT_FX_FRAME_COUNT = 30
private const val HIT_FX_DURATION = 0.5f
private const val HIT_FX_SIZE_FACTOR = 1.35f
private const val HIT_FX_ALPHA = 0.8824f
private const val HIT_FX_PARTICLES = 4
private const val HIT_FX_PARTICLE_LIFETIME = 0.5f
private val HitFxColor = Color(0xFFFFECA0)

/**
 * Speckle frames of the Phigros 4.0 noise field. The AE template builds the
 * sheet from fractal noise run through Mosaic (chunky cells), Levels/Hue
 * Saturation (maroon → ember orange → white-hot, with sparse scan-line bands)
 * and re-evolves it constantly, so consecutive frames share almost no grains.
 * A handful of pre-generated frames cycled at ~24 fps reads as the same
 * boiling red static while staying cheap to draw.
 */
private const val NOISE_FRAME_COUNT = 6
private const val NOISE_FRAME_SIZE = 512
private const val NOISE_FRAME_FPS = 24f

/**
 * One static frame, matched against the official capture: the sheet is almost
 * entirely deep maroon (90% of pixels sit around #4x1020), dusted with sparse
 * warm-pale specks and only ~1% hot grains. Most pixels keep a low alpha so
 * the sheet stays translucent and the field below reads through; no bright
 * scan-line bands (those blew the whole area out to pink).
 */
private fun createNoiseFrame(seed: Int): ImageBitmap {
    val random = java.util.Random(seed.toLong())
    val size = NOISE_FRAME_SIZE
    val pixels = IntArray(size * size)
    var y = 0
    // Slow variation across the tile so the static has soft cloudy patches
    // instead of a flat random field.
    val cloud = Array(16) { FloatArray(16) { random.nextFloat() } }
    while (y < size) {
        val cellHeight = 1 + random.nextInt(2) // 1..2 px fine grain
        val cloudRow = ((y * 16) / size).coerceIn(0, 15)
        var x = 0
        while (x < size) {
            val cellWidth = 1 + random.nextInt(2)
            val cloudCol = ((x * 16) / size).coerceIn(0, 15)
            val cloudShade = cloud[cloudRow][cloudCol] * 0.6f +
                cloud[(cloudRow + 1) and 15][cloudCol] * 0.4f
            val roll = random.nextFloat()
            val alpha: Int
            val rgb: Int
            when {
                // ~1.5% warm pale dust grains
                roll < 0.015f -> {
                    val hot = random.nextFloat() < 0.22f
                    if (hot) {
                        rgb = 0xFFF3DCC0.toInt() // white-hot grain (warm, not pink)
                        alpha = 150 + random.nextInt(80)
                    } else {
                        rgb = 0xFFC98B72.toInt() // dim warm dust
                        alpha = 70 + random.nextInt(70)
                    }
                }
                // ~8% slightly lighter maroon grains
                roll < 0.095f -> {
                    rgb = 0xFF7A1D18.toInt()
                    alpha = 55 + random.nextInt(55)
                }
                // remaining 90%: very dark, low-alpha maroon variation
                else -> {
                    val shade = (cloudShade * 26f).toInt()
                    rgb = (0xFF33080A.toInt() + shade)
                    alpha = 8 + random.nextInt(30)
                }
            }
            val endX = minOf(x + cellWidth, size)
            val endY = minOf(y + cellHeight, size)
            for (py in y until endY) {
                val row = py * size
                for (px in x until endX) pixels[row + px] = (alpha shl 24) or (rgb and 0x00FFFFFF)
            }
            x = endX
        }
        y += cellHeight
    }
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    return bitmap.asImageBitmap()
}

@Composable
private fun rememberNoteTextures(): NoteTextures {
    val context = LocalContext.current
    return remember(context) {
        NoteTextures(
            tap = loadNoteTexture(context, R.drawable.note_click),
            drag = loadNoteTexture(context, R.drawable.note_drag),
            flick = loadNoteTexture(context, R.drawable.note_flick),
            hold = loadNoteTexture(context, R.drawable.note_hold, maxSize = 256),
            tapHl = loadNoteTexture(context, R.drawable.note_click_hl, maxSize = 1024),
            dragHl = loadNoteTexture(context, R.drawable.note_drag_hl, maxSize = 1024),
            flickHl = loadNoteTexture(context, R.drawable.note_flick_hl, maxSize = 1024),
            holdHl = loadNoteTexture(context, R.drawable.note_hold_hl, maxSize = 256),
            noise = List(NOISE_FRAME_COUNT) { createNoiseFrame(7919 * it + 17) },
            hitFx = loadHitFxFrames(context),
        )
    }
}

/** Decodes the bundled official hit-effect frames in playback order. */
private fun loadHitFxFrames(context: Context): List<ImageBitmap> = buildList {
    for (index in 0 until HIT_FX_FRAME_COUNT) {
        val name = String.format(Locale.US, "hitfx/nhit_%02d.png", index)
        runCatching {
            context.assets.open(name).use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()?.let(::add)
    }
}

/** Decodes a bundled sprite, downsampled so a frame never samples the full 989 px width. */
private fun loadNoteTexture(context: Context, resId: Int, maxSize: Int = 512): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(context.resources, resId, bounds)
    var sample = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / sample > maxSize) sample *= 2
    BitmapFactory.decodeResource(
        context.resources,
        resId,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inScaled = false
        },
    )?.asImageBitmap()
}.getOrNull()

/**
 * Phira / official chart coordinate constant. An official note's
 * `floorPosition` is the integral of the judge-line speed and equals roughly
 * seconds × speed-unit. The renderer divides it by HEIGHT_RATIO to get world
 * units, where the screen is 2 units tall — so one full screen spans
 * `2 × HEIGHT_RATIO` floor units (≈1.663), independent of the screen ratio.
 *
 * Calibrated directly against the official "Desultory Signals [HD]" chart
 * confirmation video (640×360, 16:9): at 40s three drag notes whose floor
 * spacing is 0.4677 sat exactly 101 px apart, i.e. 216 px/unit = 360/1.663.
 * Earlier versions that divided by the aspect ratio (or used the magic 6)
 * were off by ≈1.8× / ≈3.6× — that was the wrong note spacing and speed.
 */
private const val HEIGHT_RATIO = 0.83175f

/** Floor units covered by one full screen height — ratio independent. */
private const val UNITS_PER_SCREEN = 2f * HEIGHT_RATIO

/** Seconds of chart scrolled by one full-canvas drag at speed 1. */
private const val SECONDS_PER_SCREEN = UNITS_PER_SCREEN

/** Fade-out time of a hold body after its tail reaches the judge line. */
private const val NOTE_FADE_SECONDS = 0.16f

/** Short fade at the judge line for a hit Tap / Drag / Flick (they stop there). */
private const val NOTE_HIT_FADE_SECONDS = 0.05f

/**
 * The on-screen rectangle the chart is drawn into, for a given width/height
 * [ratio] (always within 4:3..16:9). The rectangle is the largest of that
 * ratio that fits inside the canvas and is centred, so on a portrait phone a
 * landscape band appears in the middle; only its interior is painted.
 */
private data class DisplayField(val left: Float, val top: Float, val width: Float, val height: Float)

private fun displayField(width: Float, height: Float, ratio: Float): DisplayField {
    var fieldWidth = width
    var fieldHeight = fieldWidth / ratio
    if (fieldHeight > height) {
        fieldHeight = height
        fieldWidth = fieldHeight * ratio
    }
    return DisplayField(
        left = (width - fieldWidth) / 2f,
        top = (height - fieldHeight) / 2f,
        width = fieldWidth,
        height = fieldHeight,
    )
}

/**
 * Draws one frame of the chart: every judge line at its position for [time],
 * with the notes of that line.
 *
 * Coordinates follow the official format: `moveX` is 0–1 across the play
 * field, `moveY` is 0–1 from bottom to top, `positionX` is about ±9 across the
 * field and `floorPosition` is a scroll distance measured in judge line units.
 *
 * X uses the official unit (1 X = 0.05625 W, full width ±8.889 X). Y follows
 * the authoritative formula: a note sits `note.floorPosition - line.floorPosition`
 * floor units away from its judge line (the chart's `speed` field is already
 * baked into `floorPosition`, so it must not be applied again), and one screen
 * spans `2 × HEIGHT_RATIO` such units (ratio independent — verified against the
 * official video). Anything outside [field] is cropped with [clipRect].
 */
private fun DrawScope.drawChart(
    chart: ChartPreview,
    time: Float,
    textures: NoteTextures,
    ratio: Float,
    mirrored: Boolean = false,
    simulateClicks: Boolean = false,
    hitPoints: List<HitPoint> = emptyList(),
    hitFxLookback: Float = HIT_FX_DURATION,
    highlightNearest: Boolean = false,
    hitFxOffsetSec: Float = 0f,
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return

    val field = displayField(width, height, ratio)
    if (field.width <= 0f || field.height <= 0f) return

    val scaleX = field.width * 0.05625f
    // One screen height always spans UNITS_PER_SCREEN floor units, whatever
    // the display ratio — this is what the official video shows (216 px per
    // unit on a 360 px tall frame).
    val scaleY = field.height / UNITS_PER_SCREEN
    val noteWidth = field.width * 0.135f
    val lineStroke = 1.4.dp.toPx()

    // Only the visible play area is painted; the rest stays plain background.
    clipRect(
        left = field.left,
        top = field.top,
        right = field.left + field.width,
        bottom = field.top + field.height,
    ) {
        // Mirroring flips every painted element (fields, judge lines, notes)
        // around the vertical centre line of the visible play field.
        withTransform({
            if (mirrored) {
                scale(
                    scaleX = -1f,
                    scaleY = 1f,
                    pivot = Offset(field.left + field.width / 2f, field.top + field.height / 2f),
                )
            }
        }) {
        // Noise fields are translucent background sheets: draw them first so
        // judge lines and notes always read on top, exactly as official
        // captures show.
        val noiseFrames = textures.noise
        val noise = noiseFrames[(time * NOISE_FRAME_FPS).toInt().mod(noiseFrames.size)]
        drawBlockAreas(chart.blockAreas, time, noise, field)

        // Time distance from the playhead to the closest note, evaluated once
        // per frame; every note tied for that distance gets the green glow.
        val nearestDelta = if (highlightNearest) nearestHitDelta(hitPoints, time) else Float.MAX_VALUE

        for (line in chart.lines) {
            val lineAlpha = line.alpha(time).coerceIn(0f, 1f)
            // A judge line can be fully transparent while its notes keep
            // falling (very common in official charts: "invisible lines").
            // Disappear events only fade the line itself — never skip the line
            // outright, or its notes would vanish too.

            val lineX = field.left + field.width * line.moveX(time)
            val lineY = field.top + field.height - field.height * line.moveY(time)
            val positionY = line.positionY(time)
            // Charts store rotation in degrees; the canvas y axis points down,
            // so the sign is flipped like the game does.
            val degrees = -line.rotation(time)

            rotate(degrees = degrees, pivot = Offset(lineX, lineY)) {
                if (lineAlpha > 0.02f) {
                    // Lines that are visible on screen are the ones actively
                    // judging; highlight them in gold instead of plain white.
                    drawLine(
                        color = JudgeLineGold.copy(alpha = 0.62f * lineAlpha),
                        start = Offset(lineX - field.width, lineY),
                        end = Offset(lineX + field.width, lineY),
                        strokeWidth = lineStroke,
                    )
                }
                line.above.forEach { note ->
                    drawPreviewNote(
                        note = note,
                        above = true,
                        lineX = lineX,
                        lineY = lineY,
                        positionY = positionY,
                        time = time,
                        scaleX = scaleX,
                        scaleY = scaleY,
                        noteWidth = noteWidth,
                        viewportWidth = field.width,
                        viewportHeight = field.height,
                        textures = textures,
                        highlight = noteHighlight(note, time, hitPoints, highlightNearest, nearestDelta),
                    )
                }
                line.below.forEach { note ->
                    drawPreviewNote(
                        note = note,
                        above = false,
                        lineX = lineX,
                        lineY = lineY,
                        positionY = positionY,
                        time = time,
                        scaleX = scaleX,
                        scaleY = scaleY,
                        noteWidth = noteWidth,
                        viewportWidth = field.width,
                        viewportHeight = field.height,
                        textures = textures,
                        highlight = noteHighlight(note, time, hitPoints, highlightNearest, nearestDelta),
                    )
                }
            }
        }
        if (simulateClicks) {
            // The falling picture stays on [time]; only the impact feedback
            // (animation) is shifted by the timing offset.
            drawHitEffects(
                points = hitPoints,
                time = time - hitFxOffsetSec,
                field = field,
                scaleX = scaleX,
                noteWidth = noteWidth,
                frames = textures.hitFx,
                lookback = hitFxLookback,
            )
        }
        }
    }
}

/** One note arriving on its judge line, reduced to what the click effect needs. */
private class HitPoint(
    val time: Float,
    val type: Int,
    /** End of visibility for this note: hold tail (or head) plus fade time. */
    val visibleUntil: Float,
    /** Hold duration in seconds; 0 for one-shot Tap / Drag / Flick notes. */
    val holdDuration: Float = 0f,
    /** Judge line the note belongs to; its pose is sampled when the effect is drawn. */
    val line: PreviewLine,
    /** Official `positionX` of the note, offset along the rotated line. */
    val noteX: Float,
    /** True when at least one other note hits at the same moment. */
    var multi: Boolean = false,
)

/** Seconds of preview time a single hit sound trigger may cover. */
private const val MAX_HIT_TRIGGER_SECONDS = 0.25f

/** Collects every note's hit moment, sorted by time for cheap window queries. */
private fun buildHitPoints(chart: ChartPreview): List<HitPoint> {
    val points = ArrayList<HitPoint>(chart.noteCount.coerceAtLeast(0))
    fun addLine(line: PreviewLine) {
        line.above.forEach { note -> points += hitPointOf(line, note) }
        line.below.forEach { note -> points += hitPointOf(line, note) }
    }
    chart.lines.forEach(::addLine)
    points.sortBy { it.time }
    // Mark simultaneous hits: two or more notes landing on a judge line in the
    // same instant are an official multi-press ("双押") and get the yellow glow.
    var start = 0
    while (start < points.size) {
        var end = start + 1
        while (end < points.size && points[end].time - points[start].time <= MULTI_HIT_TOLERANCE) end++
        if (end - start >= 2) {
            for (index in start until end) points[index].multi = true
        }
        start = end
    }
    return points
}

private fun hitPointOf(line: PreviewLine, note: PreviewNote): HitPoint {
    val t = note.time
    return HitPoint(
        time = t,
        type = note.type,
        visibleUntil = t + note.hold.coerceAtLeast(0f) + NOTE_FADE_SECONDS,
        holdDuration = note.hold.coerceAtLeast(0f),
        line = line,
        noteX = note.x,
    )
}

/** True when a multi-press hits at [time] (or within the simultaneity window). */
private fun hasMultiHit(points: List<HitPoint>, time: Float): Boolean {
    if (points.isEmpty()) return false
    var low = 0
    var high = points.size
    val from = time - MULTI_HIT_TOLERANCE
    while (low < high) {
        val mid = (low + high) ushr 1
        if (points[mid].time < from) low = mid + 1 else high = mid
    }
    val until = time + MULTI_HIT_TOLERANCE
    var index = low
    while (index < points.size && points[index].time <= until) {
        if (points[index].multi) return true
        index++
    }
    return false
}

/**
 * Smallest time distance between [time] and any note that is still visible.
 * Holds count by their head arrival time; a note that already faded out is
 * ignored so the glow moves on to the next incoming note.
 */
private fun nearestHitDelta(points: List<HitPoint>, time: Float): Float {
    var best = Float.MAX_VALUE
    for (point in points) {
        if (time > point.visibleUntil) continue
        val delta = abs(point.time - time)
        if (delta < best) best = delta
    }
    return best
}

private fun noteHighlight(
    note: PreviewNote,
    time: Float,
    points: List<HitPoint>,
    highlightNearest: Boolean,
    nearestDelta: Float,
): NoteHighlight {
    val multi = hasMultiHit(points, note.time)
    val nearest = highlightNearest && nearestDelta < Float.MAX_VALUE &&
        abs(abs(note.time - time) - nearestDelta) <= NEAREST_HIT_TOLERANCE
    // Both cues can apply at once: a multi-press keeps the official yellow
    // highlight and gets the green nearest-note outline around it.
    return when {
        multi && nearest -> NoteHighlight.BOTH
        multi -> NoteHighlight.YELLOW
        nearest -> NoteHighlight.GREEN
        else -> NoteHighlight.NONE
    }
}

/** First index whose time is >= [time]. */
private fun lowerBound(points: List<HitPoint>, time: Float): Int {
    var low = 0
    var high = points.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (points[mid].time < time) low = mid + 1 else high = mid
    }
    return low
}

/** First index whose time is > [time]. */
private fun upperBound(points: List<HitPoint>, time: Float): Int {
    var low = 0
    var high = points.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (points[mid].time <= time) low = mid + 1 else high = mid
    }
    return low
}

/**
 * Paints the official hit effect for every note hit at or before [time]: the
 * 30-frame NewHitFx animation (tinted with the Perfect colour) plus the four
 * white square particles emitted by the in-game particle system.
 *
 * One-shot notes (Tap / Drag / Flick) show a single pass of the animation. A
 * Hold keeps the effect alive for as long as it is pressed — the animation and
 * its particle burst reloop every [HIT_FX_DURATION] seconds until the hold
 * tail, matching how the game keeps the impact under a held note. Only the
 * very first hit makes a sound (see [triggerHits]); the loops are visual only.
 *
 * [lookback] is the chart's longest hold duration plus one cycle, so the query
 * window reaches back far enough to find a hold whose head landed seconds ago.
 * One-shot effects stay at the judge line pose of their hit time. A Hold is
 * still pressed on its line, so its effect follows the line pose until the tail.
 * Holds are painted after one-shot hits so a multi-press never covers them.
 */
private fun DrawScope.drawHitEffects(
    points: List<HitPoint>,
    time: Float,
    field: DisplayField,
    scaleX: Float,
    noteWidth: Float,
    frames: List<ImageBitmap>,
    lookback: Float = HIT_FX_DURATION,
) {
    if (points.isEmpty() || frames.isEmpty()) return
    val start = lowerBound(points, time - lookback)
    val end = upperBound(points, time)
    val effectSize = noteWidth * HIT_FX_SIZE_FACTOR
    val unit = effectSize / 2.56f
    val particleSquare = 0.3f * unit
    val initialRadius = 0.2f * unit
    val speedScale = effectSize / 6.4f

    for (pass in 0..1) for (index in start until end) {
        val event = points[index]
        val age = time - event.time
        if (age < 0f) continue
        // A Hold replays the impact animation on a loop for its whole pressed
        // span; one-shot notes play it once. Loops are visual only — the hit
        // sound still fires just once at the head (see triggerHits).
        val isHold = event.holdDuration > 0f
        if (isHold != (pass == 1)) continue
        // Round up to whole animation cycles so the loop ends cleanly at a
        // frame boundary just after the hold tail, instead of cutting mid-pass.
        val activeUntil = if (isHold) {
            kotlin.math.ceil(event.holdDuration / HIT_FX_DURATION)
                .coerceAtLeast(1f) * HIT_FX_DURATION
        } else HIT_FX_DURATION
        if (age >= activeUntil) continue
        val cycle = (age / HIT_FX_DURATION).toInt()
        val cycleAge = age - cycle * HIT_FX_DURATION

        val poseTime = if (isHold) kotlin.math.min(time, event.time + event.holdDuration) else event.time
        val radians = Math.toRadians((-event.line.rotation(poseTime)).toDouble())
        val offset = scaleX * event.noteX
        val centerX = field.left + field.width * event.line.moveX(poseTime) + (offset * cos(radians)).toFloat()
        val centerY = field.top + field.height * (1f - event.line.moveY(poseTime)) + (offset * sin(radians)).toFloat()

        // Four white axis-aligned squares flung outwards; each spawns 10 ms
        // after the previous one and fades linearly over 0.5 s.
        val seedBase = (event.time * 1000f).toLong() * 2654435761L
            .xor((event.noteX * 1000f).toLong() * 40503L)
            .xor(index.toLong() * 2246822519L)
            // Vary the particle pattern per loop so a held note's repeated
            // bursts do not look like one frozen frame on a timer.
            .xor(cycle.toLong() * 1013904223L)
        for (k in 0 until HIT_FX_PARTICLES) {
            val particleAge = cycleAge - k / 100f
            if (particleAge < 0f || particleAge > HIT_FX_PARTICLE_LIFETIME) continue
            val random = java.util.Random(seedBase xor ((k + 1).toLong() * 1013904223L))
            random.nextFloat()
            random.nextFloat()
            val angle = random.nextFloat() * (2f * PI.toFloat())
            val speed = (15f + random.nextFloat() * 20f) * speedScale
            val radius = initialRadius * (1f - 0.2f * random.nextFloat())
            val travelled = speed / 5f * (1f - kotlin.math.exp(-5f * particleAge))
            val px = centerX + cos(angle) * (radius + travelled)
            val py = centerY + sin(angle) * (radius + travelled)
            val alpha = HIT_FX_ALPHA * (1f - particleAge / HIT_FX_PARTICLE_LIFETIME)
            drawRect(
                color = Color.White.copy(alpha = alpha),
                topLeft = Offset(px - particleSquare / 2f, py - particleSquare / 2f),
                size = Size(particleSquare, particleSquare),
            )
        }

        val frameIndex = (cycleAge / HIT_FX_DURATION * frames.size).toInt().coerceIn(0, frames.size - 1)
        val half = effectSize / 2f
        drawImage(
            image = frames[frameIndex],
            dstOffset = IntOffset(
                (centerX - half).roundToInt(),
                (centerY - half).roundToInt(),
            ),
            dstSize = IntSize(
                effectSize.roundToInt().coerceAtLeast(1),
                effectSize.roundToInt().coerceAtLeast(1),
            ),
            alpha = HIT_FX_ALPHA,
            colorFilter = ColorFilter.tint(HitFxColor, BlendMode.SrcIn),
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** Lifecycle phase of a noise field at a given time. */
private enum class BlockPhase { HIDDEN, READY, ACTIVE, FADING }

private fun PreviewBlockArea.phase(time: Float): BlockPhase = when {
    time < appearTime || time >= disappearTime -> BlockPhase.HIDDEN
    time >= enableTime && time < disableTime -> BlockPhase.ACTIVE
    time >= enableTime - BLOCK_READY_SECONDS && time < enableTime -> BlockPhase.READY
    time >= disableTime -> BlockPhase.FADING
    else -> BlockPhase.HIDDEN
}

/**
 * Draws all noise fields of one frame.
 *
 * Subtract blocks are never painted — they carve holes out of the other blocks
 * so the notes underneath stay visible, matching `isSubtract` in the game.
 * Normal blocks are a translucent red static sheet which hides notes below it
 * while active, with a blinking "ready" phase just before activation.
 */
private fun DrawScope.drawBlockAreas(
    areas: List<PreviewBlockArea>,
    time: Float,
    noise: ImageBitmap?,
    field: DisplayField,
) {
    if (areas.isEmpty()) return

    // Union of all subtract blocks that are currently visible.
    var holes: Path? = null
    for (area in areas) {
        if (!area.isSubtract || area.phase(time) == BlockPhase.HIDDEN) continue
        val path = blockPath(area, time, field) ?: continue
        holes = holes?.let { Path.combine(PathOperation.Union, it, path) } ?: path
    }

    for (area in areas) {
        if (area.isSubtract) continue
        val phase = area.phase(time)
        if (phase == BlockPhase.HIDDEN) continue
        val path = blockPath(area, time, field) ?: continue
        val visible = holes?.let { Path.combine(PathOperation.Difference, path, it) } ?: path
        if (visible.isEmpty) continue
        drawBlock(visible, area, phase, time, noise)
    }
}

/** Cheap deterministic 0..1 hash used for the boiling edge noise. */
private fun hash01(seed: Int): Float {
    var h = seed
    h = h xor (h ushr 16)
    h *= 0x7feb352d
    h = h xor (h ushr 15)
    h *= 0x846ca68b.toInt()
    h = h xor (h ushr 16)
    return (h ushr 8) / 16777216f
}

/**
 * Polygon of one block mapped into [field] at [time].
 *
 * The AE template displaces the white region with fractal noise before
 * finding its edges, so the silhouette boils instead of being a clean quad.
 * Each side is split into four segments which are pushed along the edge
 * normal by a hash that re-rolls ~15 times a second.
 */
private fun blockPath(area: PreviewBlockArea, time: Float, field: DisplayField): Path? {
    val centerX = field.left + area.centerX(time) * field.width
    val centerY = field.top + (1f - area.centerY(time)) * field.height
    val halfWidth = (area.right - area.left) * field.width * area.scaleX(time) / 2f
    val halfHeight = (area.top - area.bottom) * field.height * area.scaleY(time) / 2f
    if (halfWidth <= 0f || halfHeight <= 0f) return null

    // The canvas y axis points down, so a counter-clockwise chart rotation
    // becomes a negative canvas rotation, just like the judge lines.
    val radians = Math.toRadians(-area.rotation(time).toDouble())
    val cosAngle = cos(radians).toFloat()
    val sinAngle = sin(radians).toFloat()
    val cornersX = FloatArray(4)
    val cornersY = FloatArray(4)
    val localX = floatArrayOf(-halfWidth, halfWidth, halfWidth, -halfWidth)
    val localY = floatArrayOf(-halfHeight, -halfHeight, halfHeight, halfHeight)
    for (index in 0 until 4) {
        cornersX[index] = centerX + localX[index] * cosAngle - localY[index] * sinAngle
        cornersY[index] = centerY + localX[index] * sinAngle + localY[index] * cosAngle
    }

    val path = Path()
    val frame = (time * 15f).toInt()
    val seedBase = area.hashCode() and 0x3fffffff
    val amplitude = minOf(halfWidth, halfHeight) * 0.06f
    val segments = 4
    var started = false
    for (side in 0 until 4) {
        val x0 = cornersX[side]
        val y0 = cornersY[side]
        val next = (side + 1) and 3
        val x1 = cornersX[next]
        val y1 = cornersY[next]
        val dx = x1 - x0
        val dy = y1 - y0
        val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val normalX = if (length > 0f) -dy / length else 0f
        val normalY = if (length > 0f) dx / length else 0f
        for (step in 0 until segments) {
            val fraction = step.toFloat() / segments
            var px = x0 + dx * fraction
            var py = y0 + dy * fraction
            val wobble = (hash01(seedBase + frame * 131 + side * 31 + step * 17) - 0.5f) * 2f * amplitude
            px += normalX * wobble
            py += normalY * wobble
            if (!started) {
                path.moveTo(px, py)
                started = true
            } else {
                path.lineTo(px, py)
            }
        }
    }
    path.close()
    return path
}

/** One block: animated red static sheet, Deep-Glow rim and a faint ready blink. */
private fun DrawScope.drawBlock(
    path: Path,
    area: PreviewBlockArea,
    phase: BlockPhase,
    time: Float,
    noise: ImageBitmap?,
) {
    val active = phase == BlockPhase.ACTIVE
    val blink = if (phase == BlockPhase.READY) {
        val progress = ((time - (area.enableTime - BLOCK_READY_SECONDS)) / BLOCK_READY_SECONDS)
            .coerceIn(0f, 1f)
        0.35f + 0.65f * abs(sin(progress * PI * 3).toFloat())
    } else {
        1f
    }
    val opacity = area.alpha(time) * blink
    if (opacity <= 0.01f) return

    if (!active) {
        // Ready / fading: the game shows the area as a faint red silhouette
        // ("有时出现前会用淡红色表示区域") before it turns into static.
        drawPath(path, BlockBaseColor.copy(alpha = 0.14f * opacity))
        drawPath(path, BlockReadyColor.copy(alpha = 0.10f * opacity))
        drawPath(path, BlockReadyColor.copy(alpha = 0.34f * opacity), style = Stroke(width = 1.dp.toPx()))
        drawPath(path, BlockGlowColor.copy(alpha = 0.06f * opacity), style = Stroke(width = 6.dp.toPx()))
        return
    }

    // Active: a translucent deep-maroon static sheet. Alpha is kept below 1
    // and the noise frames themselves carry low alpha, so the playfield shows
    // through; notes are painted later on a higher layer. Stacked strokes
    // widen the edge into a soft halo plus a pale crisp rim.
    drawPath(path, BlockBaseColor.copy(alpha = 0.86f * opacity))
    if (noise != null) {
        drawPath(
            path = path,
            brush = ShaderBrush(ImageShader(noise, TileMode.Repeated, TileMode.Repeated)),
            alpha = 0.92f * opacity,
        )
    }
    drawPath(path, BlockGlowColor.copy(alpha = 0.05f * opacity), style = Stroke(width = 16.dp.toPx()))
    drawPath(path, BlockGlowColor.copy(alpha = 0.08f * opacity), style = Stroke(width = 8.dp.toPx()))
    drawPath(path, BlockGlowColor.copy(alpha = 0.16f * opacity), style = Stroke(width = 3.5.dp.toPx()))
    drawPath(path, BlockEdgeColor.copy(alpha = 0.78f * opacity), style = Stroke(width = 1.2.dp.toPx()))
}

private fun DrawScope.drawPreviewNote(
    note: PreviewNote,
    above: Boolean,
    lineX: Float,
    lineY: Float,
    positionY: Float,
    time: Float,
    scaleX: Float,
    scaleY: Float,
    noteWidth: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    textures: NoteTextures,
    highlight: NoteHighlight = NoteHighlight.NONE,
) {
    val isHold = note.type == NoteType.HOLD && note.hold > 0f
    val tailTime = note.time + note.hold
    val alpha = when {
        note.type == NoteType.HOLD -> when {
            time < note.time -> 1f
            time > tailTime -> (1f - (time - tailTime) / NOTE_FADE_SECONDS).coerceAtLeast(0f)
            else -> 1f
        }
        time <= note.time -> 1f
        else -> (1f - (time - note.time) / NOTE_HIT_FADE_SECONDS).coerceAtLeast(0f)
    }
    if (alpha <= 0.02f) return

    // `floorPosition` already contains the judge line's speed integral; the
    // note's own `speed` field in official charts is just that speed factor
    // copied in again. Multiplying by it double-counts (it even breaks notes
    // that carry a placeholder value like 200), so the distance is the plain
    // floor difference — verified frame by frame against the official videos.
    var distance = note.floorPosition - positionY
    var tailDistance = if (isHold) distance + note.holdUnits else distance
    if (distance < 0f) {
        // A hit note stops exactly on the judge line instead of sinking past
        // it while fading (which read as a double-press note hovering and
        // slowly falling below the line). For holds the head stays anchored
        // and the body shrinks until the tail catches up.
        distance = 0f
    }

    // Notes above and below a judge line share the horizontal offset; they only
    // differ in which side of the line they scroll on.
    val direction = if (above) -1f else 1f
    val centerX = lineX + scaleX * note.x
    val centerY = lineY + direction * scaleY * distance
    val holdLength = if (isHold) scaleY * note.holdUnits else 0f
    val tailY = lineY + direction * scaleY * tailDistance

    // The line plane is rotated, so only notes farther than the screen diagonal
    // can be culled safely.
    val reach = kotlin.math.hypot(viewportWidth, viewportHeight) + holdLength
    val far = if (isHold) {
        maxOf(kotlin.math.abs(distance), kotlin.math.abs(tailDistance))
    } else {
        kotlin.math.abs(distance)
    }
    if (far * scaleY > reach) return

    when (note.type) {
        NoteType.TAP -> drawNoteSpriteWithHighlight(
            normal = textures.tap,
            hl = textures.tapHl,
            centerX = centerX,
            centerY = centerY,
            width = noteWidth,
            height = noteWidth * TAP_RATIO,
            highlight = highlight,
            alpha = alpha,
            hlHeightScale = HL_TAP_HEIGHT_SCALE,
        )
        NoteType.DRAG -> {
            val width = noteWidth * 0.92f
            drawNoteSpriteWithHighlight(
                normal = textures.drag,
                hl = textures.dragHl,
                centerX = centerX,
                centerY = centerY,
                width = width,
                height = width * DRAG_RATIO,
                highlight = highlight,
                alpha = alpha,
                hlHeightScale = HL_DRAG_HEIGHT_SCALE,
            )
        }
        NoteType.FLICK -> drawNoteSpriteWithHighlight(
            normal = textures.flick,
            hl = textures.flickHl,
            centerX = centerX,
            centerY = centerY,
            width = noteWidth,
            height = noteWidth * FLICK_RATIO,
            highlight = highlight,
            alpha = alpha,
            hlHeightScale = HL_FLICK_HEIGHT_SCALE,
        )
        NoteType.HOLD -> {
            val holdWidth = noteWidth * 0.86f
            when (highlight) {
                NoteHighlight.YELLOW -> drawHoldSprite(
                    image = textures.holdHl,
                    centerX = centerX,
                    headY = centerY,
                    tailY = tailY,
                    width = holdWidth,
                    alpha = alpha,
                    above = above,
                    highlight = true,
                )
                NoteHighlight.GREEN -> {
                    drawHoldSprite(
                        image = textures.holdHl,
                        centerX = centerX,
                        headY = centerY,
                        tailY = tailY,
                        width = holdWidth,
                        alpha = alpha,
                        above = above,
                        highlight = true,
                        colorFilter = ColorFilter.tint(NearestHighlightGreen, BlendMode.SrcIn),
                    )
                    drawHoldSprite(
                        image = textures.hold,
                        centerX = centerX,
                        headY = centerY,
                        tailY = tailY,
                        width = holdWidth,
                        alpha = alpha,
                        above = above,
                    )
                }
                NoteHighlight.BOTH -> {
                    // Green outer halo first, official yellow HL on top.
                    drawHoldSprite(
                        image = textures.holdHl,
                        centerX = centerX,
                        headY = centerY,
                        tailY = tailY,
                        width = holdWidth,
                        alpha = alpha,
                        above = above,
                        highlight = true,
                        expand = 1.10f,
                        colorFilter = ColorFilter.tint(NearestHighlightGreen, BlendMode.SrcIn),
                    )
                    drawHoldSprite(
                        image = textures.holdHl,
                        centerX = centerX,
                        headY = centerY,
                        tailY = tailY,
                        width = holdWidth,
                        alpha = alpha,
                        above = above,
                        highlight = true,
                    )
                }
                NoteHighlight.NONE -> drawHoldSprite(
                    image = textures.hold,
                    centerX = centerX,
                    headY = centerY,
                    tailY = tailY,
                    width = holdWidth,
                    alpha = alpha,
                    above = above,
                )
            }
        }
    }
}

/**
 * Draws a Tap / Drag / Flick with its highlight state: the official multi-press
 * sprite (yellow glow) replaces the normal one, while the nearest-note marker
 * lays a green-tinted copy of that glow underneath (plus a wider halo) so the note
 * stays recognisable while the green marker reads clearly.
 */
private fun DrawScope.drawNoteSpriteWithHighlight(
    normal: ImageBitmap?,
    hl: ImageBitmap?,
    centerX: Float,
    centerY: Float,
    width: Float,
    height: Float,
    highlight: NoteHighlight,
    alpha: Float,
    hlHeightScale: Float,
) {
    val hlWidth = width * HL_WIDTH_SCALE
    val hlHeight = height * hlHeightScale
    when (highlight) {
        NoteHighlight.YELLOW -> drawNoteSprite(hl, centerX, centerY, hlWidth, hlHeight, alpha)
        NoteHighlight.GREEN -> {
            val tint = ColorFilter.tint(NearestHighlightGreen, BlendMode.SrcIn)
            // An extra, slightly expanded glow layer makes the green halo read
            // clearly even over bright noise fields.
            drawNoteSprite(
                image = hl,
                centerX = centerX,
                centerY = centerY,
                width = hlWidth * 1.10f,
                height = hlHeight * 1.18f,
                alpha = alpha * 0.55f,
                colorFilter = tint,
            )
            drawNoteSprite(
                image = hl,
                centerX = centerX,
                centerY = centerY,
                width = hlWidth,
                height = hlHeight,
                alpha = alpha,
                colorFilter = tint,
            )
            drawNoteSprite(normal, centerX, centerY, width, height, alpha)
        }
        NoteHighlight.BOTH -> {
            val tint = ColorFilter.tint(NearestHighlightGreen, BlendMode.SrcIn)
            // Green halo wraps around the official yellow multi-press sprite.
            drawNoteSprite(
                image = hl,
                centerX = centerX,
                centerY = centerY,
                width = hlWidth * 1.18f,
                height = hlHeight * 1.28f,
                alpha = alpha * 0.70f,
                colorFilter = tint,
            )
            drawNoteSprite(
                image = hl,
                centerX = centerX,
                centerY = centerY,
                width = hlWidth * 1.08f,
                height = hlHeight * 1.14f,
                alpha = alpha * 0.85f,
                colorFilter = tint,
            )
            drawNoteSprite(hl, centerX, centerY, hlWidth, hlHeight, alpha)
        }
        NoteHighlight.NONE -> drawNoteSprite(normal, centerX, centerY, width, height, alpha)
    }
}

/**
 * Draws a hold with the official body texture: the sprite is stretched between
 * the head and the tail, so the solid cyan end sits on the judge line and the
 * body fades towards the tail like it does in game.
 */
private fun DrawScope.drawHoldSprite(
    image: ImageBitmap?,
    centerX: Float,
    headY: Float,
    tailY: Float,
    width: Float,
    alpha: Float,
    above: Boolean,
    highlight: Boolean = false,
    colorFilter: ColorFilter? = null,
    expand: Float = 1f,
) {
    val length = kotlin.math.abs(tailY - headY)
    if (image == null || width <= 0f || length < 1f) return
    val baseTop = minOf(headY, tailY)
    val baseCenter = baseTop + length / 2f
    val drawWidth = (if (highlight) width * HL_HOLD_WIDTH_SCALE else width) * expand
    val baseLength = if (highlight) length * HL_HOLD_HEIGHT_SCALE else length
    val drawLength = baseLength * expand
    val unexpandedTop = if (highlight) baseTop - length * HL_HOLD_TOP_PAD else baseTop
    val top = baseCenter + (unexpandedTop - baseCenter) * expand
    val pivotY = baseCenter
    if (above) {
        drawTextureRect(image, centerX, top, drawWidth, drawLength, alpha, colorFilter)
    } else {
        // Below notes mirror the body so the solid end still meets the head.
        withTransform({ scale(1f, -1f, pivot = Offset(centerX, pivotY)) }) {
            drawTextureRect(image, centerX, top, drawWidth, drawLength, alpha, colorFilter)
        }
    }
}

/** Blits an official note sprite into the rect centred on ([centerX], [centerY]). */
private fun DrawScope.drawNoteSprite(
    image: ImageBitmap?,
    centerX: Float,
    centerY: Float,
    width: Float,
    height: Float,
    alpha: Float,
    colorFilter: ColorFilter? = null,
) {
    if (image == null || width <= 0f || height <= 0f) return
    drawTextureRect(image, centerX, centerY - height / 2f, width, height, alpha, colorFilter)
}

private fun DrawScope.drawTextureRect(
    image: ImageBitmap,
    centerX: Float,
    top: Float,
    width: Float,
    height: Float,
    alpha: Float,
    colorFilter: ColorFilter? = null,
) {
    if (width <= 0f || height <= 0f) return
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(
            (centerX - width / 2f).roundToInt(),
            top.roundToInt(),
        ),
        dstSize = IntSize(
            width.roundToInt().coerceAtLeast(1),
            height.roundToInt().coerceAtLeast(1),
        ),
        alpha = alpha,
        colorFilter = colorFilter,
        filterQuality = FilterQuality.Medium,
    )
}

private fun formatClock(seconds: Float): String {
    val total = seconds.coerceAtLeast(0f).toInt()
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}

private fun formatBpm(bpm: Float): String =
    if (bpm % 1f == 0f) {
        String.format(Locale.US, "%.0f", bpm)
    } else {
        String.format(Locale.US, "%.1f", bpm)
    }
