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

    private val catalogCache: File
        get() = File(context.filesDir, "catalog_info.csv")

    private val diffCache: File
        get() = File(context.filesDir, "catalog_diff.csv")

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
        // Latest catalog snapshot (info + difficulty tables) cached on the last refresh.
        runCatching { if (catalogCache.isFile) parseCatalog(catalogCache.readText()) }
        runCatching { if (diffCache.isFile) parseDifficulty(diffCache.readText()) }
        loaded = true
    }

    /**
     * Pulls the latest song catalog from the phi-plugin resource tables so the
     * search page always reflects newly released songs and updated constants.
     * Runs on the caller's thread (call from Dispatchers.IO).
     */
    @Synchronized
    fun refreshLatest(): Boolean {
        ensureLoaded()
        val info = download(CATALOG_URLS)
        val diff = download(DIFFICULTY_URLS)
        if (info == null && diff == null) return false
        info?.let { parseCatalog(it) }
        diff?.let { parseDifficulty(it) }
        runCatching { info?.let { catalogCache.writeText(it) } }
        runCatching { diff?.let { diffCache.writeText(it) } }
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

    /** New 8-column comma-separated catalog: id, name, composer, illustrator, EZ..AT charters. */
    private fun parseCatalog(text: String) {
        text.lineSequence().drop(1).forEach { line ->
            if (line.isBlank()) return@forEach
            val cells = splitCsv(line)
            if (cells.size < 3) return@forEach
            val id = cells[0].trim()
            if (id.isEmpty()) return@forEach
            val name = cells[1].trim()
            val composer = cells[2].trim()
            val existing = songs[id]
            songs[id] = if (existing != null) {
                existing.copy(
                    name = name.ifEmpty { existing.name },
                    composer = composer.ifEmpty { existing.composer },
                )
            } else {
                SongInfo(id = id, name = name, composer = composer, difficulties = emptyMap())
            }
        }
    }

    /** Constant table: id,EZ,HD,IN,AT (empty cell = difficulty not present). */
    private fun parseDifficulty(text: String) {
        text.lineSequence().drop(1).forEach { line ->
            if (line.isBlank()) return@forEach
            val cells = splitCsv(line)
            if (cells.size < 2) return@forEach
            val id = cells[0].trim()
            if (id.isEmpty()) return@forEach
            val existing = songs[id]
            val diffs = buildMap {
                RANKS.forEachIndexed { index, rank ->
                    val value = cells.getOrNull(index + 1)?.trim()?.toDoubleOrNull()
                    if (value != null) {
                        put(rank, value)
                    } else {
                        // The remote table occasionally lags behind the bundled
                        // one (it currently omits 26 AT entries); never drop a
                        // difficulty we already know about just because the
                        // remote cell is empty.
                        existing?.difficulties?.get(rank)?.let { put(rank, it) }
                    }
                }
            }
            if (diffs.isEmpty()) return@forEach
            songs[id] = existing?.copy(difficulties = diffs) ?: SongInfo(
                id = id,
                name = id.substringBefore('.').ifEmpty { id },
                composer = "",
                difficulties = diffs,
            )
        }
    }

    private fun splitCsv(line: String): List<String> {
        val cells = ArrayList<String>()
        val current = StringBuilder()
        var quoted = false
        for (ch in line) {
            when {
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> {
                    cells += current.toString()
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
        }
        cells += current.toString()
        return cells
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
        private const val CATALOG_BASE =
            "https://cdn.jsdelivr.net/gh/Catrong/phi-plugin-resources@main/info/"
        val CATALOG_URLS = listOf(
            CATALOG_BASE + "info.csv",
            "https://fastly.jsdelivr.net/gh/Catrong/phi-plugin-resources@main/info/info.csv",
            "https://raw.githubusercontent.com/Catrong/phi-plugin-resources/main/info/info.csv",
            "https://ghfast.top/https://raw.githubusercontent.com/Catrong/phi-plugin-resources/main/info/info.csv",
        )
        val DIFFICULTY_URLS = listOf(
            CATALOG_BASE + "difficulty.csv",
            "https://fastly.jsdelivr.net/gh/Catrong/phi-plugin-resources@main/info/difficulty.csv",
            "https://raw.githubusercontent.com/Catrong/phi-plugin-resources/main/info/difficulty.csv",
            "https://ghfast.top/https://raw.githubusercontent.com/Catrong/phi-plugin-resources/main/info/difficulty.csv",
        )
    }
}
