package com.phigros.query.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.Backdrop
import com.phigros.query.AppViewModel
import com.phigros.query.data.ScoreRecord
import com.phigros.query.data.SaveParser
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/** Simulated RKS after changing one chart's score. */
private data class SimResult(
    val rks: Double,
    val record: ScoreRecord,
    val inB30: Boolean,
    val pushedOut: ScoreRecord?,
)

private val B30_ORDER = compareByDescending<ScoreRecord> { it.effectiveRks }
    .thenByDescending { it.score }

private fun chartKey(record: ScoreRecord): String = "${record.songId}@${record.rank}"

/** Score -> accuracy estimate, keeping the chart's current combo ratio. */
private fun accuracyFor(record: ScoreRecord, score: Int): Double {
    if (score >= 1_000_000) return 100.0
    val comboRatio = ((record.score - 9_000.0 * record.accuracy) / 100_000.0).coerceIn(0.0, 1.0)
    return ((score - 100_000.0 * comboRatio) / 9_000.0).coerceIn(0.0, 100.0)
}

private fun simulate(
    allRecords: List<ScoreRecord>,
    target: ScoreRecord,
    newScore: Int,
    newAccuracy: Double,
): SimResult {
    val original = allRecords.filter { it.rank != "LEGACY" }
    val updated = original.map {
        if (chartKey(it) == chartKey(target)) {
            it.copy(
                score = newScore,
                accuracy = newAccuracy,
                effectiveRks = SaveParser.effectiveRks(newAccuracy, it.difficulty),
            )
        } else {
            it
        }
    }
    val oldTop27 = original.sortedWith(B30_ORDER).take(27)
    val ranked = updated.sortedWith(B30_ORDER)
    val top27 = ranked.take(27)
    val phiRecords = ranked.filter { it.isPhi }.take(3)
    val topKeys = top27.map(::chartKey).toSet()
    val pushedOut = oldTop27.firstOrNull { chartKey(it) !in topKeys }
    val total = top27.sumOf { it.effectiveRks } + phiRecords.sumOf { it.effectiveRks }
    val inB30 = chartKey(target) in topKeys || phiRecords.any { chartKey(it) == chartKey(target) }
    return SimResult(
        rks = total / 30.0,
        record = updated.first { chartKey(it) == chartKey(target) },
        inB30 = inB30,
        pushedOut = pushedOut,
    )
}

/** "推分模拟器": estimate how one chart's new score changes the overall RKS. */
@Composable
internal fun PushSimulatorScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onBack: () -> Unit,
) {
    val result = viewModel.result
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val records = remember(result) {
        result?.allRecords.orEmpty().filter { it.rank != "LEGACY" }
    }
    val currentRks = result?.b30Average ?: 0.0

    var selected by remember(records) { mutableStateOf<ScoreRecord?>(null) }
    var mode by remember { mutableIntStateOf(0) }
    var scoreText by remember { mutableStateOf("") }
    var rksText by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }

    fun select(record: ScoreRecord) {
        selected = record
        scoreText = record.score.toString()
        rksText = String.format(Locale.US, "%.2f", currentRks + 0.01)
    }

    BackHandler { onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .then(if (liquidGlass || hasBackground) Modifier else Modifier.background(surface)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = onSurface,
                    )
                }
                Text(
                    text = "推分模拟器",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(),
                contentPadding = PaddingValues(
                    start = ScreenHorizontalPadding,
                    end = ScreenHorizontalPadding,
                    top = 8.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (records.isEmpty()) {
                    item {
                        SettingCard(
                            glass = liquidGlass,
                            backdrop = backdrop,
                            modifier = Modifier.fillMaxWidth(),
                            hasBackground = hasBackground,
                            accent = StateCyan,
                        ) {
                            Text(
                                "暂无可模拟的成绩，请先同步存档。",
                                fontSize = 13.sp,
                                color = secondary,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    item {
                        SettingCard(
                            glass = liquidGlass,
                            backdrop = backdrop,
                            modifier = Modifier.fillMaxWidth(),
                            hasBackground = hasBackground,
                            accent = StateCyan,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(
                                    "选择谱面",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = onSurface,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(onSurface.copy(alpha = 0.06f))
                                        .clickable { showPicker = true }
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = secondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        val current = selected
                                        if (current == null) {
                                            Text("点击选择一张已游玩的谱面", fontSize = 13.sp, color = secondary)
                                        } else {
                                            Text(
                                                current.songName,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${current.rank} ${fmt1(current.difficulty)} · ${current.score} · RKS ${fmt2(current.effectiveRks)}",
                                                fontSize = 11.sp,
                                                color = secondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingCard(
                            glass = liquidGlass,
                            backdrop = backdrop,
                            modifier = Modifier.fillMaxWidth(),
                            hasBackground = hasBackground,
                            accent = StatePurple,
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ToolChip(
                                        text = "目标分数",
                                        selected = mode == 0,
                                        accent = StatePurple,
                                        onClick = { mode = 0 },
                                    )
                                    ToolChip(
                                        text = "目标 RKS",
                                        selected = mode == 1,
                                        accent = StatePurple,
                                        onClick = { mode = 1 },
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                if (mode == 0) {
                                    TextField(
                                        value = scoreText,
                                        onValueChange = { raw ->
                                            scoreText = raw.filter { it.isDigit() }.take(7)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = "目标分数（0 – 1000000）",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(1000, 5000, 10000).forEach { step ->
                                            val base = selected?.score ?: 0
                                            ToolChip(
                                                text = "+$step",
                                                selected = false,
                                                accent = StateCyan,
                                                onClick = {
                                                    val baseScore = scoreText.toIntOrNull() ?: base
                                                    scoreText = (baseScore + step).coerceAtMost(1_000_000).toString()
                                                },
                                            )
                                        }
                                        ToolChip(
                                            text = "满分",
                                            selected = false,
                                            accent = StateCyan,
                                            onClick = { scoreText = "1000000" },
                                        )
                                    }
                                } else {
                                    TextField(
                                        value = rksText,
                                        onValueChange = { raw ->
                                            rksText = raw.filter { it.isDigit() || it == '.' }.take(6)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = "目标 RKS（当前 ${fmt2(currentRks)}）",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(0.01, 0.05, 0.10).forEach { step ->
                                            ToolChip(
                                                text = "+${fmt2(step)}",
                                                selected = false,
                                                accent = StateCyan,
                                                onClick = {
                                                    val base = rksText.toDoubleOrNull() ?: currentRks
                                                    rksText = String.format(Locale.US, "%.2f", base + step)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val current = selected
                    if (current != null) {
                        item {
                            SimulationResultCard(
                                target = current,
                                mode = mode,
                                scoreText = scoreText,
                                rksText = rksText,
                                allRecords = records,
                                currentRks = currentRks,
                                liquidGlass = liquidGlass,
                                hasBackground = hasBackground,
                                backdrop = backdrop,
                            )
                        }
                    }

                    item {
                        Text(
                            text = "模拟仅考虑 B30 与 Phi 槽位规则，实际 ACC 由判定分布决定，结果以游戏内为准。",
                            fontSize = 11.sp,
                            color = secondary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        ChartPickerDialog(
            records = records,
            onDismiss = { showPicker = false },
            onSelect = {
                select(it)
                showPicker = false
            },
        )
    }
}

@Composable
private fun SimulationResultCard(
    target: ScoreRecord,
    mode: Int,
    scoreText: String,
    rksText: String,
    allRecords: List<ScoreRecord>,
    currentRks: Double,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary

    val requiredScore: Int?
    val score: Int
    if (mode == 0) {
        score = (scoreText.toIntOrNull() ?: target.score).coerceIn(0, 1_000_000)
        requiredScore = null
    } else {
        val goal = rksText.toDoubleOrNull() ?: (currentRks + 0.01)
        var lo = target.score
        var hi = 1_000_000
        val maxSim = simulate(allRecords, target, hi, accuracyFor(target, hi))
        requiredScore = if (maxSim.rks < goal) null else {
            repeat(40) {
                val mid = (lo + hi) / 2
                val acc = accuracyFor(target, mid)
                if (simulate(allRecords, target, mid, acc).rks >= goal) {
                    hi = mid
                } else {
                    lo = mid + 1
                }
            }
            hi
        }
        score = requiredScore ?: hi
    }

    val accuracy = accuracyFor(target, score)
    val sim = simulate(allRecords, target, score, accuracy)
    val delta = sim.rks - currentRks

    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateCyan,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("当前 RKS", fontSize = 11.sp, color = secondary)
                Spacer(Modifier.width(8.dp))
                Text(fmt2(currentRks), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = onSurface)
                Spacer(Modifier.weight(1f))
                Text("模拟 RKS", fontSize = 11.sp, color = secondary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = fmt2(sim.rks),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (delta > 0.0001) Color(0xFF4CC38A) else onSurface,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (delta > 0.0001) {
                    "提升 ${String.format(Locale.US, "%+.2f", delta)}"
                } else if (delta < -0.0001) {
                    "下降 ${String.format(Locale.US, "%+.2f", delta)}"
                } else {
                    "RKS 不变"
                },
                fontSize = 12.sp,
                color = secondary,
            )

            Spacer(Modifier.height(14.dp))
            SimRow("单谱 RKS", "${fmt2(target.effectiveRks)} → ${fmt2(sim.record.effectiveRks)}")
            Spacer(Modifier.height(8.dp))
            SimRow("目标分数", "$score · ACC ${fmt2(accuracy)}%")
            if (mode == 1) {
                Spacer(Modifier.height(8.dp))
                SimRow(
                    "所需分数",
                    requiredScore?.let { "$it · ACC ${fmt2(accuracyFor(target, it))}%" }
                        ?: "该谱面满分也无法达到目标 RKS",
                )
            }
            Spacer(Modifier.height(8.dp))
            SimRow(
                "B30 状态",
                when {
                    !sim.inB30 -> "未进入 B30（提升不足）"
                    sim.pushedOut != null ->
                        "进入 B30，挤出 ${sim.pushedOut.songName} ${sim.pushedOut.rank}"
                    else -> "留在 B30 内，未挤出其他谱面"
                },
            )
        }
    }
}

@Composable
private fun SimRow(label: String, value: String) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, color = secondary)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChartPickerDialog(
    records: List<ScoreRecord>,
    onDismiss: () -> Unit,
    onSelect: (ScoreRecord) -> Unit,
) {
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    var query by remember { mutableStateOf("") }
    val sorted = remember(records) { records.sortedWith(B30_ORDER) }
    val filtered = remember(sorted, query) {
        if (query.isBlank()) sorted else sorted.filter {
            it.songName.contains(query, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(surface)
                .padding(16.dp),
        ) {
            Text("选择谱面", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = onSurface)
            Spacer(Modifier.height(10.dp))
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = "搜索曲名",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                items(filtered, key = { chartKey(it) }) { record ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(record) }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DifficultyBadge(record.rank, record.difficulty)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                record.songName,
                                fontSize = 13.sp,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${record.score} · RKS ${fmt2(record.effectiveRks)}",
                                fontSize = 10.sp,
                                color = secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun fmt1(value: Double): String = String.format(Locale.US, "%.1f", value)

private fun fmt2(value: Double): String = String.format(Locale.US, "%.2f", value)
