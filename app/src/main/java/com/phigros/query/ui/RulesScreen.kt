package com.phigros.query.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun RulesScreen(
    onBack: () -> Unit,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    SubPageScaffold(
        title = "计算规则",
        onBack = onBack,
        transparent = liquidGlass || hasBackground,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                RuleCard(
                    icon = Icons.Rounded.Calculate,
                    title = "单谱 RKS",
                    accent = StateAccent,
                    lines = listOf(
                        "单谱 RKS = ((100 × ACC - 55) / 45)² × 谱面定数。",
                        "ACC 低于 70% 时记 0；ACC 达到 100%（φ / All Perfect）时等于谱面定数。",
                        "ACC 取该谱面的最高准确率，定数来自应用内置的 songinfo 数据。",
                    ),
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                RuleCard(
                    icon = Icons.Rounded.EmojiEvents,
                    title = "总 RKS",
                    accent = StatePurple,
                    lines = listOf(
                        "Phigros 3.11.0 起，官方 RKS 取所有常规三难度与 AT 谱面中单谱 RKS 最高的 27 个成绩。",
                        "再加上 φ（All Perfect）评级中定数最高的 3 个成绩；φ 的单谱 RKS 等于谱面定数。",
                        "总 RKS = (Top 27 + Top 3 φ) / 30。",
                        "云存档包含官方 RKS 时优先显示官方值；缺失时才按此规则本地计算。",
                    ),
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                RuleCard(
                    icon = Icons.Rounded.Info,
                    title = "为什么是 27 而不是 19？",
                    accent = StateSuccess,
                    lines = listOf(
                        "Best 19 是 Phigros 3.11.0 之前的旧 RKS 规则。",
                        "3.11.0 起官方改为 Best 27 + φ3；RKS 仍按 Top 27 计算，应用列表则扩展到 Best 30 方便查看。",
                        "All Perfect（φ）= 1,000,000 分，即没有 Good、Bad、Miss 的满分成绩。",
                    ),
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                RuleCard(
                    icon = Icons.Rounded.Insights,
                    title = "Best 27 平均",
                    accent = StateCyan,
                    lines = listOf(
                        "按单谱 RKS 从高到低排序，取前 27 个成绩。",
                        "Best 27 平均 = 这 27 个单谱 RKS 的算术平均值。",
                        "首页与概览页的 AVG 使用该结果；RKS 计算取前 27 个成绩。",
                    ),
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
            item {
                RuleCard(
                    icon = Icons.Rounded.Storage,
                    title = "数据来源",
                    accent = StateSuccess,
                    lines = listOf(
                        "成绩来自 TapTap 云存档，通过 Session Token 读取。",
                        "谱面定数来自应用内置的 songinfo 数据。",
                        "All Perfect、Best 30 与已游玩数量均来自同一份云存档。",
                        "最终成绩以游戏内显示为准。",
                    ),
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }
        }
    }
}

@Composable
private fun RuleCard(
    icon: ImageVector,
    title: String,
    accent: Color,
    lines: List<String>,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = accent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(8.dp))
            lines.forEachIndexed { index, line ->
                Text(
                    text = "· $line",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(bottom = if (index == lines.lastIndex) 0.dp else 6.dp),
                )
            }
        }
    }
}
