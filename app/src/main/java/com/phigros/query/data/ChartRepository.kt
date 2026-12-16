package com.phigros.query.data

import android.content.Context
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outcome of one chart file request. */
sealed interface ChartLoadResult {
    class Success(val chart: ChartPreview, val fromCache: Boolean) : ChartLoadResult
    class Failure(val message: String) : ChartLoadResult
}

/**
 * Source of the chart files used by the preview.
 *
 * The official chart JSON (one file per song and difficulty) comes from the
 * `chart` branch of 7aGiven/Phigros_Resource. That repository is hosted on
 * GitHub only, so the download is attempted through several mirrors in order
 * of availability, and every chart is cached on disk afterwards: a difficulty
 * is downloaded once and then previews offline.
 */
class ChartRepository private constructor(private val context: Context) {

    private val memory = object : LruCache<String, ChartPreview>(MEMORY_ENTRIES) {
        override fun sizeOf(key: String, value: ChartPreview): Int = 1
    }

    /**
     * Loads the chart of [songId] / [rank]. Parsing happens on the IO
     * dispatcher; [refresh] ignores a cached file so a broken download can be
     * retried.
     */
    suspend fun load(
        songId: String,
        rank: String,
        refresh: Boolean = false,
    ): ChartLoadResult = withContext(Dispatchers.IO) {
        val key = cacheKey(songId, rank)
        if (!refresh) memory.get(key)?.let { return@withContext ChartLoadResult.Success(it, true) }

        val file = cacheFile(key)
        if (!refresh && file.isFile) {
            parse(songId, rank, file.readText())?.let {
                memory.put(key, it)
                return@withContext ChartLoadResult.Success(it, true)
            }
            // A truncated or outdated file would fail forever; drop it.
            runCatching { file.delete() }
        }

        val id = songId.removeSuffix(".0")
        var notFound = true
        for (mirror in MIRRORS) {
            val url = mirror
                .replace("{id}", Uri.encode(id))
                .replace("{rank}", rank.uppercase(Locale.ROOT))
            when (val download = download(url)) {
                is Download.Success -> {
                    val chart = parse(songId, rank, download.text)
                    if (chart == null) {
                        notFound = false
                        continue
                    }
                    file.parentFile?.mkdirs()
                    runCatching { file.writeText(download.text) }
                    memory.put(key, chart)
                    return@withContext ChartLoadResult.Success(chart, false)
                }
                Download.NotFound -> Unit
                Download.Error -> notFound = false
            }
        }
        if (!notFound && file.isFile) {
            // The refresh failed, but the cached copy is still usable.
            parse(songId, rank, file.readText())?.let {
                memory.put(key, it)
                return@withContext ChartLoadResult.Success(it, true)
            }
        }
        if (notFound) {
            ChartLoadResult.Failure("该难度没有可用的谱面文件。")
        } else {
            ChartLoadResult.Failure("谱面文件获取失败，请检查网络后重试。")
        }
    }

    private fun parse(songId: String, rank: String, text: String): ChartPreview? =
        runCatching { ChartPreviewParser.parse(songId, rank, text) }.getOrNull()

    private fun cacheKey(songId: String, rank: String): String =
        "${songId.removeSuffix(".0")}|${rank.uppercase(Locale.ROOT)}"

    private fun cacheDirectory(): File = File(context.filesDir, "charts")

    private fun cacheFile(key: String): File {
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(cacheDirectory(), "$name.json")
    }

    /** Bytes the downloaded chart files currently occupy on disk. */
    fun cachedBytes(): Long = cacheDirectory().walkTopDown()
        .filter { it.isFile }
        .sumOf { it.length() }

    fun cachedCount(): Int = cacheDirectory().listFiles()?.size ?: 0

    /** Drops the in-memory charts and the downloaded files; returns whether anything was removed. */
    fun clearCache(): Boolean {
        memory.evictAll()
        return cacheDirectory().deleteRecursively()
    }

    private sealed interface Download {
        class Success(val text: String) : Download
        object NotFound : Download
        object Error : Download
    }

    private fun download(url: String): Download = runCatching {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 35_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PhiView/1.1")
        try {
            when (connection.responseCode) {
                in 200..299 -> {
                    // Most charts are under 2 MB, but AT charts can reach
                    // 20 MB+ (ハテ AT is ~16.7 MB). Reject only bodies far
                    // beyond any real chart (usually a proxy error page).
                    if (connection.contentLengthLong > MAX_BYTES) return@runCatching Download.Error
                    val bytes = connection.inputStream.use { stream ->
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            val read = stream.read(chunk)
                            if (read < 0) break
                            if (buffer.size() + read > MAX_BYTES) return@runCatching Download.Error
                            buffer.write(chunk, 0, read)
                        }
                        buffer.toByteArray()
                    }
                    val text = String(bytes, Charsets.UTF_8)
                    if (text.startsWith("404")) Download.NotFound else Download.Success(text)
                }
                404 -> Download.NotFound
                else -> Download.Error
            }
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(Download.Error)

    companion object {
        private const val MEMORY_ENTRIES = 3
        private const val MAX_BYTES = 48 * 1024 * 1024

        private const val RAW =
            "https://raw.githubusercontent.com/7aGiven/Phigros_Resource/refs/heads/chart/{id}.0/{rank}.json"

        /** jsDelivr first (usually reachable in and out of China), then GitHub proxies. */
        private val MIRRORS = listOf(
            "https://gcore.jsdelivr.net/gh/7aGiven/Phigros_Resource@chart/{id}.0/{rank}.json",
            "https://gh-proxy.com/$RAW",
            "https://ghfast.top/$RAW",
            "https://ghproxy.net/$RAW",
            RAW,
        )

        @Volatile
        private var instance: ChartRepository? = null

        fun get(context: Context): ChartRepository =
            instance ?: synchronized(this) {
                instance ?: ChartRepository(context.applicationContext).also { instance = it }
            }
    }
}
