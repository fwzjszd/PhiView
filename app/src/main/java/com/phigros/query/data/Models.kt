package com.phigros.query.data

/** One chart result stored in the Phigros cloud save. */
data class LevelScore(
    val score: Int,
    val accuracy: Double,
    val fullCombo: Boolean,
)

/** Decoded contents of the `gameProgress` entry, refreshed with every cloud save. */
data class GameProgress(
    val challengeModeRank: Int = 0,
    val money: List<Int> = List(5) { 0 },
)

/** Decoded contents of the `summary` field of a cloud save. */
data class SaveSummary(
    val saveVersion: Int = 0,
    val challengeModeRank: Int = 0,
    val rankingScore: Double = 0.0,
    val gameVersion: Int = 0,
    val avatar: String? = null,
    val updatedAt: String = "",
)

data class SongInfo(
    val id: String,
    val name: String,
    val composer: String,
    val difficulties: Map<String, Double>,
)

/** A single played chart, enriched with song metadata and its effective RKS. */
data class ScoreRecord(
    val songId: String,
    val songName: String,
    val composer: String,
    val rank: String,
    val difficulty: Double,
    val score: Int,
    val accuracy: Double,
    val effectiveRks: Double,
    val fullCombo: Boolean,
) {
    val isPhi: Boolean get() = score >= 1_000_000
}

data class DifficultyStat(
    val rank: String,
    val clearCount: Int,
    val fullComboCount: Int,
    val phiCount: Int,
)

/** One historical cloud save used to draw the RKS growth curve. */
data class RksPoint(
    val timestamp: Long,
    val rks: Double,
)

data class QueryResult(
    val playerName: String,
    val avatar: String,
    val rankingScore: Double,
    val computedRks: Double,
    val challengeModeRank: Int,
    val updatedAt: String,
    val best: List<ScoreRecord>,
    /** P1-P3 + B1-B27, exactly the 30 slots used by the official RKS formula. */
    val b30Slots: List<ScoreRecord>,
    val phiSlotCount: Int,
    val b30Extra: List<ScoreRecord>,
    val best30Average: Double,
    val b30Average: Double,
    val playedCount: Int,
    val phiCount: Int,
    val fullComboCount: Int,
    val statsByDifficulty: List<DifficultyStat>,
    val money: List<Int>,
    val analysis: ChartAnalysis? = null,
    val recommendations: List<TagRecommendation> = emptyList(),
    val rksHistory: List<RksPoint> = emptyList(),
    /** Every played chart, used by the song search page. */
    val allRecords: List<ScoreRecord> = emptyList(),
)
