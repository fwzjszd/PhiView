package com.phigros.query.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.phigros.query.BuildConfig
import com.phigros.query.R
import com.phigros.query.data.CoverRepository
import com.phigros.query.data.DimensionScore
import com.phigros.query.data.QueryResult
import com.phigros.query.data.ScoreRecord
import com.phigros.query.data.TagScore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/** Fixed width of the exported poster; height is derived from the content. */
private const val POSTER_WIDTH = 1080

/** Renders at 2× the logical layout so the exported PNG stays sharp when zoomed. */
private const val POSTER_SCALE = 2

private const val BG_TOP = 0xFF0A0C11.toInt()
private const val BG_BOTTOM = 0xFF0C0F15.toInt()
private const val PANEL_FILL = 0xFF0E1219.toInt()
private const val PANEL_STROKE = 0xFF1F2735.toInt()
private const val CARD_FILL = 0xFF141A23.toInt()
private const val TEXT_PRIMARY = 0xFFFFFFFF.toInt()
private const val TEXT_SECONDARY = 0xFFC3CBD8.toInt()
private const val TEXT_MUTED = 0xFF7E8A9B.toInt()
private const val GOLD = 0xFFE6C56C.toInt()
private const val GOLD_DARK = 0xFF16130B.toInt()
private const val ACCENT_BLUE = 0xFF4F8DFB.toInt()
private const val ACCENT_CYAN = 0xFF34D3E8.toInt()
private const val ACCENT_PURPLE = 0xFF8B5CF6.toInt()
private const val DIFF_EZ = 0xFF3EC46D.toInt()
private const val DIFF_HD = 0xFF3D7BFF.toInt()
private const val DIFF_IN = 0xFFFF4D6D.toInt()
private const val DIFF_AT = 0xFFA869FF.toInt()

/**
 * Renders the Best 30 share poster (1080px wide) matching the phi-plugin
 * layout: player header, three-column score grid, B30 analysis and footer.
 *
 * All figures come from [QueryResult]; covers are the same ones used by the
 * overview page, so the poster stays consistent with the in-app UI.
 */
internal suspend fun renderSharePoster(context: Context, result: QueryResult): Bitmap {
    posterTypeface = ResourcesCompat.getFont(context, R.font.saira_regular)
    val margin = 28f
    val gap = 14f
    val cardW = (POSTER_WIDTH - margin * 2 - gap * 2) / 3f
    val cardH = 152f
    val slots = result.b30Slots.ifEmpty { result.best }
    val phiCount = result.phiSlotCount.coerceIn(0, slots.size)
    val records = slots + result.b30Extra
    val rows = if (records.isEmpty()) 0 else (records.size + 2) / 3

    val headerH = 300f
    val bandH = 56f
    val gridTop = headerH
    val gridH = rows * cardH + max(0, rows - 1) * gap
    val analysisBandTop = gridTop + gridH + 28f
    val analysisTop = analysisBandTop + bandH + 14f
    val panelH = 430f
    val footerTop = analysisTop + panelH + 38f
    val height = (footerTop + 200f).roundToInt()

    val covers = withTimeoutOrNull(30_000) {
        loadCovers(context, records)
    } ?: emptyMap()
    val avatar = loadAvatar(context, result.avatar)
    val rankArt = loadRankArt(context)

    val bitmap = Bitmap.createBitmap(
        POSTER_WIDTH * POSTER_SCALE,
        height * POSTER_SCALE,
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bitmap)
    canvas.scale(POSTER_SCALE.toFloat(), POSTER_SCALE.toFloat())
    drawBackground(canvas, height)
    drawHeader(context, canvas, result, avatar, margin)
    drawScoreGrid(
        canvas = canvas,
        records = records,
        phiCount = phiCount,
        covers = covers,
        rankArt = rankArt,
        margin = margin,
        gap = gap,
        cardW = cardW,
        cardH = cardH,
        gridTop = gridTop,
    )
    if (records.isEmpty()) {
        drawText(
            canvas,
            "暂无可展示的 Best 30 成绩",
            POSTER_WIDTH / 2f,
            gridTop + 70f,
            textPaint(26f, TEXT_MUTED),
            Paint.Align.CENTER,
        )
    }
    drawSectionBand(canvas, analysisBandTop + bandH / 2f, "B30 数据分析")
    drawAnalysisPanels(canvas, result, analysisTop, panelH)
    drawFooter(context, canvas, result, footerTop)
    return bitmap
}

/** Saves the poster into the system gallery (Pictures/PhiView) and returns its location. */
internal fun savePosterToGallery(context: Context, bitmap: Bitmap, playerName: String): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val safeName = playerName.replace(Regex("[^\\p{L}\\p{N}_-]"), "_").ifBlank { "player" }
    val fileName = "PhiView_B30_${safeName}_$stamp.png"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PhiView")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法写入相册")
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: error("无法写入相册")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return "相册/Pictures/PhiView/$fileName"
    }

    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "PhiView")
    dir.mkdirs()
    val file = File(dir, fileName)
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    return file.absolutePath
}

@Composable
internal fun SharePosterButton(
    exporting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = !exporting,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(color = Color(0xFFE6C56C), contentColor = Color(0xFF16130B)),
    ) {
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = null,
            tint = Color(0xFF16130B),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (exporting) "保存中…" else "保存分享图",
            fontSize = 13.sp,
            color = Color(0xFF16130B),
        )
    }
}

// ---------------------------------------------------------------- rendering

private fun drawBackground(canvas: Canvas, height: Int) {
    val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, POSTER_WIDTH.toFloat(), height.toFloat(), base)

    // Soft blue glow at the top, warm gold glow near the analysis section.
    val topGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            POSTER_WIDTH * 0.5f, 120f, POSTER_WIDTH * 0.9f,
            intArrayOf(0x3024466E, 0x00000000), null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, POSTER_WIDTH.toFloat(), height * 0.45f, topGlow)
    val bottomGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            POSTER_WIDTH * 0.5f, height * 0.82f, POSTER_WIDTH * 0.95f,
            intArrayOf(0x342C2614, 0x00000000), null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, height * 0.45f, POSTER_WIDTH.toFloat(), height.toFloat(), bottomGlow)
}

private fun drawHeader(
    context: Context,
    canvas: Canvas,
    result: QueryResult,
    avatar: Bitmap?,
    margin: Float,
) {
    drawText(
        canvas,
        result.updatedAt.ifBlank { "--" },
        POSTER_WIDTH / 2f,
        42f,
        textPaint(25f, TEXT_SECONDARY).apply { letterSpacing = 0.06f },
        Paint.Align.CENTER,
    )

    // Player avatar (2.5:1 parallelogram, same motif as the overview card).
    val avatarRect = RectF(48f, 78f, 308f, 182f)
    drawAvatar(canvas, avatar, result.playerName, avatarRect)

    if (result.challengeModeRank > 0) {
        // Same challenge-mode badge as the in-app overview (colour tier slashes
        // plus the last two digits), sitting between the avatar and the RKS value.
        val slashHeight = 30f
        drawChallengeBadge(
            context = context,
            canvas = canvas,
            code = result.challengeModeRank,
            right = 50f + slashHeight * 3f,
            top = 196f,
            slashHeight = slashHeight,
        )
        drawText(canvas, "RKS", 50f + slashHeight * 3f + 16f, 232f, textPaint(18f, TEXT_MUTED))
    } else {
        drawText(canvas, "RKS", 50f, 232f, textPaint(18f, TEXT_MUTED))
    }
    val rksText = formatRks4(result.rankingScore)
    val rksPaint = textPaint(40f, ACCENT_BLUE, bold = true)
    drawText(canvas, rksText, 50f, 282f, rksPaint)

    // Player name and save summary, centered between avatar and stats table.
    val namePaint = textPaint(48f, TEXT_PRIMARY, bold = true)
    val name = ellipsize(result.playerName, namePaint, 370f)
    drawText(canvas, name, POSTER_WIDTH / 2f, 146f, namePaint, Paint.Align.CENTER)
    drawText(
        canvas,
        "已游玩 ${result.playedCount} 张 · Phi ${result.phiCount} · FC ${result.fullComboCount}",
        POSTER_WIDTH / 2f,
        190f,
        textPaint(20f, TEXT_SECONDARY),
        Paint.Align.CENTER,
    )
    val pill = RectF(POSTER_WIDTH / 2f - 150f, 206f, POSTER_WIDTH / 2f + 150f, 240f)
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            pill.left, pill.top, pill.right, pill.top,
            0xFFF0D489.toInt(), 0xFFC9A24A.toInt(), Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRoundRect(pill, 17f, 17f, pillPaint)
    drawText(
        canvas,
        "BEST 30 · AVG ${formatRks(result.b30Average)}",
        pill.centerX(),
        pill.centerY() + 7f,
        textPaint(18f, GOLD_DARK, bold = true),
        Paint.Align.CENTER,
    )

    drawStatsTable(canvas, result, margin)
}

private fun drawChallengeBadge(
    context: Context,
    canvas: Canvas,
    code: Int,
    right: Float,
    top: Float,
    slashHeight: Float,
) {
    val rank = code / 100
    val level = code % 100
    val width = slashHeight * 3f
    val left = right - width
    val topInset = slashHeight * 0.08f
    val slashWidth = slashHeight * 0.167f
    val slant = slashHeight * 0.244f
    val slashTop = top + topInset + slashHeight * 0.32f
    val slashBottom = top + topInset + slashHeight * 1.32f

    val bandColor = challengeBandColor(rank)
    val band = Path().apply {
        moveTo(left + slant + slashWidth, slashTop)
        lineTo(right - slashWidth, slashTop)
        lineTo(right - slant - slashWidth, slashBottom)
        lineTo(left + slashWidth, slashBottom)
        close()
    }
    val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = if (rank == 5) {
            LinearGradient(
                left, top, right, top,
                intArrayOf(
                    withAlpha(0xFFFF5C7A.toInt(), 0.10f),
                    withAlpha(0xFFFF5C7A.toInt(), 0.50f),
                    withAlpha(0xFFFFC845.toInt(), 0.50f),
                    withAlpha(0xFF5BE38A.toInt(), 0.50f),
                    withAlpha(0xFF4DA3FF.toInt(), 0.50f),
                    withAlpha(0xFFC06BFF.toInt(), 0.50f),
                    withAlpha(0xFFC06BFF.toInt(), 0.10f),
                ),
                floatArrayOf(0f, 0.17f, 0.33f, 0.5f, 0.67f, 0.83f, 1f),
                Shader.TileMode.CLAMP,
            )
        } else {
            LinearGradient(
                left, top, right, top,
                intArrayOf(
                    withAlpha(bandColor, 0.02f),
                    withAlpha(bandColor, 0.34f),
                    withAlpha(bandColor, 0.34f),
                    withAlpha(bandColor, 0.02f),
                ),
                floatArrayOf(0f, 0.25f, 0.75f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
    }
    canvas.drawPath(band, bandPaint)
    if (rank != 5) {
        val vertical = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                left, slashTop, left, slashBottom,
                intArrayOf(
                    withAlpha(bandColor, 0f),
                    withAlpha(bandColor, 0.30f),
                    withAlpha(bandColor, 0.30f),
                    withAlpha(bandColor, 0f),
                ),
                floatArrayOf(0f, 0.25f, 0.75f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(band, vertical)
    }

    val slashPaint = if (rank == 5) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                left, top, right, top,
                intArrayOf(
                    0xFFFF5C7A.toInt(),
                    0xFFFFC845.toInt(),
                    0xFF5BE38A.toInt(),
                    0xFF4DA3FF.toInt(),
                    0xFFC06BFF.toInt(),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
    } else {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = challengeSlashColor(rank) }
    }
    val leftSlash = Path().apply {
        moveTo(left + slant, slashTop)
        lineTo(left + slant + slashWidth, slashTop)
        lineTo(left + slashWidth, slashBottom)
        lineTo(left, slashBottom)
        close()
    }
    val rightSlash = Path().apply {
        moveTo(right - slashWidth, slashTop)
        lineTo(right, slashTop)
        lineTo(right - slant, slashBottom)
        lineTo(right - slant - slashWidth, slashBottom)
        close()
    }
    canvas.drawPath(leftSlash, slashPaint)
    canvas.drawPath(rightSlash, slashPaint)

    val typeface = ResourcesCompat.getFont(context, R.font.saira_light)
        ?.let { Typeface.create(it, Typeface.ITALIC) }
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
    val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = slashHeight * 1.43f
        color = TEXT_PRIMARY
        textAlign = Paint.Align.CENTER
    }
    canvas.save()
    canvas.scale(0.92f, 1f, left + width / 2f, top)
    canvas.drawText(
        level.toString(),
        left + width / 2f,
        top + topInset + slashHeight,
        numberPaint,
    )
    canvas.restore()
}

private fun challengeSlashColor(rank: Int): Int = when (rank) {
    1 -> 0xFF44D17C.toInt()
    2 -> 0xFF4DA3FF.toInt()
    3 -> 0xFFF47B2A.toInt()
    4 -> 0xFFFFC845.toInt()
    else -> 0xFFB8B8B8.toInt()
}

private fun challengeBandColor(rank: Int): Int = when (rank) {
    1 -> 0xFF8EF0B4.toInt()
    2 -> 0xFF9CCBFF.toInt()
    3 -> 0xFFFFB482.toInt()
    4 -> 0xFFFFE0A0.toInt()
    5 -> 0xFFFFD0B0.toInt()
    else -> 0xFFD8D8D8.toInt()
}

private fun withAlpha(color: Int, alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    return (color and 0x00FFFFFF) or (a shl 24)
}

private fun drawStatsTable(canvas: Canvas, result: QueryResult, margin: Float) {
    val right = POSTER_WIDTH - margin
    val left = right - 300f
    val panel = RectF(left - 14f, 52f, right, 278f)
    canvas.drawRoundRect(panel, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x990E1219.toInt() })
    canvas.drawRoundRect(
        panel,
        12f,
        12f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PANEL_STROKE
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        },
    )

    val statByRank = result.statsByDifficulty.associateBy { it.rank }
    val ranks = listOf("EZ", "HD", "IN", "AT")
    val ranksLeft = left + 54f
    val colW = (right - ranksLeft) / 4f
    ranks.forEachIndexed { index, rank ->
        drawText(
            canvas,
            rank,
            ranksLeft + colW * (index + 0.5f),
            108f,
            textPaint(20f, TEXT_MUTED, bold = true),
            Paint.Align.CENTER,
        )
    }

    val rows: List<Triple<String, Int, (String) -> Int>> = listOf(
        Triple("C", TEXT_PRIMARY) { rank: String -> statByRank[rank]?.clearCount ?: 0 },
        Triple("FC", ACCENT_CYAN) { rank: String -> statByRank[rank]?.fullComboCount ?: 0 },
        Triple("Phi", GOLD) { rank: String -> statByRank[rank]?.phiCount ?: 0 },
    )
    rows.forEachIndexed { rowIndex, row ->
        val baseline = 154f + rowIndex * 42f
        drawText(canvas, row.first, left, baseline, textPaint(21f, TEXT_SECONDARY, bold = true))
        ranks.forEachIndexed { index, rank ->
            drawText(
                canvas,
                row.third(rank).toString(),
                ranksLeft + colW * (index + 0.5f),
                baseline,
                textPaint(23f, row.second, bold = true),
                Paint.Align.CENTER,
            )
        }
    }
}

private fun drawScoreGrid(
    canvas: Canvas,
    records: List<ScoreRecord>,
    phiCount: Int,
    covers: Map<String, Bitmap?>,
    rankArt: Map<Int, Bitmap>,
    margin: Float,
    gap: Float,
    cardW: Float,
    cardH: Float,
    gridTop: Float,
) {
    records.forEachIndexed { index, record ->
        val column = index % 3
        val row = index / 3
        val isPhiSlot = index < phiCount
        drawScoreCard(
            canvas = canvas,
            record = record,
            x = margin + column * (cardW + gap),
            y = gridTop + row * (cardH + gap),
            w = cardW,
            h = cardH,
            label = if (isPhiSlot) "P${index + 1}" else "B${index - phiCount + 1}",
            labelColor = if (isPhiSlot) GOLD else TEXT_PRIMARY,
            cover = covers[record.songId],
            rankArt = rankArt,
        )
    }
}

private fun drawScoreCard(
    canvas: Canvas,
    record: ScoreRecord,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    label: String,
    labelColor: Int,
    cover: Bitmap?,
    rankArt: Map<Int, Bitmap>,
) {
    val rect = RectF(x, y, x + w, y + h)
    val clip = Path().apply { addRoundRect(rect, 8f, 8f, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(clip)

    canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARD_FILL })
    if (cover != null) {
        drawCenterCrop(canvas, cover, rect)
    } else {
        val placeholder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B222E.toInt() }
        canvas.drawRect(rect, placeholder)
    }

    // Left-to-right scrim keeps the text readable over the artwork.
    val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            x, y, x + w * 0.95f, y,
            0xF20A0D12.toInt(), 0x400A0D12, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(rect, scrim)
    val bottomScrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            x, y + h * 0.45f, x, y + h,
            0x00000000, 0x99000000.toInt(), Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(rect, bottomScrim)
    canvas.restore()

    // Slot label + accuracy (top-left).
    drawText(canvas, label, x + 13f, y + 28f, textPaint(20f, labelColor, bold = true))
    drawText(
        canvas,
        "ACC ${formatAccuracy(record.accuracy)}",
        x + 13f,
        y + 50f,
        textPaint(13f, TEXT_MUTED),
    )

    // Difficulty badge moved to the top-right so it never covers the score.
    val badgeW = 44f
    val badge = RectF(x + w - 14f - badgeW, y + 10f, x + w - 14f, y + 34f)
    canvas.drawRoundRect(
        badge,
        5f,
        5f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = difficultyColor(record.rank) },
    )
    drawText(
        canvas,
        record.rank,
        badge.centerX(),
        badge.centerY() + 6f,
        textPaint(15f, 0xFFFFFFFF.toInt(), bold = true),
        Paint.Align.CENTER,
    )
    drawText(
        canvas,
        formatDifficulty(record.difficulty),
        badge.left - 6f,
        y + 29f,
        textPaint(16f, TEXT_PRIMARY, bold = true),
        Paint.Align.RIGHT,
    )

    // Song name and score.
    val songPaint = textPaint(24f, TEXT_PRIMARY, bold = true)
    drawText(canvas, ellipsize(record.songName, songPaint, w - 104f), x + 13f, y + 82f, songPaint)
    drawText(canvas, record.score.toString(), x + 13f, y + 120f, textPaint(31f, TEXT_PRIMARY, bold = true))

    // Official Phigros rank artwork (Phigros 2.0.0+ assets bundled in drawable-nodpi).
    val art = rankArt[rankRes(record)]
    if (art != null) {
        val targetH = 54f
        val targetW = targetH * art.width / art.height
        canvas.drawBitmap(
            art,
            null,
            RectF(x + w - 14f - targetW, y + 60f, x + w - 14f, y + 60f + targetH),
            null,
        )
    } else {
        val (glyph, glyphColor) = gradeGlyph(record)
        drawText(
            canvas,
            glyph,
            x + w - 16f,
            y + 112f,
            textPaint(50f, glyphColor, bold = true),
            Paint.Align.RIGHT,
        )
    }

    drawText(
        canvas,
        "${formatAccuracy(record.accuracy)} · ${formatRks(record.effectiveRks)}",
        x + w - 14f,
        y + h - 17f,
        textPaint(13f, TEXT_SECONDARY),
        Paint.Align.RIGHT,
    )
}

private fun drawAnalysisPanels(canvas: Canvas, result: QueryResult, top: Float, panelH: Float) {
    val left = RectF(28f, top, 524f, top + panelH)
    val right = RectF(544f, top, POSTER_WIDTH - 28f, top + panelH)
    listOf(left, right).forEach { panel ->
        canvas.drawRoundRect(panel, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PANEL_FILL })
        canvas.drawRoundRect(
            panel,
            12f,
            12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = PANEL_STROKE
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            },
        )
    }

    drawText(canvas, "谱面实力分析", left.left + 22f, top + 46f, textPaint(28f, TEXT_PRIMARY, bold = true))
    val analysis = result.analysis
    drawText(
        canvas,
        if (analysis == null) "标签样本不足" else "有效谱面 ${analysis.sampleCount} 张 · 本地标签",
        left.left + 22f,
        top + 74f,
        textPaint(16f, TEXT_MUTED),
    )

    if (analysis == null || analysis.dimensions.isEmpty()) {
        drawText(
            canvas,
            "暂无足够的标签数据",
            left.centerX(),
            top + panelH / 2f,
            textPaint(20f, TEXT_MUTED),
            Paint.Align.CENTER,
        )
    } else {
        drawRadar(
            canvas = canvas,
            dims = analysis.dimensions,
            centerX = left.left + 148f,
            centerY = top + 256f,
            radius = 92f,
        )
        drawTagColumn(
            canvas = canvas,
            x = left.left + 300f,
            top = top + 112f,
            strong = analysis.strongTags,
            weak = analysis.weakTags,
        )
        drawText(
            canvas,
            "标签来源社区投票 · 本地近似",
            left.left + 22f,
            top + panelH - 16f,
            textPaint(13f, TEXT_MUTED),
        )
    }

    drawText(canvas, "等效 RKS 直方图", right.left + 22f, top + 46f, textPaint(28f, TEXT_PRIMARY, bold = true))
    drawText(
        canvas,
        "AVG ${formatRks4(result.b30Average)}",
        right.right - 22f,
        top + 46f,
        textPaint(20f, GOLD, bold = true),
        Paint.Align.RIGHT,
    )
    drawHistogram(
        canvas = canvas,
        result = result,
        left = right.left + 62f,
        right = right.right - 22f,
        top = top + 94f,
        bottom = top + 374f,
    )
    drawLegend(canvas, right.left + 22f, top + panelH - 18f)
}

private fun drawRadar(canvas: Canvas, dims: List<DimensionScore>, centerX: Float, centerY: Float, radius: Float) {
    val count = dims.size
    if (count < 3) return
    val step = 2.0 * PI / count
    val maxValue = dims.mapNotNull { it.value }.maxOrNull() ?: 0.0
    val scaleMax = max(16.0, ceil((maxValue + 0.3) * 2) / 2)

    fun point(index: Int, length: Float): Pair<Float, Float> {
        val angle = -PI / 2 + index * step
        return Pair(
            centerX + (length * cos(angle)).toFloat(),
            centerY + (length * sin(angle)).toFloat(),
        )
    }

    val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x24FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
    }
    for (ring in 1..4) {
        val path = Path()
        for (i in 0 until count) {
            val (px, py) = point(i, radius * ring / 4f)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, grid)
    }
    val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF; strokeWidth = 1.2f }
    for (i in 0 until count) {
        val (px, py) = point(i, radius)
        canvas.drawLine(centerX, centerY, px, py, axis)
    }

    val dataPath = Path()
    val points = ArrayList<Pair<Float, Float>>(count)
    for (i in 0 until count) {
        val ratio = ((dims[i].value ?: 0.0) / scaleMax).coerceIn(0.0, 1.0).toFloat()
        points += point(i, radius * ratio)
    }
    points.forEachIndexed { index, (px, py) ->
        if (index == 0) dataPath.moveTo(px, py) else dataPath.lineTo(px, py)
    }
    dataPath.close()
    canvas.drawPath(dataPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x4D8B5CF6 })
    canvas.drawPath(
        dataPath,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ACCENT_PURPLE
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        },
    )
    points.forEach { (px, py) ->
        canvas.drawCircle(px, py, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT_PURPLE })
        canvas.drawCircle(px, py, 1.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
    }

    for (i in 0 until count) {
        val dim = dims[i]
        val (anchorX, anchorY) = point(i, radius + 22f)
        val dx = anchorX - centerX
        val align = when {
            dx > radius * 0.35f -> Paint.Align.LEFT
            dx < -radius * 0.35f -> Paint.Align.RIGHT
            else -> Paint.Align.CENTER
        }
        val offsetY = when {
            anchorY < centerY - radius * 0.5f -> -10f
            anchorY > centerY + radius * 0.5f -> 14f
            else -> 0f
        }
        drawText(canvas, dim.name, anchorX, anchorY + offsetY, textPaint(15f, TEXT_SECONDARY), align)
        drawText(
            canvas,
            dim.value?.let { formatRks(it) } ?: "--",
            anchorX,
            anchorY + offsetY + 18f,
            textPaint(15f, TEXT_PRIMARY, bold = true),
            align,
        )
    }
}

private fun drawTagColumn(
    canvas: Canvas,
    x: Float,
    top: Float,
    strong: List<TagScore>,
    weak: List<TagScore>,
) {
    drawText(canvas, "擅长", x, top + 20f, textPaint(18f, ACCENT_CYAN, bold = true))
    strong.take(3).forEachIndexed { index, tag ->
        val baseline = top + 48f + index * 26f
        drawText(canvas, "${index + 1}. ${tag.name}", x, baseline, textPaint(15f, TEXT_SECONDARY))
        drawText(
            canvas,
            formatRks(tag.value),
            x + 168f,
            baseline,
            textPaint(16f, ACCENT_CYAN, bold = true),
            Paint.Align.RIGHT,
        )
    }

    drawText(canvas, "薄弱", x, top + 164f, textPaint(18f, TEXT_MUTED, bold = true))
    weak.take(3).forEachIndexed { index, tag ->
        val baseline = top + 192f + index * 26f
        drawText(canvas, "${index + 1}. ${tag.name}", x, baseline, textPaint(15f, TEXT_SECONDARY))
        drawText(
            canvas,
            formatRks(tag.value),
            x + 168f,
            baseline,
            textPaint(16f, TEXT_MUTED, bold = true),
            Paint.Align.RIGHT,
        )
    }
}

private fun drawHistogram(canvas: Canvas, result: QueryResult, left: Float, right: Float, top: Float, bottom: Float) {
    val bars = result.b30Slots.ifEmpty { result.best }
    if (bars.isEmpty()) return
    val values = bars.map { it.effectiveRks }
    val minimum = values.minOrNull() ?: 0.0
    val maximum = values.maxOrNull() ?: 0.0
    val step = niceAxisStep(max(maximum - minimum, 0.2) / 4.0)
    val domainMin = floor((minimum - step * 0.1) / step) * step
    var domainMax = ceil((maximum + step * 0.1) / step) * step
    if (domainMax <= domainMin) domainMax = domainMin + step
    val tickCount = max(1, ((domainMax - domainMin) / step).roundToInt())
    val domainRange = (domainMax - domainMin).toFloat()

    fun yOf(value: Double): Float =
        top + (bottom - top) * (1f - ((value - domainMin) / domainRange).toFloat().coerceIn(0f, 1f))

    val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF; strokeWidth = 1f }
    for (index in 0..tickCount) {
        val level = domainMin + step * index
        val y = yOf(level)
        canvas.drawLine(left, y, right, y, grid)
        drawText(
            canvas,
            String.format(Locale.US, "%.2f", level),
            left - 8f,
            y + 4f,
            textPaint(13f, TEXT_MUTED),
            Paint.Align.RIGHT,
        )
    }

    val slot = (right - left) / bars.size
    val barWidth = (slot * 0.62f).coerceAtLeast(2f)
    val phiCount = result.phiSlotCount.coerceIn(0, bars.size)
    bars.forEachIndexed { index, record ->
        val x = left + slot * index + (slot - barWidth) / 2f
        val topY = yOf(record.effectiveRks)
        val color = if (index < phiCount) ACCENT_CYAN else ACCENT_BLUE
        canvas.drawRoundRect(
            RectF(x, topY, x + barWidth, bottom),
            1.5f,
            1.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color },
        )
    }

    val averageY = yOf(result.b30Average)
    val average = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAAFFFFFF.toInt()
        strokeWidth = 1.4f
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(9f, 7f), 0f)
    }
    canvas.drawLine(left, averageY, right, averageY, average)

    val axisLabel = textPaint(13f, TEXT_MUTED)
    if (phiCount == 0) {
        drawText(canvas, "B1-B${bars.size}", (left + right) / 2f, bottom + 20f, axisLabel, Paint.Align.CENTER)
    } else if (bars.size > phiCount) {
        drawText(
            canvas,
            "P1-P$phiCount",
            left + slot * phiCount / 2f,
            bottom + 20f,
            axisLabel,
            Paint.Align.CENTER,
        )
        val center = left + slot * phiCount + (right - left - slot * phiCount) / 2f
        drawText(
            canvas,
            "B1-B${bars.size - phiCount}",
            center,
            bottom + 20f,
            axisLabel,
            Paint.Align.CENTER,
        )
    } else {
        drawText(canvas, "P1-P${bars.size}", (left + right) / 2f, bottom + 20f, axisLabel, Paint.Align.CENTER)
    }
}

private fun drawLegend(canvas: Canvas, x: Float, baseline: Float) {
    fun swatch(color: Int, label: String, startX: Float): Float {
        canvas.drawRoundRect(
            RectF(startX, baseline - 11f, startX + 11f, baseline - 2f),
            2f,
            2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color },
        )
        drawText(canvas, label, startX + 16f, baseline, textPaint(13f, TEXT_MUTED))
        return startX + 16f + textPaint(13f, TEXT_MUTED).measureText(label) + 22f
    }
    var cursor = x
    cursor = swatch(ACCENT_CYAN, "P1-P3", cursor)
    cursor = swatch(ACCENT_BLUE, "B1-B27", cursor)
    cursor = swatch(0x66FFFFFF, "30 个有效谱位", cursor)
}

private fun drawSectionBand(canvas: Canvas, centerY: Float, title: String) {
    val titlePaint = textPaint(31f, TEXT_PRIMARY, bold = true).apply { letterSpacing = 0.12f }
    val titleWidth = titlePaint.measureText(title)
    val leftX = POSTER_WIDTH / 2f - titleWidth / 2f
    val rightX = POSTER_WIDTH / 2f + titleWidth / 2f

    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    canvas.drawRect(28f, centerY - 1f, leftX - 26f, centerY, line)
    canvas.drawRect(rightX + 26f, centerY - 1f, POSTER_WIDTH - 28f, centerY, line)

    // Decorative slashes flanking the title.
    val slash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
    for (i in 0 until 3) {
        val gap = 9f
        val offset = gap * (i + 1)
        drawSlash(canvas, leftX - 24f - offset, centerY, slash)
        drawSlash(canvas, rightX + 24f + offset, centerY, slash)
    }

    drawText(canvas, title, POSTER_WIDTH / 2f, centerY + 11f, titlePaint, Paint.Align.CENTER)
    val underline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD }
    canvas.drawRect(POSTER_WIDTH / 2f - 78f, centerY + 22f, POSTER_WIDTH / 2f + 78f, centerY + 26f, underline)
}

private fun drawSlash(canvas: Canvas, centerX: Float, centerY: Float, paint: Paint) {
    val path = Path().apply {
        moveTo(centerX + 5f, centerY - 11f)
        lineTo(centerX + 9f, centerY - 11f)
        lineTo(centerX + 4f, centerY + 11f)
        lineTo(centerX, centerY + 11f)
        close()
    }
    canvas.drawPath(path, paint)
}

private fun drawFooter(context: Context, canvas: Canvas, result: QueryResult, top: Float) {
    // Same Saira wordmark + cyan glow as the cold-start splash ("PhiView").
    val logoFont = ResourcesCompat.getFont(context, R.font.saira_regular)
    val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = logoFont
        textSize = 40f
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.02f
    }
    val centerX = POSTER_WIDTH / 2f
    val baseline = top + 48f
    logoPaint.color = withAlpha(0xFF6FE8FF.toInt(), 0.32f)
    logoPaint.setShadowLayer(34f, 0f, 0f, 0xFF6FE8FF.toInt())
    canvas.drawText("PhiView", centerX, baseline, logoPaint)
    logoPaint.color = withAlpha(0xFF6FE8FF.toInt(), 0.55f)
    logoPaint.setShadowLayer(18f, 0f, 0f, 0xFF6FE8FF.toInt())
    canvas.drawText("PhiView", centerX, baseline, logoPaint)
    logoPaint.color = TEXT_PRIMARY
    logoPaint.setShadowLayer(10f, 0f, 0f, 0xFF6FE8FF.toInt())
    canvas.drawText("PhiView", centerX, baseline, logoPaint)

    drawText(
        canvas,
        "BEST 30 成绩分享图 · v${BuildConfig.VERSION_NAME}",
        POSTER_WIDTH / 2f,
        top + 80f,
        textPaint(16f, TEXT_MUTED),
        Paint.Align.CENTER,
    )
    drawText(
        canvas,
        "* 非官方第三方工具，与 Phigros 开发团队 Pigeon Games",
        POSTER_WIDTH / 2f,
        top + 118f,
        textPaint(15f, TEXT_MUTED),
        Paint.Align.CENTER,
    )
    drawText(
        canvas,
        "（南京鸽游网络有限公司）无隶属、授权或合作关系。",
        POSTER_WIDTH / 2f,
        top + 142f,
        textPaint(15f, TEXT_MUTED),
        Paint.Align.CENTER,
    )
    drawText(
        canvas,
        "生成于 ${result.updatedAt}",
        POSTER_WIDTH / 2f,
        top + 170f,
        textPaint(14f, 0xFF5C6675.toInt()),
        Paint.Align.CENTER,
    )
}

// ------------------------------------------------------------------ helpers

private var posterTypeface: Typeface? = null

private fun textPaint(size: Float, color: Int, bold: Boolean = false): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = posterTypeface ?: Typeface.DEFAULT
        isFakeBoldText = bold
    }

private fun drawText(
    canvas: Canvas,
    text: String,
    x: Float,
    y: Float,
    paint: Paint,
    align: Paint.Align = Paint.Align.LEFT,
) {
    paint.textAlign = align
    // Saira has no CJK glyphs; fall back to the system font for non-ASCII text.
    if (posterTypeface != null && text.any { it.code > 0x7F }) {
        paint.typeface = if (paint.isFakeBoldText) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    canvas.drawText(text, x, y, paint)
}

private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String =
    TextUtils.ellipsize(text, TextPaint(paint), maxWidth, TextUtils.TruncateAt.END).toString()

private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, rect: RectF) {
    if (bitmap.width <= 0 || bitmap.height <= 0) return
    val scale = max(rect.width() / bitmap.width, rect.height() / bitmap.height)
    val dx = rect.left + (rect.width() - bitmap.width * scale) / 2f
    val dy = rect.top + (rect.height() - bitmap.height * scale) / 2f
    canvas.save()
    canvas.translate(dx, dy)
    canvas.scale(scale, scale)
    canvas.drawBitmap(bitmap, 0f, 0f, null)
    canvas.restore()
}

private fun drawAvatar(canvas: Canvas, avatar: Bitmap?, playerName: String, rect: RectF) {
    val slant = rect.width() * 0.24f
    val path = Path().apply {
        moveTo(rect.left + slant, rect.top)
        lineTo(rect.right, rect.top)
        lineTo(rect.right - slant, rect.bottom)
        lineTo(rect.left, rect.bottom)
        close()
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            ACCENT_BLUE, ACCENT_PURPLE, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawPath(path, fill)
    if (avatar != null) {
        canvas.save()
        canvas.clipPath(path)
        drawCenterCrop(canvas, avatar, rect)
        canvas.restore()
    } else {
        drawText(
            canvas,
            playerName.take(1).uppercase(),
            rect.centerX(),
            rect.centerY() + 16f,
            textPaint(42f, TEXT_PRIMARY, bold = true),
            Paint.Align.CENTER,
        )
    }
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    canvas.drawPath(path, border)
}

/** Loads the official Phigros 2.0.0+ rank badges once per poster. */
private fun loadRankArt(context: Context): Map<Int, Bitmap> {
    val ids = listOf(
        R.drawable.rank_phi,
        R.drawable.rank_v_fc,
        R.drawable.rank_v,
        R.drawable.rank_s,
        R.drawable.rank_a,
        R.drawable.rank_b,
        R.drawable.rank_c,
        R.drawable.rank_f,
    )
    return ids.mapNotNull { id ->
        BitmapFactory.decodeResource(context.resources, id)?.let { id to it }
    }.toMap()
}

private fun rankRes(record: ScoreRecord): Int = when {
    record.score >= 1_000_000 -> R.drawable.rank_phi
    record.score >= 960_000 -> if (record.fullCombo) R.drawable.rank_v_fc else R.drawable.rank_v
    record.score >= 920_000 -> R.drawable.rank_s
    record.score >= 880_000 -> R.drawable.rank_a
    record.score >= 820_000 -> R.drawable.rank_b
    record.score >= 700_000 -> R.drawable.rank_c
    else -> R.drawable.rank_f
}

private fun gradeGlyph(record: ScoreRecord): Pair<String, Int> = when {
    record.score >= 1_000_000 -> "Φ" to GOLD
    record.score >= 960_000 -> "V" to ACCENT_CYAN
    record.score >= 920_000 -> "S" to 0xFFEFD9A0.toInt()
    record.score >= 880_000 -> "A" to 0xFFD9E0EA.toInt()
    record.score >= 820_000 -> "B" to 0xFFB7C0CE.toInt()
    record.score >= 700_000 -> "C" to 0xFF98A2B2.toInt()
    else -> "F" to 0xFF7C8798.toInt()
}

private fun difficultyColor(rank: String): Int = when (rank) {
    "EZ" -> DIFF_EZ
    "HD" -> DIFF_HD
    "IN" -> DIFF_IN
    "AT" -> DIFF_AT
    else -> 0xFF8A8A8A.toInt()
}

/** Mirrors phi-plugin's niceAxisStep: the first candidate that can hold [value]. */
private fun niceAxisStep(value: Double): Double {
    val candidates = doubleArrayOf(0.02, 0.05, 0.1, 0.2, 0.25, 0.5, 1.0)
    return candidates.firstOrNull { it >= value } ?: ceil(value)
}

private suspend fun loadCovers(
    context: Context,
    records: List<ScoreRecord>,
): Map<String, Bitmap?> = coroutineScope {
    records.distinctBy { it.songId }.map { record ->
        async {
            record.songId to withTimeoutOrNull(12_000) {
                CoverRepository.loadForPoster(context, record.songId)
            }
        }
    }.awaitAll().toMap()
}

private fun loadAvatar(context: Context, avatarId: String): Bitmap? {
    val assetName = when (avatarId) {
        "Cipher : /2&//<|0" -> "Cipher1"
        "Oblivion: PHIN" -> "OblivionPHIN"
        else -> avatarId
    }
    if (assetName.isBlank()) return null
    return runCatching {
        context.assets.open("avatars/$assetName.png").use(BitmapFactory::decodeStream)
    }.getOrNull()
}
