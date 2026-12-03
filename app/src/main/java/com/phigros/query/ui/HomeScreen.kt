package com.phigros.query.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.phigros.query.AppViewModel
import com.phigros.query.data.QueryResult
import com.phigros.query.glass.GlassCapabilities
import com.phigros.query.glass.GlassScene
import com.phigros.query.glass.GlassSceneState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onOpenSettings: () -> Unit,
    onOpenOverview: () -> Unit,
    onOpenRules: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val result = viewModel.result
    val hasToken = viewModel.settings.sessionToken.isNotBlank()
    val transparentTopBar = liquidGlass || hasBackground

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = "Phigros 查分",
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
            item {
                HeroRow(
                    viewModel = viewModel,
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                )
            }

            val error = viewModel.errorMessage
            if (!hasToken) {
                item {
                    LoginNoticeBar(
                        icon = Icons.Rounded.Key,
                        text = "尚未配置 Session Token，点击前往设置",
                        accent = StateAccent,
                        onClick = onOpenSettings,
                    )
                }
            } else if (error != null) {
                item {
                    LoginNoticeBar(
                        icon = Icons.Rounded.ErrorOutline,
                        text = "查分失败：$error（点击重试）",
                        accent = StateDanger,
                        onClick = viewModel::query,
                    )
                }
            }

            item {
                BilimaxActionGrid(
                    result = result,
                    hasToken = hasToken,
                    liquidGlass = liquidGlass,
                    hasBackground = hasBackground,
                    backdrop = backdrop,
                    onQuery = viewModel::query,
                    onLogin = viewModel::openTapTapLogin,
                )
            }

            if (result != null) {
                item {
                    RksTrendCard(
                        result = result,
                        liquidGlass = liquidGlass,
                        hasBackground = hasBackground,
                        backdrop = backdrop,
                    )
                }
            }

            item {
                GlassBarButton(
                    icon = Icons.Rounded.Calculate,
                    label = "计算规则",
                    accent = StateAccent,
                    onClick = onOpenRules,
                    glass = liquidGlass,
                    backdrop = backdrop,
                )
            }
            item {
                GlassBarButton(
                    icon = Icons.Rounded.Insights,
                    label = "成绩概览",
                    accent = StatePurple,
                    onClick = onOpenOverview,
                    glass = liquidGlass,
                    backdrop = backdrop,
                )
            }
        }
    }
}

@Composable
private fun HeroRow(
    viewModel: AppViewModel,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
) {
    val result = viewModel.result
    val glassCards = liquidGlass && GlassCapabilities.canRefract &&
        GlassSceneState.isEnabled(GlassScene.HOME_CARDS)
    HomeHeroCard(
        result = result,
        querying = viewModel.querying,
        liquidGlass = glassCards,
        hasBackground = hasBackground,
        backdrop = backdrop,
        onClick = viewModel::query,
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
    )
}

@Composable
private fun HomeHeroCard(
    result: QueryResult?,
    querying: Boolean,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = LocalAppUiColors.current
    val content: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = Icons.Rounded.Leaderboard,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 26.dp, y = 30.dp)
                    .size(152.dp),
                tint = if (ui.isDark) {
                    Color.White.copy(alpha = 0.12f)
                } else {
                    ui.accent.copy(alpha = 0.18f)
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                result?.let {
                    PlayerAvatar(
                        avatarId = it.avatar,
                        playerName = it.playerName,
                        size = 44.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = result?.playerName ?: "TAP TO QUERY",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = ui.heroSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            querying -> "正在从 TapTap 拉取云存档…"
                            result != null -> "更新于 ${result.updatedAt}"
                            else -> "点击立即查分 · 读取 TapTap 云存档"
                        },
                        fontSize = 11.sp,
                        color = ui.heroSecondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Bottom)
                        .padding(start = 12.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    if (result != null && result.challengeModeRank > 0) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "CLG MOD",
                                modifier = Modifier.padding(end = 4.dp),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                color = ui.heroSecondaryText,
                            )
                            ChallengeBadge(result.challengeModeRank, numberColor = Color.White)
                        }
                    }
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = "RKS",
                            modifier = Modifier.padding(bottom = 5.dp),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            color = ui.heroSecondaryText,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (querying) "···" else result?.let { formatRks(it.rankingScore) } ?: "--",
                            fontSize = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ui.heroText,
                            maxLines = 1,
                        )
                    }
                }
            }
            Text(
                text = "存档信息",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = ui.heroSecondaryText,
            )
        }
    }
    if (liquidGlass) {
        GlassSurface(
            accent = ui.accent,
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            shape = RoundedRectangle(22.dp),
            pressedScale = 1.02f,
            tintAlpha = 0.18f,
            borderAlpha = 0.26f,
        ) {
            content()
        }
        return
    }
    Card(
        modifier = modifier,
        colors = CardColors(color = ui.heroColor, contentColor = ui.heroText),
        cornerRadius = 22.dp,
        onClick = onClick,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        content()
    }
}

@Composable
private fun BilimaxActionGrid(
    result: QueryResult?,
    hasToken: Boolean,
    liquidGlass: Boolean,
    hasBackground: Boolean,
    backdrop: Backdrop,
    onQuery: () -> Unit,
    onLogin: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val side = (maxWidth - 12.dp) / 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(side),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SquareStatusCard(
                title = "云存档",
                statusText = if (hasToken) "已配置" else "未配置",
                detail = if (hasToken) "点击重新扫码登录" else "点击扫码登录",
                secondaryText = result?.updatedAt ?: "TapTap 账号",
                accent = if (hasToken) StateSuccess else StateDanger,
                backgroundIcon = if (hasToken) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                onClick = onLogin,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                glass = liquidGlass,
                hasBackground = hasBackground,
                backdrop = backdrop,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HomeInfoRow(
                    title = "Best 30",
                    value = result?.let { formatRks4(it.best30Average) } ?: "--",
                    accent = StatePurple,
                    icon = Icons.Rounded.Leaderboard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    hasBackground = hasBackground,
                )
                HomeInfoRow(
                    title = "已游玩",
                    value = result?.let { "${it.playedCount} · AP ${it.phiCount}" } ?: "--",
                    accent = StateCyan,
                    icon = Icons.Rounded.SportsEsports,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    hasBackground = hasBackground,
                )
                HomeInfoRow(
                    title = "数据",
                    value = formatData(result?.money),
                    accent = StateSuccess,
                    icon = Icons.Rounded.Storage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    hasBackground = hasBackground,
                )
                HomeInfoRow(
                    title = "查分",
                    value = "立即",
                    accent = StateAccent,
                    icon = Icons.Rounded.Refresh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    hasBackground = hasBackground,
                    onClick = onQuery,
                )
            }
        }
    }
}

@Composable
private fun HomeInfoRow(
    title: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    hasBackground: Boolean,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (hasBackground) {
                    MiuixTheme.colorScheme.surface.copy(alpha = 0.72f)
                } else {
                    accent.copy(alpha = 0.10f)
                },
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = title,
            fontSize = 10.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatData(money: List<Int>?): String {
    if (money == null || money.size < 5) return "--"
    val units = listOf("KiB", "MiB", "GiB", "TiB", "PiB")
    val parts = money.indices
        .filter { money[it] > 0 }
        .map { "${money[it]} ${units[it]}" }
    return if (parts.isEmpty()) "0 KiB" else parts.reversed().take(2).joinToString(" ")
}
