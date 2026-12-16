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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.kyant.backdrop.Backdrop
import com.phigros.query.data.ChartPreview
import com.phigros.query.data.ChartPreviewParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * One keyboard / chart term. All wording follows the two reference videos;
 * the bundled demo chart is arranged to reproduce the configuration the
 * videos describe rather than a personal reinterpretation.
 */
private class TermEntry(
    val id: String,
    val title: String,
    val alias: String,
    val source: String,
    val definition: List<String>,
    val detail: List<String>,
    val asset: String,
    val accent: Color,
)

private val TermEntries = listOf(
    TermEntry(
        id = "interaction",
        title = "交互",
        alias = "左右交替",
        source = "视频① 00:15 · 视频② 00:24",
        definition = listOf(
            "视频①：Note有规律性的左右交替点击。",
            "视频②：交互既是键型又是手法，显示的交互表现为落点左右交替；这类键型需要用左右手交替点击接下。",
        ),
        detail = listOf(
            "视频②：虽然很多配置不一定明显表现出交互的特征，但是大部分都是当成交互拆的。",
        ),
        asset = "term_charts/interaction.json",
        accent = StateAccent,
    ),
    TermEntry(
        id = "renlian",
        title = "纵连",
        alias = "子弹 / 长纵连",
        source = "视频① 00:25 · 视频② 00:45",
        definition = listOf(
            "视频①：Note在一条直线上连续点击。",
            "视频②：指的是Note排列以及落点相同，外形呈现出一个长串的配置。",
        ),
        detail = listOf(
            "视频②：纵连可细分为二纵、三纵、四纵等短纵连，以及长纵连；二纵也可以称为子弹，一般用单指硬搓；更长的纵连一般拆成交互，或者用双指的手法接下。",
        ),
        asset = "term_charts/renlian.json",
        accent = StateCyan,
    ),
    TermEntry(
        id = "stair",
        title = "楼梯",
        alias = "3K / 4K / 回旋楼梯",
        source = "视频① 00:35 · 视频② 02:43",
        definition = listOf(
            "视频①：相邻Note从一侧依次点击至另一侧。",
            "视频②：指的是间隔相同Note排列呈楼梯状。",
        ),
        detail = listOf(
            "视频②：五键游戏中常根据楼梯占据的轨道数来具体称呼，占据三轨为3K楼梯，四轨为4K楼梯；如果来回折返，即为回旋楼梯。",
        ),
        asset = "term_charts/stair.json",
        accent = StateSuccess,
    ),
    TermEntry(
        id = "paizhuan",
        title = "拍砖",
        alias = "连续多押",
        source = "视频① 00:45 · 视频② 01:25",
        definition = listOf(
            "视频①：也就是多押，指两个Note或以上并排连续点击。",
        ),
        detail = listOf(
            "视频②也把连续重拍上踩着的多押称为拍砖。",
        ),
        asset = "term_charts/paizhuan.json",
        accent = StateWarning,
    ),
    TermEntry(
        id = "naolie",
        title = "脑裂",
        alias = "协调",
        source = "视频① 01:40",
        definition = listOf(
            "也就是协调；一般指左右或上下需要点击不同类型的音符或键型。",
        ),
        detail = listOf(
            "示例谱面用两条旋转方向相反的判定线，让左右手的 Note 朝不同方向下落，需要同时兼顾、协调处理。",
        ),
        asset = "term_charts/naolie.json",
        accent = StatePurple,
    ),
    TermEntry(
        id = "duoya",
        title = "多押",
        alias = "双押 / 三押 / 全押",
        source = "视频② 01:08",
        definition = listOf(
            "只需要在同一时间内按下多个Note；同时按两个为双押，三个为三押，以此类推。",
        ),
        detail = listOf(
            "视频②：在定轨游戏中，如果需要全轨一起按，则称之为全押。多押被用于表示音乐中的重音，涉及三个以上的多押一般要用到多指接。",
        ),
        asset = "term_charts/duoya.json",
        accent = StateDanger,
    ),
    TermEntry(
        id = "sandian",
        title = "散点",
        alias = "散打",
        source = "视频② 01:30",
        definition = listOf(
            "视频②：散点，也被一部分玩家称为散打；这类键型的落点分散，没有明显的走势。",
            "视频②：绝大部分散点都是拆成交互或者用多指来处理。",
        ),
        detail = listOf(
            "视频②：可能混杂各种配置；此外，散点经常和 Drag 混在一起出现；跨度比较大的散点，常常用多指来处理。",
        ),
        asset = "term_charts/sandian.json",
        accent = StateCyan,
    ),
    TermEntry(
        id = "snake",
        title = "蛇",
        alias = "跟随位移的长串",
        source = "视频② 01:47",
        definition = listOf(
            "指的是一种需要跟随位移的长串。",
        ),
        detail = listOf(
            "视频②：如果一个配置被看作蛇，那么一般被视为是不可换手的。",
        ),
        asset = "term_charts/snake.json",
        accent = StateAccent,
    ),
    TermEntry(
        id = "anchor",
        title = "锚键",
        alias = "锚交互 / 锚键叠 / 锚键切",
        source = "视频② 01:59",
        definition = listOf(
            "视频②：锚键，指的是在谱面中出现匀速且连续的连点锁手。",
            "视频②：无轨游戏中通常表现为纵连锁手。",
            "视频②：如果能当成交互打，那就又称为锚交互。",
        ),
        detail = listOf(
            "视频②：定轨游戏中则会结合叠和切的配置，形成锚键叠或者锚键切。",
        ),
        asset = "term_charts/anchor.json",
        accent = StatePurple,
    ),
    TermEntry(
        id = "miantiao",
        title = "面条海",
        alias = "双押海 / Hold 密集",
        source = "视频① 01:15 · 视频② 02:20",
        definition = listOf(
            "视频①：面条指Hold；一般指这类Note或配置出现较为密集。",
            "视频②：长条又被称为面条，一段由高密度长条组合而成的配置则被称为面海。",
        ),
        detail = listOf(
            "视频②：可以是短长条代替Tap的基本配置，也可以是充分利用长条特性，制造锁手和读谱困难的段落。",
        ),
        asset = "term_charts/miantiao.json",
        accent = StateSuccess,
    ),
    TermEntry(
        id = "jack",
        title = "短纵 / 叠键",
        alias = "Jack",
        source = "视频① 01:20 · 视频② 03:00",
        definition = listOf(
            "视频①：短纵也称叠键，一般指小于三个Note的纵连。",
            "视频②：二连拍即为叠；根据密度不同，叠被区分为小、中、大叠。",
        ),
        detail = listOf(
            "视频②：以双押为主是小叠，三四押连拍则是大叠。",
        ),
        asset = "term_charts/jack.json",
        accent = StateWarning,
    ),
    TermEntry(
        id = "speed",
        title = "乱",
        alias = "Speed",
        source = "视频② 03:11",
        definition = listOf(
            "把乱拆解开来可以理解成连续变相楼梯、高密度对叠在一起。",
        ),
        detail = emptyList(),
        asset = "term_charts/speed.json",
        accent = StateDanger,
    ),
    TermEntry(
        id = "stream",
        title = "切键",
        alias = "Stream / 单手切 / 对切",
        source = "视频② 03:18",
        definition = listOf(
            "切可以理解成需要手指不断来回切换打击的键型。",
        ),
        detail = listOf(
            "视频②：单手来回点击的配置被称为单手切或者单手交互；需要双手同步或者镜像连续切换的配置被称之为对切。",
            "视频②：在散点之上增加不同密度的多押组成不同难度的切键，可以分为轻切、中切和强切。轻切一般只有含多押的楼梯散点；中切出现更多二三押；强切因为存在很多三押，一定包含了连续的单手切。",
        ),
        asset = "term_charts/stream.json",
        accent = StateCyan,
    ),
    TermEntry(
        id = "technical",
        title = "技巧",
        alias = "Technical",
        source = "视频② 03:46",
        definition = listOf(
            "这个术语在4K以外并不常见。",
            "技巧考验玩家的综合能力，同样会混杂了叠、乱、切以及各种零散的配置。",
        ),
        detail = emptyList(),
        asset = "term_charts/technical.json",
        accent = StatePurple,
    ),
    TermEntry(
        id = "duipai",
        title = "对拍",
        alias = "交互的多押版本",
        source = "视频② 03:58",
        definition = listOf(
            "和对切类似，是交互的多押版本。",
            "双手来回交替击打双押被称之为对拍。",
        ),
        detail = emptyList(),
        asset = "term_charts/duipai.json",
        accent = StateAccent,
    ),
    TermEntry(
        id = "combo",
        title = "组合称呼",
        alias = "双单 / 三角 / 一二一 / 三加一",
        source = "视频② 04:08",
        definition = listOf(
            "可以是配置名称综合，或者是根据不同配置的总数来称呼，还可以根据形状来称呼。",
            "比如双单、单双、双单双、三角、一二一和三加一、一三叠、双押切、子弹叠和锚键叠等等。",
        ),
        detail = listOf(
            "视频②：这些零散称呼不用死记，本质上是基本配置的延伸。",
        ),
        asset = "term_charts/combo.json",
        accent = StateSuccess,
    ),
)

/** Terminology dictionary built from the two reference videos, with playable demos. */
@Composable
internal fun TermDictionaryScreen(
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onBack: () -> Unit,
) {
    var selected by remember { mutableStateOf<TermEntry?>(null) }
    BackHandler {
        if (selected != null) selected = null else onBack()
    }

    val transparent = liquidGlass || hasBackground
    val current = selected
    if (current == null) {
        SubPageScaffold(
            title = "术语词典",
            onBack = onBack,
            transparent = transparent,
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
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(
                        text = "按两期视频的说法整理；点开条目可用内置模拟器播放对应键型的示例谱面。",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                item {
                    Text(
                        text = "视频①《两分钟带你了解Phigros常见键型！新手必看～》BV1Af421m7Nd · https://b23.tv/JQ0HffC\n" +
                            "视频②《萌新必看！一口气带你熟悉十几种音游常见键型》BV18EcxeSEbr · https://b23.tv/bA21S74",
                        fontSize = 10.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                    )
                }
                items(TermEntries) { entry ->
                    TermCard(entry = entry, onClick = { selected = entry })
                }
            }
        }
    } else {
        TermDetailScreen(
            entry = current,
            transparent = transparent,
            onBack = { selected = null },
        )
    }
}

@Composable
private fun TermCard(entry: TermEntry, onClick: () -> Unit) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(entry.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MenuBook,
                    contentDescription = null,
                    tint = entry.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
                Text(
                    text = entry.alias,
                    fontSize = 10.sp,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.source,
                    fontSize = 9.sp,
                    color = secondary.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun TermDetailScreen(
    entry: TermEntry,
    transparent: Boolean,
    onBack: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var demo by remember(entry) { mutableStateOf<ChartPreview?>(null) }
    LaunchedEffect(entry) {
        demo = withContext(Dispatchers.IO) {
            runCatching {
                val text = context.assets.open(entry.asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
                ChartPreviewParser.parse(entry.title, "TERM", text)
            }.getOrNull()
        }
    }

    SubPageScaffold(
        title = entry.title,
        onBack = onBack,
        transparent = transparent,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = ScreenHorizontalPadding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 168.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "${entry.alias} · ${entry.source}",
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.size(4.dp))
                entry.definition.forEach { line ->
                    Text(text = line, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurface)
                    Spacer(Modifier.size(2.dp))
                }
                entry.detail.forEach { line ->
                    Text(
                        text = line,
                        fontSize = 10.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.size(2.dp))
                }
            }
            Spacer(Modifier.size(8.dp))
            val chart = demo
            if (chart != null) {
                ChartPlayer(
                    chart = chart,
                    fromCache = true,
                    hint = "按视频说法排布的键型演示 · 可播放、拖动、镜像与模拟点击",
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
