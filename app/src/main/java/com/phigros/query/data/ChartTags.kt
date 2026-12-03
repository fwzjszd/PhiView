package com.phigros.query.data

import android.content.Context
import org.json.JSONObject
import kotlin.math.max

data class TagDimension(val id: Int, val name: String)

data class TagDefinition(
    val id: Int,
    val name: String,
    val parentIds: List<Int>,
)

/** Community tag votes of a single chart. */
data class ChartTags(
    val votes: Map<Int, Int>,
) {
    /** Only tags supported by at least 3 players take part in the analysis. */
    val maxVotes: Int = votes.values.filter { it >= MIN_TAG_VOTES }.maxOrNull() ?: 0

    val totalVotes: Int = votes.values.sum()

    companion object {
        const val MIN_TAG_VOTES = 3
        const val MIN_CHART_VOTES = 3
    }
}

/**
 * Bundled snapshot of phib19.top / kyou.net.cn chart tags.
 *
 * structure: dims + tag definitions + per song/difficulty vote counts,
 * keyed by the cloud-save song id (without the trailing `.0`).
 */
class TagDatabase(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var loaded = false

    private var dims: List<TagDimension> = emptyList()
    private var defs: Map<Int, TagDefinition> = emptyMap()
    private var songs: Map<String, Map<String, ChartTags>> = emptyMap()

    var updatedAt: String = ""
        private set

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        val root = appContext.resources
            .openRawResource(com.phigros.query.R.raw.chart_tags)
            .bufferedReader(Charsets.UTF_8)
            .use { JSONObject(it.readText()) }

        updatedAt = root.optString("updated")

        val dimArray = root.optJSONArray("dims")
        dims = buildList {
            for (i in 0 until (dimArray?.length() ?: 0)) {
                val item = dimArray?.optJSONObject(i) ?: continue
                add(TagDimension(item.optInt("id"), item.optString("name")))
            }
        }

        val tagObject = root.optJSONObject("tags")
        defs = buildMap {
            tagObject?.keys()?.forEach { key ->
                val item = tagObject.optJSONObject(key) ?: return@forEach
                val id = key.toIntOrNull() ?: return@forEach
                val parents = item.optJSONArray("p")
                val parentIds = buildList {
                    for (i in 0 until (parents?.length() ?: 0)) {
                        add(parents?.optInt(i) ?: continue)
                    }
                }
                put(id, TagDefinition(id, item.optString("n"), parentIds))
            }
        }

        val songObject = root.optJSONObject("songs")
        songs = buildMap {
            songObject?.keys()?.forEach { key ->
                val levels = songObject.optJSONObject(key) ?: return@forEach
                val perLevel = buildMap {
                    levels.keys().forEach { rank ->
                        val level = levels.optJSONObject(rank) ?: return@forEach
                        val votesObject = level.optJSONObject("t") ?: return@forEach
                        val votes = buildMap {
                            votesObject.keys().forEach { tagKey ->
                                val tagId = tagKey.toIntOrNull() ?: return@forEach
                                val count = votesObject.optInt(tagKey)
                                if (count > 0) put(tagId, count)
                            }
                        }
                        if (votes.isNotEmpty()) put(rank, ChartTags(votes))
                    }
                }
                if (perLevel.isNotEmpty()) put(key, perLevel)
            }
        }
        loaded = true
    }

    fun dimensions(): List<TagDimension> {
        ensureLoaded()
        return dims
    }

    fun definitions(): Map<Int, TagDefinition> {
        ensureLoaded()
        return defs
    }

    fun chart(songId: String, rank: String): ChartTags? {
        ensureLoaded()
        val base = if (songId.endsWith(".0")) songId.dropLast(2) else songId
        val levels = songs[base] ?: songs[songId] ?: return null
        return levels[rank.lowercase()]
    }

    /** All charts that carry at least [ChartTags.MIN_TAG_VOTES] votes for [tagId]. */
    fun taggedCharts(tagId: Int): List<TaggedChart> {
        ensureLoaded()
        val result = ArrayList<TaggedChart>()
        for ((songId, levels) in songs) {
            for ((rank, tags) in levels) {
                val votes = tags.votes[tagId] ?: continue
                if (votes >= ChartTags.MIN_TAG_VOTES) {
                    result += TaggedChart(songId, rank, votes)
                }
            }
        }
        return result
    }
}

data class TagScore(
    val id: Int,
    val name: String,
    val value: Double,
    val chartCount: Int,
    val dimensionIds: List<Int>,
    val estimatedConstant: Double = 0.0,
)

data class DimensionScore(
    val id: Int,
    val name: String,
    val value: Double?,
    val tagCount: Int,
    val estimated: Boolean = false,
)

data class ChartAnalysis(
    val dimensions: List<DimensionScore>,
    val tags: List<TagScore>,
    val sampleCount: Int,
    val updatedAt: String,
) {
    val strongTags: List<TagScore> get() = tags.sortedByDescending { it.value }.take(3)
    val weakTags: List<TagScore> get() = tags.sortedBy { it.value }.take(3)
}

/**
 * Local implementation of the tag profile used by phi-plugin / PhiHub.
 *
 * - chart coefficient = tag votes / the chart's highest tag votes
 * - contribution = single-chart RKS * coefficient
 * - estimated constant = chart constant * coefficient
 * - a tag is valid with at least 3 charts and max estimated constant >= player RKS - 0.5
 * - dimension = weighted average of its valid tags, weight = chart count
 *   (halved when the tag is the chart's top tag on fewer than 3 charts)
 */
object ChartAnalyzer {

    private class ChartPoint(
        val record: ScoreRecord,
        val tags: ChartTags,
    )

    fun analyze(records: List<ScoreRecord>, playerRks: Double, db: TagDatabase): ChartAnalysis? {
        val dims = db.dimensions()
        val defs = db.definitions()
        if (dims.isEmpty() || defs.isEmpty()) return null

        val charts = records.mapNotNull { record ->
            if (record.difficulty <= 0.0) return@mapNotNull null
            val tags = db.chart(record.songId, record.rank) ?: return@mapNotNull null
            if (tags.maxVotes <= 0 || tags.totalVotes < ChartTags.MIN_CHART_VOTES) {
                return@mapNotNull null
            }
            ChartPoint(record, tags)
        }
        if (charts.size < 3) return null

        val allScores = ArrayList<TagScore>(defs.size)
        defs.values.forEach { def ->
            val participating = charts.filter {
                (it.tags.votes[def.id] ?: 0) >= ChartTags.MIN_TAG_VOTES
            }
            if (participating.isEmpty()) return@forEach

            var value = 0.0
            var maxEstimatedConstant = 0.0
            var topCount = 0
            participating.forEach { point ->
                val votes = point.tags.votes[def.id] ?: return@forEach
                val coefficient = votes.toDouble() / point.tags.maxVotes
                value = max(value, point.record.effectiveRks * coefficient)
                maxEstimatedConstant =
                    max(maxEstimatedConstant, point.record.difficulty * coefficient)
                if (votes >= point.tags.maxVotes) topCount++
            }

            val dimensionIds = def.parentIds.filter { parent -> dims.any { it.id == parent } }
            allScores += TagScore(
                id = def.id,
                name = def.name,
                value = value,
                chartCount = participating.size,
                dimensionIds = dimensionIds,
                estimatedConstant = maxEstimatedConstant,
            )
        }
        if (allScores.isEmpty()) return null

        // Official gate: at least 3 charts and the best estimated constant close to the player.
        val scores = allScores.filter {
            it.chartCount >= 3 && it.estimatedConstant >= playerRks - 0.5
        }

        val dimensionScores = dims.map { dim ->
            val strictMembers = scores.filter { it.dimensionIds.contains(dim.id) }
            if (strictMembers.isNotEmpty()) {
                var weighted = 0.0
                var weightSum = 0.0
                strictMembers.forEach { tag ->
                    val weight = tag.chartCount *
                        if (tagIsTopOnEnoughCharts(charts, tag.id)) 1.0 else 0.5
                    weighted += tag.value * weight
                    weightSum += weight
                }
                DimensionScore(
                    id = dim.id,
                    name = dim.name,
                    value = if (weightSum > 0.0) weighted / weightSum else null,
                    tagCount = strictMembers.size,
                )
            } else {
                // Sparse dimensions (typically 多指) may have no officially valid tag.
                // Estimate from the player's own charts that carry this dimension's tags.
                var weighted = 0.0
                var weightSum = 0.0
                var chartCount = 0
                charts.forEach { point ->
                    val dimVotes = point.tags.votes.entries.sumOf { (tagId, votes) ->
                        if (defs[tagId]?.parentIds?.contains(dim.id) == true) votes else 0
                    }
                    if (dimVotes >= ChartTags.MIN_TAG_VOTES) {
                        weighted += point.record.effectiveRks * dimVotes
                        weightSum += dimVotes
                        chartCount++
                    }
                }
                DimensionScore(
                    id = dim.id,
                    name = dim.name,
                    value = if (weightSum > 0.0) weighted / weightSum else null,
                    tagCount = chartCount,
                    estimated = true,
                )
            }
        }

        return ChartAnalysis(
            dimensions = dimensionScores,
            tags = scores.ifEmpty { allScores },
            sampleCount = charts.size,
            updatedAt = db.updatedAt,
        )
    }

    private fun tagIsTopOnEnoughCharts(charts: List<ChartPoint>, tagId: Int): Boolean {
        var topCount = 0
        charts.forEach { point ->
            val votes = point.tags.votes[tagId] ?: return@forEach
            if (votes >= ChartTags.MIN_TAG_VOTES && votes >= point.tags.maxVotes) topCount++
        }
        return topCount >= 3
    }
}

/** A single chart that carries a tag, used to build practice recommendations. */
data class TaggedChart(
    val songId: String,
    val rank: String,
    val votes: Int,
)

data class RecommendedChart(
    val songId: String,
    val songName: String,
    val rank: String,
    val difficulty: Double,
    val tagVotes: Int,
    /** Null when the chart has never been played. */
    val bestScore: Int? = null,
)

data class TagRecommendation(
    val tagId: Int,
    val tagName: String,
    val tagValue: Double,
    val charts: List<RecommendedChart>,
)

/**
 * Picks charts that emphasize the player's weakest tags. Played status is not a
 * requirement: any chart in the song database that matches the tag and fits the
 * difficulty window is eligible. Only charts already PHI / >= 980k are skipped.
 */
object TagRecommender {

    fun recommend(
        analysis: ChartAnalysis?,
        records: List<ScoreRecord>,
        tags: TagDatabase,
        songs: SongDatabase,
        playerRks: Double,
    ): List<TagRecommendation> {
        if (analysis == null) return emptyList()
        val played = HashMap<String, ScoreRecord>()
        records.forEach { record ->
            val base = if (record.songId.endsWith(".0")) record.songId.dropLast(2) else record.songId
            played["$base|${record.rank.uppercase()}"] = record
        }
        val target = if (playerRks > 0.0) playerRks else 13.0

        fun candidates(tagId: Int, windowDown: Double, windowUp: Double): List<RecommendedChart> =
            tags.taggedCharts(tagId).mapNotNull { tagged ->
                val info = songs.find(tagged.songId) ?: return@mapNotNull null
                val difficulty = info.difficulties[tagged.rank.uppercase()] ?: return@mapNotNull null
                if (difficulty < target - windowDown || difficulty > target + windowUp) {
                    return@mapNotNull null
                }
                val record = played["${tagged.songId}|${tagged.rank.uppercase()}"]
                if (record != null && (record.isPhi || record.score >= 980_000)) {
                    return@mapNotNull null
                }
                RecommendedChart(
                    songId = tagged.songId,
                    songName = info.name,
                    rank = tagged.rank.uppercase(),
                    difficulty = difficulty,
                    tagVotes = tagged.votes,
                    bestScore = record?.score,
                )
            }.sortedWith(
                compareByDescending<RecommendedChart> { it.tagVotes }
                    .thenBy { kotlin.math.abs(it.difficulty - target) },
            ).take(3)

        return analysis.weakTags.take(3).mapNotNull { tag ->
            // Widen the window when the player's RKS band has too few tagged charts.
            val charts = candidates(tag.id, 2.0, 1.5).ifEmpty { candidates(tag.id, 3.0, 2.5) }
            if (charts.isEmpty()) {
                null
            } else {
                TagRecommendation(
                    tagId = tag.id,
                    tagName = tag.name,
                    tagValue = tag.value,
                    charts = charts,
                )
            }
        }
    }
}
