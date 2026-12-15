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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.phigros.query.data.ChartRepository
import com.phigros.query.data.CoverRepository
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** What the cache management page shows, measured on the IO dispatcher. */
private data class CacheUsage(
    val chartBytes: Long,
    val chartCount: Int,
    val coverBytes: Long,
    val coverCount: Int,
    val updateBytes: Long,
    val updateCount: Int,
) {
    val totalBytes: Long get() = chartBytes + coverBytes + updateBytes
}

@Composable
internal fun StorageScreen(
    onBack: () -> Unit,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var usage by remember { mutableStateOf(CacheUsage(0, 0, 0, 0, 0, 0)) }

    LaunchedEffect(refresh) {
        usage = withContext(Dispatchers.IO) {
            val charts = ChartRepository.get(context)
            CacheUsage(
                chartBytes = charts.cachedBytes(),
                chartCount = charts.cachedCount(),
                coverBytes = CoverRepository.cachedBytes(context),
                coverCount = CoverRepository.cachedCount(context),
                updateBytes = directoryBytes(File(context.cacheDir, "updates")),
                updateCount = File(context.cacheDir, "updates").listFiles()?.size ?: 0,
            )
        }
    }

    SubPageScaffold(
        title = "缓存管理",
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
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        text = formatBytes(usage.totalBytes),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "谱面、曲绘与更新包共占用",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.Storage,
                    title = "谱面缓存",
                    summary = if (usage.chartCount > 0) {
                        "已缓存 ${usage.chartCount} 个谱面文件，点击清除"
                    } else {
                        "还没有缓存过谱面，点击清除"
                    },
                    valueText = formatBytes(usage.chartBytes),
                    onClick = {
                        ChartRepository.get(context).clearCache()
                        refresh++
                    },
                    glass = liquidGlass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.Image,
                    title = "曲绘缓存",
                    summary = if (usage.coverCount > 0) {
                        "已缓存 ${usage.coverCount} 张曲绘，点击清除"
                    } else {
                        "还没有缓存过曲绘，点击清除"
                    },
                    valueText = formatBytes(usage.coverBytes),
                    onClick = {
                        CoverRepository.clearCache(context)
                        refresh++
                    },
                    glass = liquidGlass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = "更新包缓存",
                    summary = if (usage.updateCount > 0) {
                        "已下载 ${usage.updateCount} 个安装包，点击清除"
                    } else {
                        "没有下载过的安装包"
                    },
                    valueText = formatBytes(usage.updateBytes),
                    onClick = {
                        File(context.cacheDir, "updates").deleteRecursively()
                        refresh++
                    },
                    glass = liquidGlass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "清除后需要重新下载，不会影响已保存的成绩与设置。",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.Delete,
                    title = "清除全部缓存",
                    summary = "一并清除谱面、曲绘与更新包",
                    valueText = null,
                    onClick = {
                        ChartRepository.get(context).clearCache()
                        CoverRepository.clearCache(context)
                        File(context.cacheDir, "updates").deleteRecursively()
                        refresh++
                    },
                    glass = liquidGlass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }
        }
    }
}

private fun directoryBytes(directory: File): Long =
    if (!directory.exists()) 0L else directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
}
