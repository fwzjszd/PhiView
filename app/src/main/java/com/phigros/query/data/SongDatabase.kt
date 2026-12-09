package com.phigros.query.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Song metadata bundled with the app (difficulty constants + display names).
 *
 * The table is generated from Phigros_Resource / phi-plugin `info.csv`.
 * When a save contains songs missing from the bundled table, the remote
 * phi-plugin table is fetched once and cached locally.
 */
class SongDatabase(private val context: Context) {

    private val songs = HashMap<String, SongInfo>()

    @Volatile
    private var loaded = false

    @Volatile
    private var lastRemoteAttempt = 0L

    private val cacheFile: File
        get() = File(context.filesDir, CACHE_NAME)

    @Synchronized
    fun ensureLoaded() {
        if (loaded) return
        context.resources.openRawResource(com.phigros.query.R.raw.songinfo)
            .bufferedReader(Charsets.UTF_8)
            .useLines { lines ->
                lines.forEach { line ->
                    if (line.isBlank()) return@forEach
                    val parts = line.split('\t')
                    if (parts.size < 7) return@forEach
                    val id = parts[0].trim()
                    if (id.isEmpty()) return@forEach
                    val diffs = buildMap {
                        listOf("EZ", "HD", "IN", "AT").forEachIndexed { index, rank ->
                            val raw = parts[index + 3].trim()
                            if (raw.isNotEmpty()) raw.toDoubleOrNull()?.let { put(rank, it) }
                        }
                    }
                    songs[id] = SongInfo(
                        id = id,
                        name = parts[1].trim(),
                        composer = parts[2].trim(),
                        difficulties = diffs,
                    )
                }
            }
        // Cached remote rows fill in songs added after this build was produced.
        runCatching {
            if (cacheFile.isFile) {
                val age = System.currentTimeMillis() - cacheFile.lastModified()
                if (age in 0..CACHE_MAX_AGE_MS) parseRemote(cacheFile.readText(), overwrite = false)
            }
        }
        loaded = true
    }

    fun find(rawKey: String): SongInfo? {
        if (!loaded) ensureLoaded()
        val base = if (rawKey.endsWith(".0")) rawKey.dropLast(2) else rawKey
        return songs[base] ?: songs[rawKey] ?: songs[base.substringBefore(':')]
    }

    /** Every song bundled with the app (or merged from the remote table). */
    @Synchronized
    fun allSongs(): List<SongInfo> {
        ensureLoaded()
        return songs.values.toList()
    }

    /**
     * Downloads the phi-plugin info table when [keys] contain songs that are not
     * present locally. Returns true when at least one new row was merged.
     */
    @Synchronized
    fun fetchMissing(keys: Collection<String>): Boolean {
        ensureLoaded()
        val missing = keys.map { if (it.endsWith(".0")) it.dropLast(2) else it }
            .filter { songs[it] == null }
            .toSet()
        if (missing.isEmpty()) return false

        // Cached table may already cover them even if it is older than the refresh window.
        if (cacheFile.isFile) {
            runCatching { parseRemote(cacheFile.readText(), overwrite = false) }
        }
        if (missing.all { songs[it] != null }) return true

        val now = System.currentTimeMillis()
        if (now - lastRemoteAttempt < REMOTE_RETRY_MS) return false
        lastRemoteAttempt = now

        val text = downloadRemote() ?: return false
        parseRemote(text, overwrite = true)
        runCatching { cacheFile.writeText(text) }
        return missing.any { songs[it] != null }
    }

    private fun parseRemote(text: String, overwrite: Boolean) {
        text.lineSequence().forEachIndexed { index, line ->
            if (line.isBlank()) return@forEachIndexed
            val parts = line.split('\t')
            if (parts.size < 12) return@forEachIndexed
            val id = parts[0].trim()
            if (id.isEmpty()) return@forEachIndexed
            if (index == 0 && id.equals("id", ignoreCase = true)) return@forEachIndexed
            if (!overwrite && songs.containsKey(id)) return@forEachIndexed
            val diffs = buildMap {
                listOf("EZ", "HD", "IN", "AT").forEachIndexed { offset, rank ->
                    parts[8 + offset].trim().toDoubleOrNull()?.let { put(rank, it) }
                }
            }
            songs[id] = SongInfo(
                id = id,
                name = parts[1].trim(),
                composer = parts[2].trim(),
                difficulties = diffs,
            )
        }
    }

    private fun downloadRemote(): String? {
        for (url in REMOTE_URLS) {
            try {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", "PhiView/1.1")
                }
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    return reader.readText()
                }
            } catch (_: Exception) {
                // Try the next mirror.
            }
        }
        return null
    }

    private companion object {
        const val CACHE_NAME = "songinfo_remote.tsv"
        const val CACHE_MAX_AGE_MS = 24L * 60 * 60 * 1000
        const val REMOTE_RETRY_MS = 6L * 60 * 60 * 1000
        val REMOTE_URLS = listOf(
            "https://cdn.jsdelivr.net/gh/Catrong/phi-plugin@main/resources/info/info.csv",
            "https://fastly.jsdelivr.net/gh/Catrong/phi-plugin@main/resources/info/info.csv",
            "https://raw.githubusercontent.com/Catrong/phi-plugin/main/resources/info/info.csv",
            "https://ghfast.top/https://raw.githubusercontent.com/Catrong/phi-plugin/main/resources/info/info.csv",
        )
    }
}
