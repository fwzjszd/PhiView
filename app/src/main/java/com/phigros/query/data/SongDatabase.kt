package com.phigros.query.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Song metadata bundled with the app (difficulty constants + display names).
 *
 * The table is generated from the phi-plugin `info.csv` main table. Both the
 * periodic catalog refresh and the save-missing lookup use that same actively
 * maintained table, cached locally, so new songs and updated constants arrive
 * without a stale second table overwriting known values.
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
        // One-time cleanup of caches written by older builds that used the
        // discontinued phi-plugin-resources info/difficulty tables.
        runCatching { File(context.filesDir, "catalog_info.csv").delete() }
        runCatching { File(context.filesDir, "catalog_diff.csv").delete() }
        loaded = true
    }

    /**
     * Pulls the latest song catalog from the phi-plugin main table so the
     * search page always reflects newly released songs and updated constants.
     * Runs on the caller's thread (call from Dispatchers.IO).
     */
    @Synchronized
    fun refreshLatest(): Boolean {
        ensureLoaded()
        val text = downloadRemote() ?: return false
        parseRemote(text, overwrite = true)
        runCatching { cacheFile.writeText(text) }
        return true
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
            val existing = songs[id]
            val diffs = buildMap {
                RANKS.forEachIndexed { offset, rank ->
                    val value = parts[8 + offset].trim().toDoubleOrNull()
                    if (value != null) {
                        put(rank, value)
                    } else if (overwrite) {
                        // The remote table can lag behind the bundled one on
                        // individual difficulty cells; never drop a difficulty
                        // we already know about just because a cell is empty.
                        existing?.difficulties?.get(rank)?.let { put(rank, it) }
                    }
                }
            }
            songs[id] = SongInfo(
                id = id,
                name = parts[1].trim().ifEmpty { existing?.name.orEmpty() },
                composer = parts[2].trim().ifEmpty { existing?.composer.orEmpty() },
                difficulties = diffs,
            )
        }
    }

    private fun download(urls: List<String>): String? {
        for (url in urls) {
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

    private fun downloadRemote(): String? = download(REMOTE_URLS)

    private companion object {
        const val CACHE_NAME = "songinfo_remote.tsv"
        const val CACHE_MAX_AGE_MS = 24L * 60 * 60 * 1000
        const val REMOTE_RETRY_MS = 6L * 60 * 60 * 1000
        val RANKS = listOf("EZ", "HD", "IN", "AT")
        val REMOTE_URLS = listOf(
            "https://cdn.jsdelivr.net/gh/Catrong/phi-plugin@main/resources/info/info.csv",
            "https://fastly.jsdelivr.net/gh/Catrong/phi-plugin@main/resources/info/info.csv",
            "https://raw.githubusercontent.com/Catrong/phi-plugin/main/resources/info/info.csv",
            "https://ghfast.top/https://raw.githubusercontent.com/Catrong/phi-plugin/main/resources/info/info.csv",
        )
    }
}
