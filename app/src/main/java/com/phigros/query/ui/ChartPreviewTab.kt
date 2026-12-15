package com.phigros.query.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import com.phigros.query.data.SongInfo
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.isActive
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ChartBackground = Color(0xFF0C1017)
private val NoiseEdge = Color(0xFFFF3346)

/**
 * Official note sprites (PigeonGames) as shipped by public renderers such as
 * PhiStudio. Heights below follow the texture aspect ratio so the notes keep the
 * proportions they have in game.
 */
private const val TAP_RATIO = 100f / 989f
private const val DRAG_RATIO = 60f / 989f
private const val FLICK_RATIO = 200f / 989f

/** Note width as a fraction of the field width, matching the game. */
private const val NOTE_WIDTH_RATIO = 0.135f

/** One unit of chart distance, as used by sim-phi: 0.6 of the field height. */
private const val UNIT_HEIGHT_RATIO = 0.6f

/** Seconds of chart scrolled by one full-height drag. */
private const val SECONDS_PER_SCREEN = 4f

/** Official note sprites, decoded once per screen and reused by every frame. */
private class NoteTextures(
    val tap: ImageBitmap?,
    val drag: ImageBitmap?,
    val flick: ImageBitmap?,
    val hold: ImageBitmap?,
    val noise: ImageBitmap?,
)

@Composable
private fun rememberNoteTextures(): NoteTextures {
    val context = LocalContext.current
    return remember(context) {
        NoteTextures(
            tap = loadTexture(context, R.drawable.note_click),
            drag = loadTexture(context, R.drawable.note_drag),
            flick = loadTexture(context, R.drawable.note_flick),
            hold = loadTexture(context, R.drawable.note_hold, maxSize = 256),
            noise = loadTexture(context, R.drawable.noise_field, maxSize = 512),
        )
    }
}

/** Decodes a bundled sprite, downsampled so a frame never samples the full width. */
private fun loadTexture(context: Context, resId: Int, maxSize: Int = 512): ImageBitmap? = runCatching {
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

/** Chart preview with a difficulty picker; the tab used by the song detail page. */
@Composable
internal fun ChartPreviewTab(song: SongInfo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val ranks = remember(song) {
        SearchRanks.filter { song.difficulties.containsKey(it) }
            .ifEmpty { listOf("EZ", "HD", "IN") }
    }
    var rank by remember(song) {
        mutableStateOf(ranks.maxByOrNull { song.difficulties[it] ?: 0.0 } ?: "IN")
    }
    var reloadKey by remember(song) { mutableIntStateOf(0) }
    var result by remember(song.id, rank, reloadKey) { mutableStateOf<ChartLoadResult?>(null) }

    LaunchedEffect(song.id, rank, reloadKey) {
        result = null
        result = ChartRepository.get(context).load(song.id, rank)
    }

    Column(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ranks.forEach { item ->
                RankChip(
                    label = item,
                    constant = song.difficulties[item],
                    selected = item == rank,
                    onClick = { rank = item },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        when (val state = result) {
            null -> ChartPlaceholder("正在加载谱面…")
            is ChartLoadResult.Failure -> ChartPlaceholder(state.message) {
                reloadKey++
            }
            is ChartLoadResult.Success -> ChartPlayer(
                chart = state.chart,
                fromCache = state.fromCache,
                onReload = { reloadKey++ },
            )
        }
    }
}

@Composable
private fun RankChip(label: String, constant: Double?, selected: Boolean, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary else scheme.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
        )
        if (constant != null && constant > 0.0) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = String.format(Locale.US, "%.1f", constant),
                fontSize = 12.sp,
                color = if (selected) scheme.onPrimary.copy(alpha = 0.8f) else scheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun ChartPlaceholder(message: String, onRetry: (() -> Unit)? = null) {
    val scheme = MiuixTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(360.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(ChartBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                fontSize = 13.sp,
                color = scheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            if (onRetry != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scheme.secondaryContainer)
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("重试", fontSize = 13.sp, color = scheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun ChartPlayer(chart: ChartPreview, fromCache: Boolean, onReload: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val textures = rememberNoteTextures()
    val duration = chart.duration.coerceAtLeast(1f)
    var time by remember(chart) { mutableFloatStateOf(0f) }
    var playing by remember(chart) { mutableStateOf(false) }

    LaunchedEffect(playing, chart) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            time = (time + (now - last) / 1_000_000_000f).coerceAtMost(duration)
            last = now
            if (time >= duration) {
                playing = false
                break
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(420.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(ChartBackground)
            .pointerInput(chart) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    time = (time + dragAmount.y / size.height * SECONDS_PER_SCREEN)
                        .coerceIn(0f, duration)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) { drawChart(chart, time, textures) }
    }

    Spacer(Modifier.height(12.dp))

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            if (time >= duration) time = 0f
            playing = !playing
        }) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "暂停" else "播放",
                tint = scheme.onSurface,
            )
        }
        Text(
            text = "${formatTime(time)} / ${formatTime(duration)}",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "物量 ${chart.noteCount} · BPM ${formatNumber(chart.bpm)}",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariantSummary,
        )
        IconButton(onClick = onReload) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "重新加载谱面",
                tint = scheme.onSurfaceVariantSummary,
                modifier = Modifier.size(18.dp),
            )
        }
    }

    ChartProgress(
        time = time,
        duration = duration,
        onSeek = { time = it; playing = false },
    )

    Spacer(Modifier.height(8.dp))
    Text(
        text = if (fromCache) {
            "框内为屏幕可视区域 · 上下拖动浏览谱面"
        } else {
            "框内为屏幕可视区域 · 上下拖动浏览谱面 · 首次预览需下载约 1 MB 谱面文件"
        },
        fontSize = 11.sp,
        color = scheme.onSurfaceVariantSummary,
    )
}

@Composable
private fun ChartProgress(time: Float, duration: Float, onSeek: (Float) -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(duration) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onSeek((change.position.x / size.width).coerceIn(0f, 1f) * duration)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(scheme.onSurface.copy(alpha = 0.12f)),
        )
        Box(
            Modifier
                .fillMaxWidth((time / duration).coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(scheme.primary),
        )
    }
}

private fun formatTime(seconds: Float): String {
    val total = seconds.roundToInt().coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}

private fun formatNumber(value: Float): String =
    if (abs(value - value.roundToInt()) < 0.05f) value.roundToInt().toString()
    else String.format(Locale.US, "%.1f", value)

/** Draws one frame: notes, then the 4.0.0 noise fields, then the screen frame. */
private fun DrawScope.drawChart(chart: ChartPreview, time: Float, textures: NoteTextures) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return

    val lineStroke = 1.4.dp.toPx()
    val noteWidth = width * NOTE_WIDTH_RATIO
    val unitY = height * UNIT_HEIGHT_RATIO

    for (line in chart.lines) {
        val x = width * line.x(time)
        val y = height * (1f - line.y(time))
        val alpha = line.alpha(time).coerceIn(0f, 1f)
        if (alpha <= 0.01f) continue
        val floor = line.floorAt(time)

        rotate(degrees = -line.rotation(time), pivot = Offset(x, y)) {
            line.notesAbove.forEach { note ->
                drawPreviewNote(
                    note = note,
                    above = true,
                    lineX = x,
                    lineY = y,
                    floor = floor,
                    time = time,
                    unitY = unitY,
                    noteWidth = noteWidth,
                    viewportWidth = width,
                    viewportHeight = height,
                    lineAlpha = alpha,
                    textures = textures,
                )
            }
            line.notesBelow.forEach { note ->
                drawPreviewNote(
                    note = note,
                    above = false,
                    lineX = x,
                    lineY = y,
                    floor = floor,
                    time = time,
                    unitY = unitY,
                    noteWidth = noteWidth,
                    viewportWidth = width,
                    viewportHeight = height,
                    lineAlpha = alpha,
                    textures = textures,
                )
            }
        }

        drawLine(
            color = Color.White.copy(alpha = 0.65f * alpha),
            start = Offset(x - width, y),
            end = Offset(x + width, y),
            strokeWidth = lineStroke,
        )
    }

    drawBlockAreas(chart.blockAreas, time, textures.noise)
    drawScreenFrame()
}

private fun DrawScope.drawPreviewNote(
    note: PreviewNote,
    above: Boolean,
    lineX: Float,
    lineY: Float,
    floor: Float,
    time: Float,
    unitY: Float,
    noteWidth: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    lineAlpha: Float,
    textures: NoteTextures,
) {
    val direction = if (above) -1f else 1f
    val distance = (note.floorPosition - floor) * note.speed
    val centerY = lineY + direction * distance * unitY
    if (centerY < -viewportHeight * 0.35f || centerY > viewportHeight * 1.3f) return

    val noteTime = note.time
    val fadeIn = ((time - (noteTime - SECONDS_PER_SCREEN)) / 0.15f).coerceIn(0f, 1f)
    val alpha = fadeIn * lineAlpha
    if (alpha <= 0.01f) return

    val centerX = lineX + (note.positionX - 0.5f) * 2f * 0.85f * viewportWidth * 0.5f
    if (centerX < -viewportWidth * 0.5f || centerX > viewportWidth * 1.5f) return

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
        NoteType.FLICK -> drawNoteSprite(
            textures.flick,
            centerX,
            centerY,
            noteWidth,
            noteWidth * FLICK_RATIO,
            alpha,
        )
        NoteType.HOLD -> {
            val tailDistance = (note.floorPosition + note.holdSeconds * note.speed - floor) * note.speed
            val tailY = lineY + direction * tailDistance * unitY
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
    val length = abs(tailY - headY)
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
        dstOffset = IntOffset((centerX - width / 2f).roundToInt(), top.roundToInt()),
        dstSize = IntSize(
            width.roundToInt().coerceAtLeast(1),
            height.roundToInt().coerceAtLeast(1),
        ),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )
}

/**
 * Draws the 4.0.0 noise fields: a red glitch texture clipped to the union of the
 * active blocks, minus every subtract block (which cuts holes), plus a bright
 * red rim. This is the mechanism that hides notes in game.
 */
private fun DrawScope.drawBlockAreas(areas: List<PreviewBlockArea>, time: Float, texture: ImageBitmap?) {
    if (areas.isEmpty()) return
    val visible = areas.filter { it.alpha(time) > 0.01f && !it.isSubtract }
    if (visible.isEmpty()) return

    var alpha = 0f
    val path = Path()
    var hasPath = false
    visible.forEach { area ->
        alpha = maxOf(alpha, area.alpha(time))
        val blockPath = areaPath(area, time)
        if (!hasPath) {
            path.addPath(blockPath)
            hasPath = true
        } else {
            path.op(path, blockPath, PathOperation.Union)
        }
    }
    if (!hasPath) return

    areas.filter { it.isSubtract && it.alpha(time) > 0.01f }.forEach { area ->
        path.op(path, areaPath(area, time), PathOperation.Difference)
    }

    // Ready blocks blink before they turn solid.
    val blinking = visible.any { area ->
        area.isBlinking(time) && ((area.enableTime - time) / 0.5f * 3f).toInt() % 2 == 1
    }
    val blockAlpha = (if (blinking) alpha * 0.6f else alpha).coerceIn(0f, 1f)

    if (texture != null) {
        clipPath(path) {
            drawImage(
                image = texture,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(texture.width, texture.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                alpha = 0.92f * blockAlpha,
                filterQuality = FilterQuality.None,
            )
        }
    }
    drawPath(path, NoiseEdge.copy(alpha = 0.85f * blockAlpha), style = Stroke(width = 1.6.dp.toPx()))
    drawPath(path, NoiseEdge.copy(alpha = 0.25f * blockAlpha), style = Stroke(width = 5.dp.toPx()))
}

/** Screen-space path of one block after its move / scale / rotate keyframes. */
private fun DrawScope.areaPath(area: PreviewBlockArea, time: Float): Path {
    val centerX = area.centerX(time) * size.width
    val centerY = (1f - area.centerY(time)) * size.height
    val blockWidth = (area.right - area.left) * size.width * area.scaleX(time)
    val blockHeight = (area.top - area.bottom) * size.height * area.scaleY(time)
    val path = Path()
    path.addRect(
        Rect(
            offset = Offset(centerX - blockWidth / 2f, centerY - blockHeight / 2f),
            size = Size(blockWidth, blockHeight),
        ),
    )
    val rotation = area.rotation(time)
    if (rotation != 0f) {
        val anchor = Offset(area.anchorX(time) * size.width, (1f - area.anchorY(time)) * size.height)
        val matrix = Matrix().apply {
            translate(-anchor.x, -anchor.y)
            rotateZ(-rotation)
            translate(anchor.x, anchor.y)
        }
        path.transform(matrix)
    }
    return path
}

/** Outlines the part of the preview that maps to the phone screen and dims the margin. */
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
