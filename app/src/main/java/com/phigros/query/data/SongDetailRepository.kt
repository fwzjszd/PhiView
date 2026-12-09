package com.phigros.query.data

import android.content.Context
import com.phigros.query.R
import org.json.JSONObject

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
 * Reads the chart detail tables bundled in `res/raw` (generated from the
 * phi-plugin resource pack): charter, illustrator, BPM, duration and note
 * counts for every song, so details work offline and cover the whole song list.
 */
class SongDetailRepository private constructor(private val context: Context) {

    private val metas = HashMap<String, SongMeta>()

    @Volatile
    private var loaded = false

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        runCatching { parseMeta(readRaw(R.raw.chart_meta)) }
        runCatching { parseNotes(readRaw(R.raw.chart_notes)) }
        loaded = metas.isNotEmpty()
        return loaded
    }

    fun meta(songId: String): SongMeta? {
        ensureLoaded()
        return metas[songId]
    }

    private fun readRaw(id: Int): String =
        context.resources.openRawResource(id).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun upsert(id: String, block: (SongMeta) -> SongMeta) {
        metas[id] = block(metas[id] ?: SongMeta())
    }

    private fun parseMeta(text: String) {
        val root = JSONObject(text)
        root.keys().forEach { id ->
            val info = root.optJSONObject(id) ?: return@forEach
            val charters = info.optJSONObject("charters")?.let { obj ->
                buildMap {
                    RANKS.forEach { rank ->
                        val value = obj.optString(rank)
                        if (value.isNotBlank()) put(rank, value)
                    }
                }
            }.orEmpty()
            upsert(id) {
                it.copy(
                    bpm = info.optString("bpm"),
                    length = info.optString("length"),
                    chapter = info.optString("chapter"),
                    illustrator = info.optString("illustrator"),
                    charters = charters,
                )
            }
        }
    }

    private fun parseNotes(text: String) {
        val root = JSONObject(text)
        root.keys().forEach { id ->
            val levels = root.optJSONObject(id) ?: return@forEach
            val notes = buildMap {
                RANKS.forEach { rank ->
                    // [tap, drag, hold, flick]
                    val counts = levels.optJSONArray(rank) ?: return@forEach
                    if (counts.length() < 4) return@forEach
                    val note = NoteCounts(
                        tap = counts.optInt(0),
                        drag = counts.optInt(1),
                        hold = counts.optInt(2),
                        flick = counts.optInt(3),
                    )
                    if (note.total > 0) put(rank, note)
                }
            }
            if (notes.isNotEmpty()) upsert(id) { it.copy(notes = notes) }
        }
    }

    companion object {
        private val RANKS = listOf("EZ", "HD", "IN", "AT")

        @Volatile
        private var instance: SongDetailRepository? = null

        fun get(context: Context): SongDetailRepository =
            instance ?: synchronized(this) {
                instance ?: SongDetailRepository(context.applicationContext).also { instance = it }
            }
    }
}
