package com.phigros.query.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Note counts of a single chart (物量). */
data class NoteCounts(
    val tap: Int,
    val drag: Int,
    val hold: Int,
    val flick: Int,
) {
    val total: Int get() = tap + drag + hold + flick
}

/** Extra chart metadata that is not part of the bundled song table. */
data class SongMeta(
    val bpm: String = "",
    val length: String = "",
    val chapter: String = "",
    val illustrator: String = "",
    val charters: Map<String, String> = emptyMap(),
    val notes: Map<String, NoteCounts> = emptyMap(),
)

/**
 * Downloads the phi-plugin resource tables (info.csv / notesInfo.json /
 * infolist.json) that add charter, illustrator, BPM, duration and note counts
 * to [SongDatabase]. Everything is cached in `filesDir` for a week.
 */
class SongDetailRepository private constructor(private val context: Context) {

    private val metas = HashMap<String, SongMeta>()

    @Volatile
    private var loaded = false

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        val csv = cached(CACHE_CSV, INFO_URLS)
        val notes = cached(CACHE_NOTES, NOTES_URLS)
        val list = cached(CACHE_LIST, LIST_URLS)
        parseCsv(csv)
        parseNotes(notes)
        parseList(list)
        loaded = metas.isNotEmpty()
        return loaded
    }

    fun meta(songId: String): SongMeta? {
        ensureLoaded()
        return metas[songId]
    }

    private fun upsert(id: String, block: (SongMeta) -> SongMeta) {
        metas[id] = block(metas[id] ?: SongMeta())
    }

    private fun parseCsv(text: String?) {
        text?.lineSequence()?.drop(1)?.forEach { line ->
            if (line.isBlank()) return@forEach
            val cells = splitCsv(line)
            if (cells.size < 8) return@forEach
            val id = cells[0].trim()
            if (id.isEmpty()) return@forEach
            val charters = buildMap {
                RANKS.forEachIndexed { index, rank ->
                    cells[4 + index].trim().takeIf { it.isNotEmpty() }?.let { put(rank, it) }
                }
            }
            upsert(id) {
                it.copy(
                    illustrator = cells[3].trim(),
                    charters = charters,
                )
            }
        }
    }

    private fun parseNotes(text: String?) {
        if (text.isNullOrBlank()) return
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return
        root.keys().forEach song@{ id ->
            val chart = root.optJSONObject(id) ?: return@song
            val notes = buildMap {
                RANKS.forEach rank@{ rank ->
                    val counts = chart.optJSONObject(rank) ?: return@rank
                    val note = NoteCounts(
                        tap = counts.optInt("tap"),
                        drag = counts.optInt("drag"),
                        hold = counts.optInt("hold"),
                        flick = counts.optInt("flicke"),
                    )
                    if (note.total > 0) put(rank, note)
                }
            }
            if (notes.isNotEmpty()) upsert(id) { it.copy(notes = notes) }
        }
    }

    private fun parseList(text: String?) {
        if (text.isNullOrBlank()) return
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return
        root.keys().forEach { id ->
            val info = root.optJSONObject(id) ?: return@forEach
            upsert(id) {
                it.copy(
                    bpm = info.optString("bpm"),
                    length = info.optString("length"),
                    chapter = info.optString("chapter"),
                )
            }
        }
    }

    private fun cached(name: String, urls: List<String>): String? {
        val file = File(context.filesDir, name)
        val fresh = file.isFile &&
            System.currentTimeMillis() - file.lastModified() < CACHE_MAX_AGE_MS
        if (fresh) return runCatching { file.readText() }.getOrNull()
        val text = download(urls)
        if (text != null) {
            runCatching { file.writeText(text) }
            return text
        }
        return if (file.isFile) runCatching { file.readText() }.getOrNull() else null
    }

    private fun download(urls: List<String>): String? {
        for (url in urls) {
            try {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6_000
                    readTimeout = 10_000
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

    companion object {
        private const val CACHE_CSV = "detail_info.csv"
        private const val CACHE_NOTES = "detail_notes.json"
        private const val CACHE_LIST = "detail_infolist.json"
        private const val CACHE_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        private val RANKS = listOf("EZ", "HD", "IN", "AT")

        private const val BASE =
            "https://cdn.jsdelivr.net/gh/Catrong/phi-plugin-resources@main/info/"
        private const val FASTLY =
            "https://fastly.jsdelivr.net/gh/Catrong/phi-plugin-resources@main/info/"
        private const val RAW =
            "https://raw.githubusercontent.com/Catrong/phi-plugin-resources/main/info/"
        private const val GHFAST =
            "https://ghfast.top/https://raw.githubusercontent.com/Catrong/phi-plugin-resources/main/info/"

        private fun mirrors(file: String) = listOf(
            BASE + file,
            FASTLY + file,
            RAW + file,
            GHFAST + file,
        )

        private val INFO_URLS = mirrors("info.csv")
        private val NOTES_URLS = mirrors("notesInfo.json")
        private val LIST_URLS = mirrors("infolist.json")

        @Volatile
        private var instance: SongDetailRepository? = null

        fun get(context: Context): SongDetailRepository =
            instance ?: synchronized(this) {
                instance ?: SongDetailRepository(context.applicationContext).also { instance = it }
            }
    }
}
