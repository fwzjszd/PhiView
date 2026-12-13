package com.phigros.query.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.AppViewModel
import com.phigros.query.data.AdviceTone
import com.phigros.query.data.QueryResult
import com.phigros.query.data.ScoreAdvice
import com.phigros.query.data.ScoreAnalysisReport
import com.phigros.query.data.ScoreAnalyzer
import com.phigros.query.data.TagRecommendation
import com.phigros.query.data.TagScore
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** "分析" tab: local rule based score report with tag level strengths and practice picks. */
@Composable
fun AnalysisScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val result = viewModel.result
    val report = remember(result) { result?.let { ScoreAnalyzer.analyze(it) } }
    val transparentTopBar = liquidGlass || hasBackground

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = "分析",
                color = if (transparentTopBar) Color.Transparent else MiuixTheme.colorScheme.surface,
                scrollBehavior = scrollBehavior,
            )
        },
        containerColor = if (transparentTopBar) Color.Transparent else MiuixTheme.colorScheme.surface,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .padding(padding),
            contentPadding = PaddingValues(
                start = ScreenHorizontalPadding,
                end = ScreenHorizontalPadding,
                top = 16.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (result == null || report == null) {
                item { EmptyAnalysisCard(liquidGlass, hasBackground, backdrop) }
            } else {
                item { SummaryCard(result, report, liquidGlass, hasBackground, backdrop) }
                item { DifficultyCard(report, liquidGlass, hasBackground, backdrop) }
                item { AccuracyScatterCard(result, report, liquidGlass, hasBackground, backdrop) }
                item { B30DiagnosisCard(report, liquidGlass, hasBackground, backdrop) }
                item { TagStrengthCard(result, liquidGlass, hasBackground, backdrop) }
                item { RecommendationCard(result, liquidGlass, hasBackground, backdrop) }
                item { AdviceCard(report, liquidGlass, hasBackground, backdrop) }
                item { PushCandidateCard(report, liquidGlass, hasBackground, backdrop) }
            }
            item { AnalysisDisclaimer() }
        }
    }
}

@Composable
private fun AnalysisDisclaimer() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "数据来源：TapTap 云存档中的官方 Best 30，经本地规则计算。",
            fontSize = 10.sp,
            lineHeight = 15.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "分析结果与推荐仅供参考，不代表官方评价，请以游戏内显示为准。",
            fontSize = 10.sp,
            lineHeight = 15.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "非官方工具，与 Pigeon Games 无隶属关系。",
            fontSize = 10.sp,
            lineHeight = 15.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EmptyAnalysisCard(glass: Boolean, hasBackground: Boolean, backdrop: Backdrop) {
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateAccent,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Insights, null, tint = StateAccent, modifier = Modifier.padding(end = 10.dp))
                Text("成绩分析", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "回到首页完成一次查分，这里会根据你的 Best 30 生成成绩分析与提升建议。",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun SummaryCard(
    result: QueryResult,
    report: ScoreAnalysisReport,
    glass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateAccent,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(StateAccent, StatePurple))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(report.grade.grade, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("综合评价", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                    Text(
                        "${report.grade.label} · 本地规则分析",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("RKS", fontSize = 9.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Text(
                        formatRks(result.rankingScore),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = StateAccent,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(report.grade.nextTarget, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(report.grade.progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(Brush.horizontalGradient(listOf(StateAccent, StatePurple))),
                )
            }
            Spacer(Modifier.height(12.dp))
            ThinDivider()
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Metric("B30 均分", formatRks(result.best30Average))
                Metric("平均准度", formatPercent(report.averageAccuracy))
                Metric("FC 率", formatPercent(report.fcRate * 100.0))
                Metric("最高难度", formatDifficulty(report.maxDifficulty))
            }
        }
    }
}

@Composable
private fun RowScope.Metric(label: String, value: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun DifficultyCard(
    report: ScoreAnalysisReport,
    glass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val total = report.buckets.sumOf { it.count }
    val maxCount = report.buckets.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StatePurple,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle("难度分布", "B30 共 $total 张")
            Spacer(Modifier.height(8.dp))
            if (total == 0) {
                Hint("暂无有效难度数据。")
            } else {
                report.buckets.forEach { bucket ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            bucket.label,
                            Modifier.width(44.dp),
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                        ) {
                            if (bucket.count > 0) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(bucket.count.toFloat() / maxCount)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Brush.horizontalGradient(listOf(StatePurple, StateAccent))),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${bucket.count}",
                            Modifier.width(18.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagStrengthCard(
    result: QueryResult,
    glass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val analysis = result.analysis
    val allStrong = analysis?.strongTags.orEmpty()
    val strong = allStrong.filter { it.value >= result.rankingScore }.ifEmpty { allStrong.take(2) }
    val weak = analysis?.weakTags.orEmpty()
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateCyan,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle("词条强弱", "高于 RKS 为擅长")
            Spacer(Modifier.height(8.dp))
            if (analysis == null || (strong.isEmpty() && weak.isEmpty())) {
                Hint("当前带标签的谱面样本不足，暂时无法整理长短项。")
            } else {
                Text("擅长词条", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = StateCyan)
                Spacer(Modifier.height(3.dp))
                if (strong.isEmpty()) {
                    Hint("暂无高于当前 RKS 的词条。")
                } else {
                    strong.forEach { TagRow(it, StateCyan) }
                }
                Spacer(Modifier.height(8.dp))
                Text("薄弱词条", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = StateWarning)
                Spacer(Modifier.height(3.dp))
                weak.forEach { TagRow(it, StateWarning) }
                Spacer(Modifier.height(8.dp))
                Text(
                    "词条值 = 该标签下最能体现你实力的单谱 RKS；样本数 ≥ 3 才计入。",
                    fontSize = 9.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun TagRow(tag: TagScore, color: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            tag.name,
            Modifier.weight(1f),
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(formatRks(tag.value), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
        Text(
            " · ${tag.chartCount} 张",
            fontSize = 10.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun RecommendationCard(
    result: QueryResult,
    glass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateWarning,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle("补齐短板推荐", "来自薄弱词条")
            Spacer(Modifier.height(6.dp))
            if (result.recommendations.isEmpty()) {
                Hint("暂无可推荐的谱面（可能标签样本不足或曲库缺少对应难度）。")
            } else {
                result.recommendations.forEachIndexed { index, recommendation ->
                    if (index > 0) {
                        Spacer(Modifier.height(10.dp))
                        ThinDivider()
                        Spacer(Modifier.height(10.dp))
                    }
                    RecommendationSection(recommendation)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "推荐按“标签投票数 + 难度接近当前 RKS”排序，不要求已打过；仅排除已 PHI 或 ≥ 980,000 的谱面。",
                    fontSize = 9.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun RecommendationSection(recommendation: TagRecommendation) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(StateWarning))
        Spacer(Modifier.width(8.dp))
        Text(recommendation.tagName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
        Text("  ${formatRks(recommendation.tagValue)}", fontSize = 11.sp, color = StateWarning)
    }
    Spacer(Modifier.height(6.dp))
    recommendation.charts.forEach { chart ->
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RankBadge(chart.rank)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    chart.songName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val played = chart.bestScore?.let { "已打 ${formatScore(it)}" } ?: "未打"
                Text(
                    "${formatDifficulty(chart.difficulty)} 级 · ${chart.tagVotes} 票 · $played",
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun AdviceCard(report: ScoreAnalysisReport, glass: Boolean, hasBackground: Boolean, backdrop: Backdrop) {
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateAccent,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle("提升建议")
            Spacer(Modifier.height(8.dp))
            if (report.advices.isEmpty()) {
                Hint("当前数据还不足以生成建议，再多打几张谱面吧。")
            } else {
                report.advices.forEachIndexed { index, advice ->
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    AdviceLine(advice)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "建议由本地规则根据 Best 30 生成，仅供参考。",
                fontSize = 9.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun AdviceLine(advice: ScoreAdvice) {
    val color = when (advice.tone) {
        AdviceTone.POSITIVE -> StateCyan
        AdviceTone.INFO -> StateAccent
        AdviceTone.WARNING -> StateWarning
    }
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            Icons.Rounded.Lightbulb,
            null,
            tint = color,
            modifier = Modifier.padding(top = 1.dp).size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(advice.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
            Spacer(Modifier.height(2.dp))
            Text(advice.detail, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun PushCandidateCard(report: ScoreAnalysisReport, glass: Boolean, hasBackground: Boolean, backdrop: Backdrop) {
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateWarning,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle("推分候选", "单谱 RKS 空间")
            Spacer(Modifier.height(6.dp))
            if (report.pushCandidates.isEmpty()) {
                Hint("暂无可推分的谱面：先把越级曲的准度提到 98.5% 以上，再考虑推分。")
            } else {
                report.pushCandidates.forEachIndexed { index, candidate ->
                    if (index > 0) {
                        Spacer(Modifier.height(8.dp))
                        ThinDivider()
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RankBadge(candidate.rank)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                candidate.songName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${formatDifficulty(candidate.difficulty)} 级 · ${formatScore(candidate.score)}",
                                fontSize = 10.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "+${formatRks(candidate.potentialGain)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StateCyan,
                            )
                            Text("潜在 RKS", fontSize = 9.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun B30DiagnosisCard(
    report: ScoreAnalysisReport,
    glass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val diagnosis = report.diagnosis
    val toneColor = when (diagnosis.tone) {
        AdviceTone.POSITIVE -> StateCyan
        AdviceTone.INFO -> StateAccent
        AdviceTone.WARNING -> StateWarning
    }
    val bandColors = listOf(DiagnosisRed, DiagnosisGold, DiagnosisGreen, StateCyan, StatePurple)
    val maxCount = diagnosis.bands.maxOfOrNull { it.count } ?: 0
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = toneColor,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle("推分节奏", "B30 ACC 分布")
            Spacer(Modifier.height(8.dp))
            Text(
                diagnosis.verdictTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = toneColor,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                diagnosis.verdictDetail,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(12.dp))
            ThinDivider()
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiagnosisCount("可推分", diagnosis.pushableCount, StateAccent, Modifier.weight(1f))
                DiagnosisCount("可收歌", diagnosis.collectibleCount, DiagnosisGold, Modifier.weight(1f))
                DiagnosisCount("越级", diagnosis.overreachCount, DiagnosisRed, Modifier.weight(1f))
            }
            if (diagnosis.bands.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "ACC 分布",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(8.dp))
                diagnosis.bands.forEachIndexed { index, band ->
                    if (index > 0) Spacer(Modifier.height(9.dp))
                    val color = bandColors.getOrElse(index) { StateAccent }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(color),
                        )
                        Spacer(Modifier.width(7.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    band.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    band.range,
                                    fontSize = 10.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
                            ) {
                                val fraction = if (maxCount <= 0) 0f else band.count.toFloat() / maxCount
                                Box(
                                    Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(color),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            band.count.toString(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (band.count == 0) MiuixTheme.colorScheme.onSurfaceVariantSummary else color,
                        )
                    }
                }
            }
            if (diagnosis.tips.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                ThinDivider()
                Spacer(Modifier.height(10.dp))
                diagnosis.tips.forEachIndexed { index, tip ->
                    if (index > 0) Spacer(Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Rounded.Lightbulb,
                            null,
                            tint = StateAccent,
                            modifier = Modifier.padding(top = 2.dp).size(14.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            tip,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "规则：ACC < 98.5% 为越级；98.5–99.85% 逐步推准度；≥99.85% 优先收歌。",
                fontSize = 9.sp,
                lineHeight = 14.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun DiagnosisCount(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.1f))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(count.toString(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = color)
        Spacer(Modifier.height(1.dp))
        Text(label, fontSize = 10.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

private val DiagnosisRed = Color(0xFFE8556D)
private val DiagnosisGold = Color(0xFFE6C56C)
private val DiagnosisGreen = Color(0xFF4CC38A)

@Composable
private fun SectionTitle(title: String, trailing: String? = null) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            Text(trailing, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
}

private fun formatPercent(value: Double): String = String.format(Locale.US, "%.2f%%", value)
