package com.phigros.query.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 曲绘来自 phi-plugin-ill 的 illLow 目录，文件名与存档里的曲目 key 一致（去掉末尾 .0）。
 *
 * cdn.jsdelivr.net 与 raw.githubusercontent.com 在国内网络下经常不可达，
 * 因此按可用性依次尝试多个镜像，并记住本次会话中第一个成功的镜像。
 */
object CoverRepository {

    private val memory = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val permits = Semaphore(3)
    /** 所有镜像都返回 404 的曲目（确实没有曲绘），避免反复请求。 */
    private val missing = ConcurrentHashMap.newKeySet<String>()

    private val mirrors = listOf(
        "https://fastly.jsdelivr.net/gh/Catrong/phi-plugin-ill@main/illLow/{q}.png",
        "https://gcore.jsdelivr.net/gh/Catrong/phi-plugin-ill@main/illLow/{q}.png",
        "https://cdn.jsdelivr.net/gh/Catrong/phi-plugin-ill@main/illLow/{q}.png",
        "https://ghfast.top/https://raw.githubusercontent.com/Catrong/phi-plugin-ill/main/illLow/{q}.png",
        "https://gh-proxy.com/https://raw.githubusercontent.com/Catrong/phi-plugin-ill/main/illLow/{q}.png",
        "https://raw.githubusercontent.com/Catrong/phi-plugin-ill/main/illLow/{q}.png",
    )

    @Volatile
    private var preferredMirror = 0

    suspend fun load(context: Context, songId: String): Bitmap? =
        loadInternal(context, songId, highRes = false)

    /** Full-resolution illustration from the `ill` folder, used by the viewer. */
    suspend fun loadHighRes(context: Context, songId: String): Bitmap? =
        loadInternal(context, songId, highRes = true)

    private suspend fun loadInternal(
        context: Context,
        songId: String,
        highRes: Boolean,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = songId.removeSuffix(".0")
        if (key.isBlank()) return@withContext null
        val cacheKey = if (highRes) "hi:$key" else key
        memory.get(cacheKey)?.let { return@withContext it }
        if (cacheKey in missing) return@withContext null

        val file = cacheFile(context, cacheKey)
        if (file.exists()) {
            decodeFile(file, highRes)?.let {
                memory.put(cacheKey, it)
                return@withContext it
            }
        }

        permits.acquire()
        try {
            val encoded = Uri.encode(key)
            val start = preferredMirror
            var allNotFound = true
            for (offset in mirrors.indices) {
                val index = (start + offset) % mirrors.size
                val url = mirrors[index]
                    .replace("illLow", if (highRes) "ill" else "illLow")
                    .replace("{q}", encoded)
                when (val fetch = fetch(url)) {
                    is Fetch.Success -> {
                        val bitmap = decodeBytes(fetch.bytes, highRes) ?: continue
                        file.parentFile?.mkdirs()
                        runCatching { file.writeBytes(fetch.bytes) }
                        preferredMirror = index
                        memory.put(cacheKey, bitmap)
                        return@withContext bitmap
                    }
                    Fetch.NotFound -> Unit
                    Fetch.Error -> allNotFound = false
                }
            }
            if (allNotFound) missing += cacheKey
            null
        } finally {
            permits.release()
        }
    }

    private fun cacheFile(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, "covers"), "$name.png")
    }

    private sealed interface Fetch {
        class Success(val bytes: ByteArray) : Fetch
        object NotFound : Fetch
        object Error : Fetch
    }

    private fun fetch(url: String): Fetch = runCatching {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 5_000
        connection.readTimeout = 12_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PhiView/1.1")
        try {
            when (connection.responseCode) {
                in 200..299 -> Fetch.Success(connection.inputStream.use { it.readBytes() })
                404 -> Fetch.NotFound
                else -> Fetch.Error
            }
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(Fetch.Error)

    private fun decodeFile(file: File, highRes: Boolean = false): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds, highRes) },
        )
    }

    private fun decodeBytes(bytes: ByteArray, highRes: Boolean = false): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds, highRes) },
        )
    }

    private fun sampleSize(bounds: BitmapFactory.Options, highRes: Boolean = false): Int {
        val limit = if (highRes) 2048 else 384
        var sample = 1
        while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) {
            sample *= 2
        }
        return sample
    }
}
