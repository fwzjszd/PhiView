package com.phigros.query.data

import android.content.Context
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Result of loading a chart file for the preview tab. */
sealed class ChartLoadResult {
    class Success(val chart: ChartPreview, val fromCache: Boolean) : ChartLoadResult()
    class Failure(val message: String) : ChartLoadResult()
}

/**
 * Fetches the official chart file of one song difficulty from
 * [7aGiven/Phigros_Resource](https://github.com/7aGiven/Phigros_Resource) and
 * keeps it on disk, so previewing a chart twice works offline.
 */
class ChartRepository private constructor(private val context: Context) {

    private val memory = LruCache<String, ChartPreview>(3)

    suspend fun load(songId: String, rank: String): ChartLoadResult = withContext(Dispatchers.IO) {
        val key = cacheKey(songId, rank)
        memory.get(key)?.let { return@withContext ChartLoadResult.Success(it, fromCache = true) }

        val file = cacheFile(key)
        val cached = runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
        val cachedChart = cached?.let { ChartPreview.parse(it) }
        if (cachedChart != null) {
            memory.put(key, cachedChart)
            return@withContext ChartLoadResult.Success(cachedChart, fromCache = true)
        }

        val body = download(songId, rank)
            ?: return@withContext ChartLoadResult.Failure("谱面下载失败，请检查网络后重试")
        val chart = ChartPreview.parse(body)
            ?: return@withContext ChartLoadResult.Failure("谱面解析失败")

        runCatching {
            cacheDirectory().mkdirs()
            file.writeText(body)
        }
        memory.put(key, chart)
        ChartLoadResult.Success(chart, fromCache = false)
    }

    private fun download(songId: String, rank: String): String? {
        val path = "${songId}.0/${rank.uppercase(Locale.ROOT)}.json"
        for (mirror in MIRRORS) {
            val body = runCatching { request(mirror + path) }.getOrNull()
            if (body != null && body.contains("judgeLineList")) return body
        }
        return null
    }

    private fun request(url: String): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PhiView")
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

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

    /** Drops the in-memory charts and the downloaded files. */
    fun clearCache() {
        memory.evictAll()
        cacheDirectory().deleteRecursively()
    }

    companion object {
        private val MIRRORS = listOf(
            "https://cdn.jsdelivr.net/gh/7aGiven/Phigros_Resource@chart/",
            "https://ghfast.top/https://raw.githubusercontent.com/7aGiven/Phigros_Resource/chart/",
            "https://gh-proxy.com/https://raw.githubusercontent.com/7aGiven/Phigros_Resource/chart/",
            "https://raw.githubusercontent.com/7aGiven/Phigros_Resource/chart/",
        )

        @Volatile
        private var instance: ChartRepository? = null

        fun get(context: Context): ChartRepository = instance ?: synchronized(this) {
            instance ?: ChartRepository(context.applicationContext).also { instance = it }
        }
    }
}
