package com.phigros.query.data

import java.util.Locale

enum class AdviceTone { POSITIVE, INFO, WARNING }

data class ScoreAdvice(
    val title: String,
    val detail: String,
    val tone: AdviceTone = AdviceTone.INFO,
)

data class DifficultyBucket(
    val label: String,
    val count: Int,
)

data class PushCandidate(
    val songName: String,
    val rank: String,
    val difficulty: Double,
    val score: Int,
    val effectiveRks: Double,
    val potentialGain: Double,
)

data class GradeInfo(
    val grade: String,
    val label: String,
    val progress: Float,
    val nextTarget: String,
)

data class ScoreAnalysisReport(
    val grade: GradeInfo,
    val averageAccuracy: Double,
    val fcRate: Double,
    val maxDifficulty: Double,
    val buckets: List<DifficultyBucket>,
    val advices: List<ScoreAdvice>,
    val pushCandidates: List<PushCandidate>,
)

/** Local, rule based score analysis derived from the parsed save. */
object ScoreAnalyzer {

    private data class Tier(val grade: String, val label: String, val threshold: Double)

    private val tiers = listOf(
        Tier("S", "顶尖", 16.0),
        Tier("A", "优秀", 15.0),
        Tier("B", "进阶", 13.5),
        Tier("C", "成长", 12.0),
        Tier("D", "起步", 0.0),
    )

    fun analyze(result: QueryResult): ScoreAnalysisReport {
        val charts = result.best.ifEmpty { result.b30Slots }
        val averageAccuracy = if (charts.isEmpty()) 0.0 else charts.sumOf { it.accuracy } / charts.size
        val played = result.playedCount.coerceAtLeast(charts.size)
        val fcRate = if (played == 0) 0.0 else result.fullComboCount.toDouble() / played
        val phiRate = if (played == 0) 0.0 else result.phiCount.toDouble() / played
        val maxDifficulty = charts.maxOfOrNull { it.difficulty } ?: 0.0
        val highDifficultyCount = charts.count { it.difficulty >= 15.0 }
        val rks = result.rankingScore
        val weakestTag = result.analysis?.weakTags?.firstOrNull()

        val pushCandidates = charts
            .filter { it.difficulty > 0.0 && it.accuracy < 100.0 }
            .map {
                PushCandidate(
                    songName = it.songName,
                    rank = it.rank,
                    difficulty = it.difficulty,
                    score = it.score,
                    effectiveRks = it.effectiveRks,
                    potentialGain = it.difficulty - it.effectiveRks,
                )
            }
            .filter { it.potentialGain >= 0.02 }
            .sortedByDescending { it.potentialGain }
            .take(3)

        val advices = buildList {
            when {
                averageAccuracy >= 99.0 -> add(
                    ScoreAdvice(
                        "保持准度",
                        "B30 平均准确率 ${fmt2(averageAccuracy)}%，已接近满分。继续用高 ACC 稳住现有谱面，RKS 会随单谱上限自然抬升。",
                        AdviceTone.POSITIVE,
                    ),
                )
                averageAccuracy >= 98.0 -> add(
                    ScoreAdvice(
                        "准度优先",
                        "B30 平均准确率 ${fmt2(averageAccuracy)}%，把熟悉的谱面从 98% 推到 99% 通常比开新谱更划算。",
                        AdviceTone.INFO,
                    ),
                )
                averageAccuracy > 0.0 -> add(
                    ScoreAdvice(
                        "先提准度",
                        "B30 平均准确率仅 ${fmt2(averageAccuracy)}%，建议在 14–15 级谱面练习稳定读谱，减少 Miss 和 Bad。",
                        AdviceTone.WARNING,
                    ),
                )
            }
            if (highDifficultyCount < 3) {
                add(
                    ScoreAdvice(
                        "拓宽高难",
                        "B30 里 15 级以上的谱面只有 $highDifficultyCount 张。稳定通过 15 级谱面，可以直接抬高你的分数上限。",
                        AdviceTone.INFO,
                    ),
                )
            }
            if (played > 0 && phiRate < 0.05) {
                add(
                    ScoreAdvice(
                        "积累 PHI",
                        "PHI 谱面占比 ${percent(phiRate)}，优先把熟练的低难谱面打到 1,000,000，收歌是最稳的 RKS 来源。",
                        AdviceTone.INFO,
                    ),
                )
            }
            weakestTag?.let { tag ->
                add(
                    ScoreAdvice(
                        "补齐短板",
                        "「${tag.name}」词条偏弱（${fmt2(tag.value)}，样本 ${tag.chartCount} 张），可在下方的补齐短板推荐里挑选对应谱面专项练习。",
                        AdviceTone.WARNING,
                    ),
                )
            }
            pushCandidates.firstOrNull()?.let { candidate ->
                add(
                    ScoreAdvice(
                        "瞄准 ${candidate.songName}",
                        "这张 ${candidate.rank} 谱面还有约 ${fmt2(candidate.potentialGain)} 的单谱 RKS 空间，优先刷高准确率。",
                        AdviceTone.INFO,
                    ),
                )
            }
            if (rks >= 15.5) {
                add(
                    ScoreAdvice(
                        "冲击更高",
                        "当前 RKS ${fmt2(rks)}，保持每周推进 1–2 张 16 级谱面，注意不要为了难度牺牲准度。",
                        AdviceTone.POSITIVE,
                    ),
                )
            }
        }

        return ScoreAnalysisReport(
            grade = gradeOf(rks),
            averageAccuracy = averageAccuracy,
            fcRate = fcRate,
            maxDifficulty = maxDifficulty,
            buckets = bucketsOf(charts),
            advices = advices,
            pushCandidates = pushCandidates,
        )
    }

    private fun gradeOf(rks: Double): GradeInfo {
        val index = tiers.indexOfFirst { rks >= it.threshold }.coerceAtLeast(0)
        val tier = tiers[index]
        val next = tiers.getOrNull(index - 1)
        val progress = if (next == null) {
            1f
        } else {
            val span = next.threshold - tier.threshold
            ((rks - tier.threshold) / span).coerceIn(0.0, 1.0).toFloat()
        }
        return GradeInfo(
            grade = tier.grade,
            label = tier.label,
            progress = progress,
            nextTarget = next?.let { "距离 ${it.grade} 档还需 ${fmt2(it.threshold - rks)} RKS" }
                ?: "已达到最高档",
        )
    }

    private fun bucketsOf(charts: List<ScoreRecord>): List<DifficultyBucket> {
        val ranges = listOf(
            "<12" to (0.0 to 12.0),
            "12–13" to (12.0 to 13.0),
            "13–14" to (13.0 to 14.0),
            "14–15" to (14.0 to 15.0),
            "15–16" to (15.0 to 16.0),
            "16+" to (16.0 to Double.MAX_VALUE),
        )
        return ranges.map { (label, range) ->
            DifficultyBucket(
                label = label,
                count = charts.count { it.difficulty > 0.0 && it.difficulty >= range.first && it.difficulty < range.second },
            )
        }
    }

    private fun fmt2(value: Double) = String.format(Locale.US, "%.2f", value)

    private fun percent(fraction: Double) = String.format(Locale.US, "%.1f%%", fraction * 100.0)
}
