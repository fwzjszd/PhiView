package com.phigros.query.data

import android.content.Context
import org.json.JSONObject

/** One special (April Fools) chart of an SP song. */
data class SpChart(
    val name: String,
    val level: String,
    val difficulty: String,
    val combo: Int,
    val charter: String,
)

/**
 * Songs that only exist as special / April Fools entries (`chapter: SP`).
 * They are standalone searchable entries and are never merged into the
 * regular song difficulty list.
 */
data class SpSong(
    val id: String,
    val name: String,
    val uiName: String,
    val composer: String,
    val illustrator: String,
    val chapter: String,
    val bpm: String,
    val length: String,
    val note: String,
    val illustration: String,
    val illustrationBig: String,
    val charts: List<SpChart>,
)

/** Parses the bundled `spinfo.json` snapshot of phi-plugin special songs. */
class SpSongDatabase(private val context: Context) {

    private var songs: List<SpSong>? = null

    @Synchronized
    fun all(): List<SpSong> {
        songs?.let { return it }
        val parsed = runCatching {
            val text = context.resources.openRawResource(com.phigros.query.R.raw.spinfo)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val root = JSONObject(text)
            root.keys().asSequence().map { key ->
                val obj = root.optJSONObject(key) ?: return@map null
                val chartsObj = obj.optJSONObject("chart")
                val charts = chartsObj?.keys()?.asSequence()?.map { chartKey ->
                    val chart = chartsObj.optJSONObject(chartKey) ?: JSONObject()
                    SpChart(
                        name = chartKey,
                        level = chart.optString("level"),
                        difficulty = chart.optString("difficulty"),
                        combo = chart.optString("combo").filter { it.isDigit() }.toIntOrNull() ?: 0,
                        charter = chart.optString("charter"),
                    )
                }?.toList().orEmpty()
                val title = obj.optString("song").ifBlank { key }
                SpSong(
                    id = "SP:$title",
                    name = obj.optString("uisong").ifBlank { title },
                    uiName = title,
                    composer = obj.optString("composer"),
                    illustrator = obj.optString("illustrator"),
                    chapter = obj.optString("chapter"),
                    bpm = obj.optString("bpm"),
                    length = obj.optString("length"),
                    note = obj.optString("spinfo"),
                    illustration = obj.optString("illustration"),
                    illustrationBig = obj.optString("illustration_big"),
                    charts = charts,
                )
            }.filterNotNull().toList()
        }.getOrDefault(emptyList())
        songs = parsed
        return parsed
    }
}
