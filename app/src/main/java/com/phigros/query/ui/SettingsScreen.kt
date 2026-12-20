package com.phigros.query.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.TextFormat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kyant.backdrop.Backdrop
import com.phigros.query.AppViewModel
import com.phigros.query.BuildConfig
import com.phigros.query.R
import com.phigros.query.data.SettingsStore
import com.phigros.query.data.UpdateState
import com.phigros.query.glass.GlassCapabilities
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    backgroundSelection: String,
    backgroundMask: Float,
    backdrop: Backdrop,
    onBack: () -> Unit,
    onOpenGlassLab: () -> Unit,
    onOpenBackground: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val settings = viewModel.settings
    val hasBackground = backgroundSelection.isNotBlank()
    val glass = liquidGlass
    var showTokenDialog by remember { mutableStateOf(false) }
    var showCalibration by remember { mutableStateOf(false) }
    var chartOffsetMs by remember { mutableIntStateOf(viewModel.store.chartAudioOffsetMs) }
    val calibrationPlayer = remember(context) { HitSoundPlayer(context.applicationContext) }
    DisposableEffect(calibrationPlayer) {
        onDispose { calibrationPlayer.release() }
    }

    SubPageScaffold(
        title = "设置",
        onBack = onBack,
        transparent = glass || hasBackground,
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
            // 1. Dark mode
            item {
                SettingCard(
                    glass = glass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .graphicsLayer { alpha = if (glass) 0.45f else 1f },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = if (glass) {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                } else {
                                    StateAccent
                                },
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.size(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "深色模式",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (glass) {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    } else {
                                        Color.Unspecified
                                    },
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    if (glass) {
                                        "玻璃质感已锁定夜间主题，关闭后可调"
                                    } else {
                                        "日间、夜间或跟随系统深浅色"
                                    },
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SegmentedSlider(
                            options = listOf("跟随系统", "日间", "夜间"),
                            selectedIndex = when (settings.themeMode) {
                                SettingsStore.MODE_LIGHT -> 1
                                SettingsStore.MODE_DARK -> 2
                                else -> 0
                            },
                            enabled = !glass,
                            glass = glass,
                            backdrop = backdrop,
                            onSelected = { index ->
                                viewModel.setThemeMode(
                                    when (index) {
                                        1 -> SettingsStore.MODE_LIGHT
                                        2 -> SettingsStore.MODE_DARK
                                        else -> SettingsStore.MODE_SYSTEM
                                    },
                                )
                            },
                        )
                    }
                }
            }

            // 2. Font color
            item {
                val isDarkSurface = MiuixTheme.colorScheme.surface.luminance() < 0.5f
                val cardTextColor = if (isDarkSurface) Color.White else Color.Black
                val cardSubColor = cardTextColor.copy(alpha = 0.72f)
                SettingCard(
                    glass = glass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.FormatColorText,
                                contentDescription = null,
                                tint = StateAccent,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.size(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "字体颜色",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = cardTextColor,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "反色随深浅模式自动切换，也可强制白色或黑色",
                                    fontSize = 12.sp,
                                    color = cardSubColor,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SegmentedSlider(
                            options = listOf("反色", "白色", "黑色"),
                            selectedIndex = when (settings.fontColorMode) {
                                SettingsStore.FONT_WHITE -> 1
                                SettingsStore.FONT_BLACK -> 2
                                else -> 0
                            },
                            unselectedTextColor = cardSubColor,
                            glass = glass,
                            backdrop = backdrop,
                            onSelected = { index ->
                                viewModel.setFontColorMode(
                                    when (index) {
                                        1 -> SettingsStore.FONT_WHITE
                                        2 -> SettingsStore.FONT_BLACK
                                        else -> SettingsStore.FONT_INVERSE
                                    },
                                )
                            },
                        )
                    }
                }
            }

            // 3. Liquid glass: left half opens the lab, right half is the switch
            item {
                val canGlass = GlassCapabilities.canRefract
                val glassSummary = if (canGlass) {
                    "底栏等开关交互变为风味玻璃，并自动锁定夜间主题；点按左侧可实时调校参数。"
                } else {
                    "当前系统不支持液体玻璃（需要 Android 13+），将保持实心样式。"
                }
                SettingCard(
                    glass = glass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable { onOpenGlassLab() }
                                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                tint = StateAccent,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.size(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "玻璃质感",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    glassSummary,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .padding(vertical = 12.dp)
                                .width(1.dp)
                                .background(
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.25f),
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clickable {
                                    if (canGlass) {
                                        viewModel.setGlassEnabled(!settings.glassEnabled)
                                    } else {
                                        showToast(context, "当前系统不支持液体玻璃")
                                    }
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassSwitch(
                                checked = settings.glassEnabled && canGlass,
                                onCheckedChange = { enabled ->
                                    if (canGlass) {
                                        viewModel.setGlassEnabled(enabled)
                                    } else {
                                        showToast(context, "当前系统不支持液体玻璃")
                                    }
                                },
                                glass = glass,
                                backdrop = backdrop,
                            )
                        }
                    }
                }
            }

            // 4. Background image
            item {
                SettingCard(
                    glass = glass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                    onClick = onOpenBackground,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wallpaper,
                            contentDescription = null,
                            tint = StateAccent,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.size(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("背景图", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (backgroundSelection.isBlank()) "默认主题背景" else "已使用自定义背景",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        BackgroundThumbnail(
                            selection = backgroundSelection,
                            mask = backgroundMask,
                            modifier = Modifier.size(width = 32.dp, height = 50.dp),
                        )
                        Spacer(Modifier.size(10.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            item {
                Text(
                    "查分设置",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.Key,
                    title = "Session Token",
                    summary = if (settings.sessionToken.isBlank()) {
                        if (settings.globalServer) "未设置 · 国际服" else "未设置 · 国服"
                    } else {
                        "已保存 ${maskToken(settings.sessionToken)} · 点击修改"
                    },
                    valueText = null,
                    onClick = { showTokenDialog = true },
                    glass = glass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }

            item {
                SettingCard(
                    glass = glass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                    accent = StateCyan,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = StateCyan,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.size(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("服务器", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "TapTap 云存档区域",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SegmentedSlider(
                            options = listOf("国服", "国际服"),
                            selectedIndex = if (settings.globalServer) 1 else 0,
                            glass = glass,
                            backdrop = backdrop,
                            onSelected = { index -> viewModel.setGlobalServer(index == 1) },
                        )
                    }
                }
            }

            item {
                SettingSwitchRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "自动查分",
                    summary = "打开应用时自动读取 TapTap 云存档",
                    checked = settings.autoQuery,
                    onCheckedChange = { viewModel.setAutoQuery(it) },
                    glass = glass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }

            item {
                Text(
                    "其他",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.Tune,
                    title = "谱面延迟校准",
                    summary = "随节拍校准击打音与特效的延迟 · 正值=反馈延后",
                    valueText = formatOffsetLabel(chartOffsetMs),
                    onClick = { showCalibration = true },
                    glass = glass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.Storage,
                    title = "缓存管理",
                    summary = "谱面、曲绘与更新包的缓存占用",
                    valueText = null,
                    onClick = onOpenStorage,
                    glass = glass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }

            item {
                SettingRow(
                    icon = Icons.Rounded.Info,
                    title = "关于",
                    summary = "版本号、开源许可与使用的 API",
                    valueText = BuildConfig.VERSION_NAME,
                    onClick = onOpenAbout,
                    glass = glass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }
        }
    }

    if (showTokenDialog) {
        TokenDialog(viewModel = viewModel, onDismiss = { showTokenDialog = false })
    }

    if (showCalibration) {
        Dialog(
            onDismissRequest = { showCalibration = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(560.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MiuixTheme.colorScheme.surface),
            ) {
                CalibrationPanel(
                    currentOffsetMs = chartOffsetMs,
                    chartOffsetMs = 0,
                    soundPlayer = calibrationPlayer,
                    onApply = { ms ->
                        viewModel.store.chartAudioOffsetMs = ms
                        chartOffsetMs = viewModel.store.chartAudioOffsetMs
                        showCalibration = false
                        showToast(context, "已应用延迟 ${formatOffsetLabel(chartOffsetMs)}")
                    },
                    onDismiss = { showCalibration = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun formatOffsetLabel(ms: Int): String = when {
    ms > 0 -> "+$ms ms"
    else -> "$ms ms"
}

@Composable
private fun TokenDialog(viewModel: AppViewModel, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(viewModel.settings.sessionToken) }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            colors = CardColors(
                color = MiuixTheme.colorScheme.surface,
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    "Session Token",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Token 仅保存在本机，用于读取 TapTap 云存档。可扫码登录自动获取，也可手动粘贴。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(14.dp))
                TextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "粘贴 TapTap Session Token",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            if (viewModel.settings.sessionToken.isBlank()) {
                                onDismiss()
                            } else {
                                viewModel.clearToken()
                                onDismiss()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            color = StateDanger,
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(
                            text = if (viewModel.settings.sessionToken.isBlank()) "取消" else "清除",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Button(
                        onClick = {
                            viewModel.updateToken(draft.trim())
                            onDismiss()
                            viewModel.query()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("保存并查分", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val context = LocalContext.current
    var showLicenses by remember { mutableStateOf(false) }
    var showApis by remember { mutableStateOf(false) }
    var showAgreement by remember { mutableStateOf(false) }
    SubPageScaffold(
        title = "关于",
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(R.drawable.about_logo),
                        contentDescription = "PhiView",
                        modifier = Modifier.size(96.dp),
                        contentScale = ContentScale.Fit,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "PhiView",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(StateAccent.copy(alpha = 0.14f))
                                .clickable {
                                    val state = viewModel.updateState
                                    if (state !is UpdateState.Checking && state !is UpdateState.Downloading) {
                                        viewModel.checkForUpdate()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (viewModel.updateState is UpdateState.Checking) "检查中…" else "检查更新",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = StateAccent,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "TapTap 云存档查分 · Best 30 与数据分析",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            item {
                SettingCard(
                    glass = liquidGlass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        InfoRow(
                            "构建类型",
                            if (BuildConfig.BUILD_TYPE == "release") "Release 发布构建" else "Debug 调试构建",
                        )
                        ThinCardDivider()
                        InfoRow("构建时间", BuildConfig.BUILD_TIME)
                        ThinCardDivider()
                        InfoRow("构建者", BuildConfig.BUILD_USER)
                    }
                }
            }
            item {
                SettingCard(
                    glass = liquidGlass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        InfoRow(
                            "设备型号",
                            Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL,
                        )
                        ThinCardDivider()
                        InfoRow("系统版本", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    }
                }
            }
            item {
                SettingCard(
                    glass = liquidGlass,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    hasBackground = hasBackground,
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "作者",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.author_avatar),
                                contentDescription = "作者头像",
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "fwzjszd",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "开发",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
            item {
                SettingRow(
                    icon = Icons.Rounded.Info,
                    title = "用户协议与免责声明",
                    summary = "",
                    valueText = null,
                    onClick = { showAgreement = true },
                    glass = liquidGlass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }
            item {
                SettingRow(
                    icon = Icons.Rounded.Code,
                    title = "开放源代码许可",
                    summary = "",
                    valueText = null,
                    onClick = { showLicenses = true },
                    glass = liquidGlass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }
            item {
                SettingRow(
                    icon = Icons.Rounded.Language,
                    title = "使用的 API",
                    summary = "",
                    valueText = null,
                    onClick = { showApis = true },
                    glass = liquidGlass,
                    backdrop = backdrop,
                    hasBackground = hasBackground,
                )
            }
        }
    }

    if (showLicenses) {
        InfoListDialog(
            title = "开放源代码许可",
            intro = "PhiView 原创代码采用 AGPL-3.0-only；第三方开源许可文本随包附带。Phigros 游戏素材、曲绘和数据不因本项目许可证而获得再分发授权。",
            entries = licenseEntries,
            accent = StateAccent,
            onDismiss = { showLicenses = false },
        )
    }
    if (showApis) {
        InfoListDialog(
            title = "使用的 API",
            intro = "以下网络接口与数据来源用于登录、读取云存档与展示曲绘；所有请求均由本机直接发起：",
            entries = apiEntries,
            accent = StateCyan,
            onDismiss = { showApis = false },
        )
    }
    if (showAgreement) {
        Dialog(
            onDismissRequest = { showAgreement = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            AgreementScreen(
                active = true,
                readOnly = true,
                onAccept = { showAgreement = false },
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            modifier = Modifier.weight(1f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun ThinCardDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    )
}

private data class InfoEntry(
    val name: String,
    val tag: String,
    val description: String,
    val credit: String,
    val url: String?,
)

private val licenseEntries = listOf(
    InfoEntry(
        name = "PhiView 原创代码",
        tag = "AGPL-3.0-only",
        description = "项目自身源代码的许可证；完整文本见源码仓库 LICENSE。",
        credit = "Copyright © fwzjszd and contributors",
        url = "https://github.com/fwzjszd/PhiView/blob/main/LICENSE",
    ),
    InfoEntry(
        name = "AndroidX / Jetpack Compose",
        tag = "Apache-2.0",
        description = "界面框架与基础组件。",
        credit = "Copyright © Google LLC",
        url = "https://developer.android.com/jetpack",
    ),
    InfoEntry(
        name = "Kotlin / kotlinx.coroutines",
        tag = "Apache-2.0",
        description = "Kotlin 标准库与协程运行时。",
        credit = "Copyright © JetBrains s.r.o.",
        url = "https://kotlinlang.org",
    ),
    InfoEntry(
        name = "Miuix",
        tag = "Apache-2.0",
        description = "界面组件库。",
        credit = "Copyright © Yukonga",
        url = "https://github.com/Yukonga/miuix",
    ),
    InfoEntry(
        name = "Kyant Backdrop & Shapes",
        tag = "Apache-2.0",
        description = "液态玻璃与连续圆角。",
        credit = "Copyright © kyant0",
        url = "https://github.com/Kyant0/AndroidLiquidGlass",
    ),
    InfoEntry(
        name = "ZXing Core",
        tag = "Apache-2.0",
        description = "生成登录二维码。",
        credit = "Copyright © ZXing authors",
        url = "https://github.com/zxing/zxing",
    ),
    InfoEntry(
        name = "Guava ListenableFuture",
        tag = "Apache-2.0",
        description = "AndroidX 依赖兼容。",
        credit = "Copyright © Google LLC",
        url = "https://github.com/google/guava",
    ),
    InfoEntry(
        name = "Saira",
        tag = "SIL OFL 1.1",
        description = "内置西文字体。",
        credit = "Copyright © Omnibus-Type",
        url = "https://fonts.google.com/specimen/Saira",
    ),
    InfoEntry(
        name = "PhigrosLibrary",
        tag = "GPL-3.0",
        description = "存档解析参考实现。",
        credit = "Copyright © 7aGiven",
        url = "https://github.com/7aGiven/PhigrosLibrary",
    ),
    InfoEntry(
        name = "Phigros_Resource",
        tag = "GPL-3.0",
        description = "官方谱面文件，用于曲目详情页的谱面预览。",
        credit = "Copyright © 7aGiven",
        url = "https://github.com/7aGiven/Phigros_Resource",
    ),
    InfoEntry(
        name = "sim-phi",
        tag = "GPL-3.0",
        description = "谱面判定线 / 音符定位算法参考。",
        credit = "Copyright © lchzh3473",
        url = "https://github.com/lchzh3473/sim-phi",
    ),
    InfoEntry(
        name = "Phigros 游戏素材（内置）",
        tag = "非开源素材 / 版权归各权利人",
        description = "包括音符贴图、击打音效与特效帧、头像和部分游戏数据；不属于 AGPL 许可范围，公开分发前须确认授权。",
        credit = "Pigeon Games / 各自原作者；许可文本不代表素材授权",
        url = "https://www.bilibili.com/opus/1243010548197490696",
    ),
    InfoEntry(
        name = "phi-plugin-ill",
        tag = "上游未声明开源许可",
        description = "曲绘资源；仓库致谢不等同于再分发授权。",
        credit = "版权归原作者与 Pigeon Games 所有",
        url = "https://github.com/Catrong/phi-plugin-ill",
    ),
    InfoEntry(
        name = "phigros-illustration",
        tag = "上游未声明开源许可",
        description = "部分曲目的差分曲绘；仓库致谢不等同于再分发授权。",
        credit = "版权归原作者与 Pigeon Games 所有",
        url = "https://github.com/Shell-chen/phigros-illustration",
    ),
    InfoEntry(
        name = "phi-plugin 曲库数据",
        tag = "GPL-3.0",
        description = "曲名、定数与难度表，用于补全内置曲库。",
        credit = "Copyright © Catrong",
        url = "https://github.com/Catrong/phi-plugin",
    ),
    InfoEntry(
        name = "JUnit 4",
        tag = "EPL-1.0",
        description = "单元测试，仅构建期使用。",
        credit = "Copyright © JUnit contributors",
        url = "https://junit.org/junit4/",
    ),
)

private val apiEntries = listOf(
    InfoEntry(
        name = "TapTap 账号 OAuth",
        tag = "HTTPS",
        description = "扫码登录，获取 Session Token。",
        credit = "accounts.tapapis.cn / accounts.tapapis.com",
        url = "https://accounts.taptap.cn/device",
    ),
    InfoEntry(
        name = "TapTap 开放平台",
        tag = "HTTPS",
        description = "读取账号资料。",
        credit = "open.tapapis.cn / open.tapapis.com",
        url = "https://open.tapapis.cn",
    ),
    InfoEntry(
        name = "TapTap 云存档",
        tag = "HTTPS",
        description = "下载并解密 Phigros 存档。",
        credit = "国服 rak3ffdi.cloud.tds1.tapapis.cn/1.1 · 国际服 kviehlel.cloud.ap-sg.tapapis.com/1.1",
        url = "https://rak3ffdi.cloud.tds1.tapapis.cn/1.1",
    ),
    InfoEntry(
        name = "曲绘 CDN",
        tag = "HTTPS",
        description = "加载曲绘图片。",
        credit = "jsdelivr · raw.githubusercontent.com · ghfast.top / gh-proxy.com",
        url = "https://github.com/Catrong/phi-plugin-ill",
    ),
    InfoEntry(
        name = "谱面文件",
        tag = "HTTPS",
        description = "曲目详情页的谱面预览，首次查看某难度时下载官方谱面 JSON 并缓存。",
        credit = "7aGiven/Phigros_Resource · chart 分支（jsdelivr / raw.githubusercontent.com / ghfast.top / gh-proxy.com）",
        url = "https://github.com/7aGiven/Phigros_Resource/tree/chart",
    ),
    InfoEntry(
        name = "GitHub Releases API",
        tag = "HTTPS",
        description = "检查并下载新版本安装包。",
        credit = "api.github.com/repos/fwzjszd/PhiView",
        url = "https://api.github.com/repos/fwzjszd/PhiView/releases/latest",
    ),
    InfoEntry(
        name = "社区标签数据",
        tag = "内置快照",
        description = "谱面标签与投票统计。",
        credit = "来源 phib19.top / kyou.net.cn，快照日期 2026-12-03",
        url = "https://kyou.net.cn",
    ),
    InfoEntry(
        name = "Phigros 游戏数据",
        tag = "内置",
        description = "曲目与定数基础数据。",
        credit = "版权归 Pigeon Games 所有",
        url = null,
    ),
    InfoEntry(
        name = "phi-plugin 曲库",
        tag = "HTTPS",
        description = "内置曲库缺失新曲时补齐曲名与定数，并缓存到本地。",
        credit = "Catrong/phi-plugin · info.csv",
        url = "https://github.com/Catrong/phi-plugin",
    ),
)

@Composable
private fun InfoListDialog(
    title: String,
    intro: String,
    entries: List<InfoEntry>,
    accent: Color,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp,
            colors = CardColors(
                color = MiuixTheme.colorScheme.surface,
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    title,
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    intro,
                    fontSize = 12.sp,
                    color = summaryColor,
                )
                Spacer(Modifier.height(14.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(entries) { entry ->
                        Column {
                            Text(
                                entry.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(entry.tag, fontSize = 10.sp, color = accent)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                entry.description,
                                fontSize = 12.sp,
                                color = summaryColor,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                entry.credit,
                                fontSize = 11.sp,
                                color = summaryColor.copy(alpha = 0.8f),
                            )
                            entry.url?.let { url ->
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    url,
                                    modifier = Modifier.clickable { openUrl(context, url) },
                                    fontSize = 11.sp,
                                    color = accent,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("知道了", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
