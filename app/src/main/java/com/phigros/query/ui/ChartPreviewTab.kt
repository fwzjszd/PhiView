package com.phigros.query.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.phigros.query.data.PreviewNote
import com.phigros.query.data.ScoreRecord
import com.phigros.query.data.SongInfo
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.roundToInt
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
private fun ChartPlayer(
    chart: ChartPreview,
    fromCache: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val textures = rememberNoteTextures()
    val duration = chart.duration.coerceAtLeast(1f)
    var time by remember(chart) { mutableFloatStateOf(0f) }
    var playing by remember(chart) { mutableStateOf(false) }

    // Playback: advance the preview clock with the frame callback so the
    // scrolling matches real time without any audio playing.
    LaunchedEffect(playing, chart) {
        if (!playing) return@LaunchedEffect
        var last = 0L
        while (isActive) {
            withFrameNanos { frame ->
                if (last != 0L) {
                    val next = time + (frame - last) / 1_000_000_000f
                    if (next >= duration) {
                        time = duration
                        playing = false
                    } else {
                        time = next
                    }
                }
                last = frame
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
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
            Canvas(Modifier.fillMaxSize()) { drawChart(chart, time, textures) }
        }

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { playing = !playing }) {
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
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "重新下载谱面",
                    tint = secondary,
                    modifier = Modifier.size(18.dp),
                )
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
            text = if (fromCache) {
                "框内为屏幕可视区域 · 上下拖动浏览谱面"
            } else {
                "框内为屏幕可视区域 · 上下拖动浏览谱面 · 首次预览需下载约 1 MB 谱面文件"
            },
            fontSize = 10.sp,
            color = secondary.copy(alpha = 0.8f),
        )
    }
}

private val ChartBackground = Color(0xFF0C1017)
private val NoiseBlockColor = Color(0xFF04070C)

/** Scan lines drawn inside a noise field. */
private const val NOISE_LINES = 24

/**
 * Official note sprites (PigeonGames) as shipped by public renderers such as
 * PhiStudio. Heights below follow the texture aspect ratio so the notes keep the
 * proportions they have in game.
 */
private const val TAP_RATIO = 100f / 989f
private const val DRAG_RATIO = 60f / 989f
private const val FLICK_RATIO = 200f / 989f

/** Official note sprites, decoded once per screen and reused by every frame. */
private class NoteTextures(
    val tap: ImageBitmap?,
    val drag: ImageBitmap?,
    val flick: ImageBitmap?,
    val hold: ImageBitmap?,
)

@Composable
private fun rememberNoteTextures(): NoteTextures {
    val context = LocalContext.current
    return remember(context) {
        NoteTextures(
            tap = loadNoteTexture(context, R.drawable.note_click),
            drag = loadNoteTexture(context, R.drawable.note_drag),
            flick = loadNoteTexture(context, R.drawable.note_flick),
            hold = loadNoteTexture(context, R.drawable.note_hold, maxSize = 256),
        )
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

/** Seconds of chart scrolled by one full-height drag. */
private const val SECONDS_PER_SCREEN = 2.5f

/** Scroll units visible from the judge line to the top of the preview. */
private const val UNITS_PER_SCREEN = 6f

/** Fade-out time of a note that has already crossed its judge line. */
private const val NOTE_FADE_SECONDS = 0.16f

/**
 * Draws one frame of the chart: every judge line at its position for [time],
 * with the notes of that line.
 *
 * Coordinates follow the official format: `moveX` is 0–1 across the field,
 * `moveY` is 0–1 from bottom to top, `positionX` is about ±9 across the field
 * and `floorPosition` is a scroll distance measured in judge line units.
 */
private fun DrawScope.drawChart(chart: ChartPreview, time: Float, textures: NoteTextures) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return

    val scaleX = width * 0.05625f
    val scaleY = height / UNITS_PER_SCREEN
    val noteWidth = width * 0.135f
    val lineStroke = 1.4.dp.toPx()

    for (line in chart.lines) {
        val lineAlpha = line.alpha(time).coerceIn(0f, 1f)
        if (lineAlpha <= 0.02f) continue

        val lineX = width * line.moveX(time)
        val lineY = height - height * line.moveY(time)
        val positionY = line.positionY(time)
        // Charts store rotation in degrees; the canvas y axis points down, so
        // the sign is flipped like the game does.
        val degrees = -line.rotation(time)

        rotate(degrees = degrees, pivot = Offset(lineX, lineY)) {
            drawLine(
                color = Color.White.copy(alpha = 0.45f * lineAlpha),
                start = Offset(lineX - width, lineY),
                end = Offset(lineX + width, lineY),
                strokeWidth = lineStroke,
            )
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
                    lineAlpha = lineAlpha,
                    viewportWidth = width,
                    viewportHeight = height,
                    textures = textures,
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
                    lineAlpha = lineAlpha,
                    viewportWidth = width,
                    viewportHeight = height,
                    textures = textures,
                )
            }
        }
    }
    chart.blockAreas.forEach { drawBlockArea(it, time) }
    drawScreenFrame()
}

/**
 * Draws one noise field (`blockAreaList`): a dark glitch block drawn over the
 * notes it covers, faded in by its own timestamps and moved / scaled / rotated
 * by its keyframes.
 */
private fun DrawScope.drawBlockArea(area: PreviewBlockArea, time: Float) {
    val alpha = area.alpha(time)
    if (alpha <= 0.01f) return

    val centerX = area.centerX(time) * size.width
    val centerY = (1f - area.centerY(time)) * size.height
    val rectWidth = (area.right - area.left) * size.width * area.scaleX(time)
    val rectHeight = (area.top - area.bottom) * size.height * area.scaleY(time)
    if (rectWidth <= 0f || rectHeight <= 0f) return

    val left = centerX - rectWidth / 2f
    val top = centerY - rectHeight / 2f
    val anchor = Offset(
        area.anchorX(time) * size.width,
        (1f - area.anchorY(time)) * size.height,
    )

    rotate(degrees = -area.rotation(time), pivot = anchor) {
        drawRect(
            color = NoiseBlockColor.copy(alpha = 0.9f * alpha),
            topLeft = Offset(left, top),
            size = Size(rectWidth, rectHeight),
        )
        // A few static scan lines, enough to read the block as a noise field.
        repeat(NOISE_LINES) { index ->
            val ratio = ((index * 37) % NOISE_LINES) / NOISE_LINES.toFloat()
            drawRect(
                color = Color.White.copy(alpha = 0.05f * alpha),
                topLeft = Offset(left, top + ratio * rectHeight),
                size = Size(rectWidth, 1.dp.toPx()),
            )
        }
        drawRect(
            color = Color.White.copy(alpha = 0.10f * alpha),
            topLeft = Offset(left, top),
            size = Size(rectWidth, rectHeight),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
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
    lineAlpha: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    textures: NoteTextures,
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
        else -> (1f - (time - note.time) / NOTE_FADE_SECONDS).coerceAtLeast(0f)
    } * lineAlpha
    if (alpha <= 0.02f) return

    var distance = (note.floorPosition - positionY) * note.speed
    if (isHold && distance < 0f) {
        // The head already crossed the line; the remaining body keeps shrinking.
        distance = (note.time - time) * note.speed
    }

    // Notes above and below a judge line share the horizontal offset; they only
    // differ in which side of the line they scroll on.
    val direction = if (above) -1f else 1f
    val centerX = lineX + scaleX * note.x
    val centerY = lineY + direction * scaleY * distance
    val holdLength = if (isHold) scaleY * note.hold * note.speed else 0f
    val tailY = centerY + direction * holdLength

    // The line plane is rotated, so only notes farther than the screen diagonal
    // can be culled safely.
    val reach = kotlin.math.hypot(viewportWidth, viewportHeight) + holdLength
    if (kotlin.math.abs(distance) * scaleY > reach) return

    when (note.type) {
        NoteType.TAP -> drawNoteSprite(textures.tap, centerX, centerY, noteWidth, noteWidth * TAP_RATIO, alpha)
        NoteType.DRAG -> drawNoteSprite(
            textures.drag,
            centerX,
            centerY,
            noteWidth * 0.92f,
            noteWidth * 0.92f * DRAG_RATIO,
            alpha,
        )
        NoteType.FLICK -> drawNoteSprite(textures.flick, centerX, centerY, noteWidth, noteWidth * FLICK_RATIO, alpha)
        NoteType.HOLD -> {
            drawHoldSprite(
                image = textures.hold,
                centerX = centerX,
                headY = centerY,
                tailY = tailY,
                width = noteWidth * 0.86f,
                alpha = alpha,
                above = above,
            )
        }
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
) {
    val length = kotlin.math.abs(tailY - headY)
    if (image == null || width <= 0f || length < 1f) return
    val top = minOf(headY, tailY)
    if (above) {
        drawTextureRect(image, centerX, top, width, length, alpha)
    } else {
        // Below notes mirror the body so the solid end still meets the head.
        withTransform({ scale(1f, -1f, pivot = Offset(centerX, top + length / 2f)) }) {
            drawTextureRect(image, centerX, top, width, length, alpha)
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
) {
    if (image == null || width <= 0f || height <= 0f) return
    drawTextureRect(image, centerX, centerY - height / 2f, width, height, alpha)
}

private fun DrawScope.drawTextureRect(
    image: ImageBitmap,
    centerX: Float,
    top: Float,
    width: Float,
    height: Float,
    alpha: Float,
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
        filterQuality = FilterQuality.Medium,
    )
}

/**
 * Outlines the part of the preview that maps to the phone screen and dims the
 * margin around it, so it is obvious where the visible play field ends.
 */
private fun DrawScope.drawScreenFrame() {
    val inset = 10.dp.toPx()
    val left = inset
    val top = inset
    val right = size.width - inset
    val bottom = size.height - inset
    if (right <= left || bottom <= top) return

    val scrim = Color.Black.copy(alpha = 0.45f)
    drawRect(scrim, Offset.Zero, Size(size.width, top))
    drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
    drawRect(scrim, Offset(0f, top), Size(left, bottom - top))
    drawRect(scrim, Offset(right, top), Size(size.width - right, bottom - top))
    drawRoundRect(
        color = Color.White.copy(alpha = 0.42f),
        topLeft = Offset(left, top),
        size = Size(right - left, bottom - top),
        cornerRadius = CornerRadius(14.dp.toPx()),
        style = Stroke(width = 1.2.dp.toPx()),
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
