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

data class AccBand(
    val name: String,
    val range: String,
    val count: Int,
)

/** ACC based pacing diagnosis for the 30 B30 slots. */
data class B30Diagnosis(
    val pushableCount: Int,
    val collectibleCount: Int,
    val overreachCount: Int,
    val bands: List<AccBand>,
    val verdictTitle: String,
    val verdictDetail: String,
    val tone: AdviceTone,
    val tips: List<String>,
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
    val diagnosis: B30Diagnosis,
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
            // Below 98.5% is out of reach, so those charts never become push targets.
            .filter { it.difficulty > 0.0 && it.accuracy >= 98.5 && it.accuracy < 100.0 }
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
            diagnosis = diagnose(charts, averageAccuracy, result.allRecords),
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

    /**
     * ACC based pacing rules:
     * <98.5% is out of reach, 98.5–99.5% builds stamina, 99.5–99.85% refines accuracy,
     * and >=99.85% is ready to be collected as PHI.
     */
    private fun diagnose(
        charts: List<ScoreRecord>,
        averageAccuracy: Double,
        allRecords: List<ScoreRecord>,
    ): B30Diagnosis {
        if (charts.isEmpty()) {
            return B30Diagnosis(
                pushableCount = 0,
                collectibleCount = 0,
                overreachCount = 0,
                bands = emptyList(),
                verdictTitle = "数据不足",
                verdictDetail = "还没有可用于分析的 Best 30 谱面。",
                tone = AdviceTone.INFO,
                tips = emptyList(),
            )
        }
        val overreach = charts.count { !it.isPhi && it.accuracy < 98.5 }
        val practice = charts.count { !it.isPhi && it.accuracy >= 98.5 && it.accuracy < 99.5 }
        val refine = charts.count { !it.isPhi && it.accuracy >= 99.5 && it.accuracy < 99.7 }
        val nearPhi = charts.count { !it.isPhi && it.accuracy >= 99.7 && it.accuracy < 99.85 }
        val collectible = charts.count { !it.isPhi && it.accuracy >= 99.85 }
        val phi = charts.count { it.isPhi }
        // Everything at or above 99.85%, PHI included, forms the collectible band.
        val collectibleTotal = collectible + phi
        val pushable = practice + refine + nearPhi
        val share = overreach.toDouble() / charts.size
        val scored = charts.filter { it.difficulty > 0.0 }
        val avgDifficulty = if (scored.isEmpty()) 0.0 else scored.sumOf { it.difficulty } / scored.size
        val playerMax = allRecords.maxOfOrNull { it.difficulty } ?: avgDifficulty

        val title: String
        val detail: String
        val tone: AdviceTone
        when {
            overreach >= 5 && (overreach > pushable || share >= 0.25) -> {
                title = "越级偏多，先稳住准度"
                detail = "B30 中有 $overreach 张低于 98.5%（${percent(share)}），尚未进入能力范围；" +
                    "可推分 $pushable 张、可收歌 $collectibleTotal 张。建议先降 0.3–0.6 定数，把 ACC 稳定到 99% 以上。"
                tone = AdviceTone.WARNING
            }
            collectible >= 3 && collectible >= pushable -> {
                title = "进入收歌期"
                detail = if (phi > 0) {
                    "可收歌 $collectibleTotal 张，其中还有 $collectible 张未 PHI；" +
                        "优先收掉它们，比继续开高难更划算。"
                } else {
                    "可收歌 $collectibleTotal 张，优先收掉并填入 PHI，比继续开高难更划算。"
                }
                tone = AdviceTone.POSITIVE
            }
            pushable >= collectibleTotal && collectibleTotal >= overreach && share <= 0.15 -> {
                title = "分布健康"
                detail = "可推分 $pushable 张 > 可收歌 $collectibleTotal 张 > 越级 $overreach 张，符合健康分布。" +
                    "保持现有难度，逐张把 99% 推向 99.5%。"
                tone = AdviceTone.POSITIVE
            }
            else -> {
                title = "稳步推分"
                detail = "可推分 $pushable 张、可收歌 $collectibleTotal 张、越级 $overreach 张。" +
                    "继续在能力范围内推准度，少量引入略高定数的新曲。"
                tone = AdviceTone.INFO
            }
        }

        val tips = buildList {
            if (practice >= 5) {
                add("98.5–99.5% 有 $practice 张，适合作为底力练习，暂时不要继续加难度。")
            }
            if (overreach >= 5) {
                add("越级曲 $overreach 张，继续硬推收益很低；先回到低 0.3–0.6 定数巩固读谱。")
            }
            if (collectible > 0) {
                add("可收歌 $collectibleTotal 张中还有 $collectible 张未 PHI，优先收掉。")
            }
            if (phi > 0) {
                add("B30 中已有 $phi 张 PHI，注意保分，不必反复重打。")
            }
            if (averageAccuracy >= 99.2 && overreach <= 3 && avgDifficulty > 0 && avgDifficulty <= playerMax - 0.4) {
                add(
                    "可以适当提升难度：B30 平均定数 ${fmt2(avgDifficulty)}，已打过最高 ${fmt2(playerMax)} 级，" +
                        "准度稳定，建议向上尝试 0.3–0.5。",
                )
            }
            if (averageAccuracy > 0.0 && averageAccuracy < 98.5) {
                add("整体平均 ACC ${fmt2(averageAccuracy)}%，仍低于越级线，暂不建议提升难度。")
            }
        }

        return B30Diagnosis(
            pushableCount = pushable,
            collectibleCount = collectibleTotal,
            overreachCount = overreach,
            bands = listOf(
                AccBand("越级", "<98.5%", overreach),
                AccBand("练底力", "98.5–99.5%", practice),
                AccBand("推准度", "99.5–99.7%", refine),
                AccBand("冲收歌", "99.7–99.85%", nearPhi),
                AccBand("可收歌", "≥99.85%", collectibleTotal),
            ),
            verdictTitle = title,
            verdictDetail = detail,
            tone = tone,
            tips = tips,
        )
    }

    private fun fmt2(value: Double) = String.format(Locale.US, "%.2f", value)

    private fun percent(fraction: Double) = String.format(Locale.US, "%.1f%%", fraction * 100.0)
}
