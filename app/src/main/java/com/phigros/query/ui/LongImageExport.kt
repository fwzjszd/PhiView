package com.phigros.query.ui

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.Window
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/** Upper bound of the exported width; 1080p devices are exported at 2x. */
private const val MAX_EXPORT_WIDTH = 2160f

/**
 * Captures the whole LazyColumn as one tall bitmap by scrolling one viewport
 * at a time and stitching the PixelCopy frames together.
 *
 * Frames are captured at up to 2x the on-screen resolution (PixelCopy scales
 * the source rect into the destination bitmap) so text stays crisp after the
 * image is compressed by chat apps.
 */
internal suspend fun exportLongImage(
    window: Window,
    listState: LazyListState,
    bottomLimit: Int,
    boundsProvider: () -> Rect?,
): Bitmap = try {
    renderLongImage(window, listState, bottomLimit, 2f, boundsProvider)
} catch (_: OutOfMemoryError) {
    // Very long pages on low-memory devices fall back to native resolution.
    renderLongImage(window, listState, bottomLimit, 1f, boundsProvider)
}

private suspend fun renderLongImage(
    window: Window,
    listState: LazyListState,
    bottomLimit: Int,
    maxScale: Float,
    boundsProvider: () -> Rect?,
): Bitmap {
    val savedIndex = listState.firstVisibleItemIndex
    val savedOffset = listState.firstVisibleItemScrollOffset

    var result: Bitmap? = null
    var resultCanvas: Canvas? = null
    var width = 0
    var height = 0
    var capacity = 0
    var completed = false

    fun ensureCapacity(required: Int) {
        if (result == null) {
            val created = Bitmap.createBitmap(width, max(capacity, required), Bitmap.Config.ARGB_8888)
            result = created
            resultCanvas = Canvas(created)
            capacity = created.height
        } else if (required > capacity) {
            val grown = Bitmap.createBitmap(width, max(required, capacity * 2), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(grown)
            canvas.drawBitmap(result!!, 0f, 0f, null)
            result!!.recycle()
            result = grown
            resultCanvas = canvas
            capacity = grown.height
        }
    }

    try {
        listState.scrollToItem(0)
        // Two frames are enough for Compose to lay out and draw the list top.
        withFrameNanos { }
        withFrameNanos { }

        val bounds = boundsProvider() ?: error("页面尚未完成布局")
        // Never capture the floating bottom navigation bar that overlays the list.
        val rectTop = bounds.top.roundToInt()
        val rectBottom = min(bounds.bottom.roundToInt(), bottomLimit)
            .coerceAtLeast(rectTop + 1)
        val captureHeight = rectBottom - rectTop
        val scale = min(maxScale, MAX_EXPORT_WIDTH / bounds.width)
        width = (bounds.width * scale).roundToInt()
        height = (captureHeight * scale).roundToInt()
        require(width > 0 && height > 0) { "页面尚未完成布局" }
        capacity = height * 4
        val pixelRect = android.graphics.Rect(
            bounds.left.roundToInt(),
            rectTop,
            bounds.right.roundToInt(),
            rectBottom,
        )

        // total tracks the logical (unscaled) scroll distance.
        var total = 0
        var guard = 0
        while (guard++ < 80) {
            val frame = captureWindow(window, pixelRect, scale)
            val offsetY = (total * scale).roundToInt()
            ensureCapacity(offsetY + frame.height)
            resultCanvas!!.drawBitmap(frame, 0f, offsetY.toFloat(), null)
            frame.recycle()

            if (!listState.canScrollForward) break
            val consumed = listState.scrollBy(captureHeight.toFloat())
            if (consumed < 1f) break
            total += consumed.roundToInt()
            withFrameNanos { }
            withFrameNanos { }
        }

        val stitched = result ?: error("未能捕获页面")
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()
        val contentBottom = if (lastVisible != null) {
            ((total + lastVisible.offset + lastVisible.size) * scale).roundToInt()
        } else {
            ((total + captureHeight) * scale).roundToInt()
        }
        val stitchedBottom = (total * scale).roundToInt() + height
        val usedHeight = contentBottom
            .coerceAtLeast(height)
            .coerceAtMost(min(stitchedBottom, stitched.height))
        val output = if (usedHeight >= stitched.height) {
            stitched
        } else {
            val cropped = Bitmap.createBitmap(stitched, 0, 0, width, usedHeight)
            stitched.recycle()
            cropped
        }
        completed = true
        return output
    } finally {
        if (!completed) {
            result?.recycle()
        }
        withContext(NonCancellable) {
            listState.scrollToItem(savedIndex, savedOffset)
        }
    }
}

private suspend fun captureWindow(
    window: Window,
    rect: android.graphics.Rect,
    scale: Float,
): Bitmap =
    suspendCancellableCoroutine { continuation ->
        // PixelCopy scales the source rect into the destination bitmap, so a
        // larger destination yields a higher-resolution frame.
        val bitmap = Bitmap.createBitmap(
            (rect.width() * scale).roundToInt(),
            (rect.height() * scale).roundToInt(),
            Bitmap.Config.ARGB_8888,
        )
        PixelCopy.request(
            window,
            rect,
            bitmap,
            { copyResult ->
                if (copyResult == PixelCopy.SUCCESS) {
                    continuation.resume(bitmap)
                } else {
                    bitmap.recycle()
                    continuation.resumeWithException(
                        IllegalStateException("截图失败（代码 $copyResult）"),
                    )
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

/** Saves to the system gallery on Android 10+, or app pictures on older systems. */
internal fun saveLongImage(context: Context, bitmap: Bitmap, playerName: String): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val safeName = playerName.replace(Regex("[^\\p{L}\\p{N}_-]"), "_").ifBlank { "player" }
    val fileName = "PhigrosQuery_${safeName}_$stamp.png"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PhigrosQuery")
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
        return "相册/Pictures/PhigrosQuery/$fileName"
    }

    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "PhigrosQuery")
    dir.mkdirs()
    val file = File(dir, fileName)
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    return file.absolutePath
}

internal fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
internal fun LongImageButton(
    exporting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = !exporting,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(color = StatePurple, contentColor = Color.White),
    ) {
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (exporting) "生成中…" else "保存长图",
            fontSize = 13.sp,
            color = Color.White,
        )
    }
}
