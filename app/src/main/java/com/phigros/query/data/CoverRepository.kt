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
 * 曲绘来自 phi-plugin-ill 的 illLow / ill 目录，文件名与存档里的曲目 key 一致（去掉末尾 .0）。
 *
 * 少数曲目每个难度有独立曲绘（例如 What do you want more than a Happy ending?），
 * 这类图来自 phigros-illustration 仓库，文件名是「曲名 - 难度」。
 *
 * cdn.jsdelivr.net 与 raw.githubusercontent.com 在国内网络下经常不可达，
 * 因此按可用性依次尝试多个镜像，并记住本次会话中第一个成功的镜像。
 */
object CoverRepository {

    private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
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

    private val variantMirrors = listOf(
        "https://fastly.jsdelivr.net/gh/Shell-chen/phigros-illustration@main/illustration/{q}.png",
        "https://gcore.jsdelivr.net/gh/Shell-chen/phigros-illustration@main/illustration/{q}.png",
        "https://cdn.jsdelivr.net/gh/Shell-chen/phigros-illustration@main/illustration/{q}.png",
        "https://ghfast.top/https://raw.githubusercontent.com/Shell-chen/phigros-illustration/main/illustration/{q}.png",
        "https://gh-proxy.com/https://raw.githubusercontent.com/Shell-chen/phigros-illustration/main/illustration/{q}.png",
        "https://raw.githubusercontent.com/Shell-chen/phigros-illustration/main/illustration/{q}.png",
    )

    @Volatile
    private var preferredMirror = 0

    suspend fun load(context: Context, songId: String): Bitmap? =
        loadInternal(context, songId, highRes = false)

    /** Full-resolution illustration from the `ill` folder, used by the viewer. */
    suspend fun loadHighRes(context: Context, songId: String): Bitmap? =
        loadInternal(context, songId, highRes = true)

    /** Higher-resolution illustration used by the 2× share poster cards. */
    suspend fun loadForPoster(context: Context, songId: String): Bitmap? =
        loadInternal(context, songId, highRes = false, maxSize = 1024)

    /**
     * Rank-specific illustration. Only a handful of songs ship different art per
     * difficulty; returns null (and remembers it) for every other song.
     */
    suspend fun loadRankVariant(context: Context, songName: String, rank: String): Bitmap? {
        val title = songName.trim().removeSuffix("?").trim()
        if (title.isBlank()) return null
        val urlKey = Uri.encode("$title - ${rank.uppercase()}")
        return loadFromMirrors(
            context = context,
            cacheKey = "variant:$urlKey",
            urlKey = urlKey,
            highRes = true,
            urlMirrors = variantMirrors,
        )
    }

    /** Loads an illustration from absolute external URLs (special / SP songs). */
    suspend fun loadExternal(
        context: Context,
        cacheKey: String,
        urls: List<String>,
        highRes: Boolean = false,
    ): Bitmap? {
        val usable = urls.filter { it.startsWith("http") }
        if (usable.isEmpty()) return null
        return loadFromMirrors(
            context = context,
            cacheKey = "ext:$cacheKey",
            urlKey = "",
            highRes = highRes,
            urlMirrors = usable,
        )
    }

    private suspend fun loadInternal(
        context: Context,
        songId: String,
        highRes: Boolean,
        maxSize: Int? = null,
    ): Bitmap? {
        val key = songId.removeSuffix(".0")
        if (key.isBlank()) return null
        val urlMirrors = mirrors.map {
            it.replace("illLow", if (highRes) "ill" else "illLow")
        }
        return loadFromMirrors(
            context = context,
            cacheKey = when {
                maxSize != null -> "sd$maxSize:$key"
                highRes -> "hi:$key"
                else -> key
            },
            urlKey = Uri.encode(key),
            highRes = highRes,
            urlMirrors = urlMirrors,
            maxSize = maxSize,
        )
    }

    private suspend fun loadFromMirrors(
        context: Context,
        cacheKey: String,
        urlKey: String,
        highRes: Boolean,
        urlMirrors: List<String>,
        maxSize: Int? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        memory.get(cacheKey)?.let { return@withContext it }
        if (cacheKey in missing) return@withContext null

        val file = cacheFile(context, cacheKey)
        if (file.exists()) {
            decodeFile(file, highRes, maxSize)?.let {
                memory.put(cacheKey, it)
                return@withContext it
            }
        }

        permits.acquire()
        try {
            val start = preferredMirror
            var allNotFound = true
            for (offset in urlMirrors.indices) {
                val index = (start + offset) % urlMirrors.size
                val url = urlMirrors[index].replace("{q}", urlKey)
                when (val fetch = fetch(url)) {
                    is Fetch.Success -> {
                        val bitmap = decodeBytes(fetch.bytes, highRes, maxSize) ?: continue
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
        return File(cacheDirectory(context), "$name.png")
    }

    private fun cacheDirectory(context: Context): File = File(context.cacheDir, "covers")

    /** Bytes the downloaded illustrations currently occupy on disk. */
    fun cachedBytes(context: Context): Long = cacheDirectory(context).walkTopDown()
        .filter { it.isFile }
        .sumOf { it.length() }

    fun cachedCount(context: Context): Int = cacheDirectory(context).listFiles()?.size ?: 0

    /** Drops the in-memory bitmaps and the downloaded files. */
    fun clearCache(context: Context) {
        memory.evictAll()
        missing.clear()
        cacheDirectory(context).deleteRecursively()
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

    private fun decodeFile(file: File, highRes: Boolean = false, maxSize: Int? = null): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds, highRes, maxSize) },
        )
    }

    private fun decodeBytes(bytes: ByteArray, highRes: Boolean = false, maxSize: Int? = null): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds, highRes, maxSize) },
        )
    }

    private fun sampleSize(bounds: BitmapFactory.Options, highRes: Boolean = false, maxSize: Int? = null): Int {
        val limit = maxSize ?: if (highRes) 2048 else 384
        var sample = 1
        while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) {
            sample *= 2
        }
        return sample
    }
}
