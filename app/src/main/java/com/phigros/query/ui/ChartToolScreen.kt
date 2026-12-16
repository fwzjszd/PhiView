package com.phigros.query.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.data.ChartPreview
import com.phigros.query.data.ChartPreviewParser
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** One bundled sample chart that can be simulated or exported for adaptation. */
private data class ChartSample(
    val asset: String,
    val fileName: String,
    val title: String,
    val subtitle: String,
)

private val ChartSamples = listOf(
    ChartSample(
        asset = "chart_samples/demo_basic.json",
        fileName = "demo_basic.json",
        title = "基础演示",
        subtitle = "Tap / Drag / Hold / Flick、多押、长条与判定线移动 · 120 BPM",
    ),
    ChartSample(
        asset = "chart_samples/demo_show.json",
        fileName = "demo_show.json",
        title = "进阶演示",
        subtitle = "变速、旋转/淡入淡出判定线、长条与 4.0 噪域 · 150 BPM",
    ),
)

private const val MAX_IMPORT_BYTES = 64 * 1024 * 1024

/**
 * "谱面预览" tool: import a local Phigros-format chart JSON and run it in the
 * same built-in simulator used by the song detail page. Two sample charts are
 * bundled so the import/adaptation flow can be tried without preparing a file.
 */
@Composable
internal fun ChartToolScreen(
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val surface = MiuixTheme.colorScheme.surface
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val transparent = liquidGlass || hasBackground

    var chart by remember { mutableStateOf<ChartPreview?>(null) }
    var chartName by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var loadedLabel by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf<ChartSample?>(null) }

    fun loadFromText(text: String, name: String, label: String) {
        val parsed = runCatching {
            ChartPreviewParser.parse(name, "CUSTOM", text)
                ?: error("无法解析谱面：请确认是 Phigros 格式的谱面 JSON")
        }
        parsed.onSuccess {
            chart = it
            chartName = name
            loadedLabel = label
            errorMessage = null
        }.onFailure {
            errorMessage = it.message ?: "谱面解析失败"
        }
        loading = false
    }

    fun importUri(uri: Uri) {
        loading = true
        errorMessage = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = queryDisplayName(context, uri)
                        ?: uri.lastPathSegment?.substringAfterLast('/')
                        ?: "导入谱面"
                    val baseName = displayName.substringBeforeLast('.').ifBlank { "导入谱面" }
                    val text = readText(context, uri)
                    baseName to text
                }
            }
            outcome.onSuccess { (name, text) ->
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        ChartPreviewParser.parse(name, "CUSTOM", text)
                            ?: error("无法解析谱面：请确认是 Phigros 格式的谱面 JSON")
                    }
                }
                result.onSuccess {
                    chart = it
                    chartName = name
                    loadedLabel = "本地导入"
                    errorMessage = null
                }.onFailure {
                    errorMessage = it.message ?: "谱面解析失败"
                }
                loading = false
            }.onFailure {
                errorMessage = it.message ?: "无法读取所选文件"
                loading = false
            }
        }
    }

    fun loadSample(sample: ChartSample) {
        loading = true
        errorMessage = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(sample.asset)
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                }
            }
            outcome.onSuccess { text ->
                loadFromText(text, sample.fileName.removeSuffix(".json"), "内置示例")
            }.onFailure {
                errorMessage = it.message ?: "示例谱面读取失败"
                loading = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importUri(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val sample = pendingExport
        pendingExport = null
        if (uri != null && sample != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.assets.open(sample.asset).use { input ->
                            context.contentResolver.openOutputStream(uri)?.use { output ->
                                input.copyTo(output)
                            } ?: error("no output stream")
                        }
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (ok) "已导出 ${sample.fileName}" else "导出失败",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    BackHandler { onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .then(if (transparent) Modifier else Modifier.background(surface)),
    ) {
        val currentChart = chart
        if (currentChart == null) {
            SubPageScaffold(
                title = "谱面预览",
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        ChartImportCard(
                            loading = loading,
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                        )
                    }
                    errorMessage?.let { message ->
                        item {
                            SettingCard(
                                glass = liquidGlass,
                                backdrop = backdrop,
                                modifier = Modifier.fillMaxWidth(),
                                hasBackground = hasBackground,
                                accent = StateDanger,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = StateDanger,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = message,
                                        fontSize = 12.sp,
                                        color = StateDanger,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            text = "示例谱面",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = secondary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    items(ChartSamples) { sample ->
                        ChartSampleCard(
                            sample = sample,
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                            onLoad = { loadSample(sample) },
                            onExport = {
                                pendingExport = sample
                                exportLauncher.launch(sample.fileName)
                            },
                        )
                    }
                    item {
                        ChartAdapterCard(
                            liquidGlass = liquidGlass,
                            hasBackground = hasBackground,
                            backdrop = backdrop,
                        )
                    }
                }
            }
        } else {
            SubPageScaffold(
                title = "谱面预览",
                onBack = onBack,
                transparent = transparent,
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = chartName.ifBlank { "未命名谱面" },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$loadedLabel · ${currentChart.lines.size} 条判定线 · ${currentChart.noteCount} 音符",
                                fontSize = 10.sp,
                                color = secondary,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                                .clickable {
                                    chart = null
                                    errorMessage = null
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "更换谱面",
                                fontSize = 11.sp,
                                color = onSurface.copy(alpha = 0.75f),
                            )
                        }
                    }
                    ChartPlayer(
                        chart = currentChart,
                        fromCache = true,
                        onRefresh = null,
                        hint = "上下拖动浏览谱面 · 开启“模拟点击”播放点击动画与打击音效",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartImportCard(
    loading: Boolean,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onImport: () -> Unit,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateAccent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StateAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.FileOpen,
                        contentDescription = null,
                        tint = StateAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "导入谱面文件",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "选择本地 Phigros 谱面 JSON，在内置模拟器中播放",
                        fontSize = 11.sp,
                        color = secondary,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StateAccent.copy(alpha = if (loading) 0.55f else 1f))
                    .clickable(enabled = !loading, onClick = onImport)
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "正在读取谱面…",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                } else {
                    Text(
                        text = "选择谱面文件",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "支持 .json / .txt 文本谱面，文件上限 64 MB",
                fontSize = 10.sp,
                color = secondary.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun ChartSampleCard(
    sample: ChartSample,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onLoad: () -> Unit,
    onExport: () -> Unit,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StatePurple,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StatePurple.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = StatePurple,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = sample.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                    )
                    Text(
                        text = sample.fileName,
                        fontSize = 10.sp,
                        color = secondary.copy(alpha = 0.8f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = sample.subtitle,
                fontSize = 11.sp,
                color = secondary,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SampleActionButton(
                    text = "加载预览",
                    accent = StatePurple,
                    filled = true,
                    modifier = Modifier.weight(1f),
                    onClick = onLoad,
                )
                SampleActionButton(
                    text = "导出文件",
                    accent = StatePurple,
                    filled = false,
                    modifier = Modifier.weight(1f),
                    onClick = onExport,
                )
            }
        }
    }
}

@Composable
private fun SampleActionButton(
    text: String,
    accent: Color,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (filled) accent else MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!filled) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Normal,
                color = if (filled) Color.White else accent,
            )
        }
    }
}

@Composable
private fun ChartAdapterCard(
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val onSurface = MiuixTheme.colorScheme.onSurface
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    SettingCard(
        glass = liquidGlass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        accent = StateCyan,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    tint = StateCyan,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "适配说明",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
            }
            Spacer(Modifier.height(8.dp))
            val lines = listOf(
                "文件为 UTF-8 编码的 Phigros 谱面 JSON（formatVersion 3）。",
                "支持 judgeLineList 中 notesAbove / notesBelow 的 Tap(1)、Drag(2)、Hold(3)、Flick(4)。",
                "支持判定线 speed / move / rotate / disappear 事件与 4.0 的 blockAreaList 噪域。",
                "时间单位为各判定线的 bpm：1 拍 = 32 单位 = 60 / bpm 秒，音符 floorPosition 为流速积分。",
                "可先导出示例文件查看结构，修改后再通过“选择谱面文件”导入并在此模拟。",
            )
            lines.forEachIndexed { index, line ->
                Text(
                    text = "· $line",
                    fontSize = 12.sp,
                    color = secondary,
                    modifier = Modifier.padding(bottom = if (index == lines.lastIndex) 0.dp else 6.dp),
                )
            }
        }
    }
}

/** Reads a document URI as UTF-8 text with the import size guard. */
private fun readText(context: Context, uri: Uri): String {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (output.size() + read > MAX_IMPORT_BYTES) {
                throw IllegalArgumentException("谱面文件超过 64 MB 上限")
            }
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    } ?: throw IllegalArgumentException("无法读取所选文件")
    return String(bytes, Charsets.UTF_8)
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) cursor.getString(index) else null
        } else {
            null
        }
    }
}.getOrNull()
