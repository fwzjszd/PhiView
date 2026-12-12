package com.phigros.query.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.phigros.query.AppViewModel
import com.phigros.query.BuildConfig
import com.phigros.query.data.UpdateInfo
import com.phigros.query.data.UpdateState
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun UpdateDialog(viewModel: AppViewModel) {
    val state = viewModel.updateState
    if (state is UpdateState.Hidden) return

    Dialog(
        onDismissRequest = { viewModel.dismissUpdate() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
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
                    when (state) {
                        is UpdateState.Checking -> {
                            DialogHeader("检查更新", "正在连接 GitHub…", viewModel::dismissUpdate)
                            Spacer(Modifier.height(18.dp))
                            Text(
                                "正在检查最新版本，请稍候…",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        is UpdateState.UpToDate -> {
                            DialogHeader("已是最新版本", null, viewModel::dismissUpdate)
                            Spacer(Modifier.height(18.dp))
                            Text(
                                "当前版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) 已是最新，无需更新。",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = viewModel::dismissUpdate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                            ) {
                                Text("知道了", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        is UpdateState.Failed -> {
                            DialogHeader("更新失败", null, viewModel::dismissUpdate)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                state.message,
                                fontSize = 13.sp,
                                color = StateDanger,
                            )
                            Spacer(Modifier.height(20.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = viewModel::dismissUpdate,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp),
                                    colors = secondaryButtonColors(),
                                ) {
                                    Text("关闭", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                                Button(
                                    onClick = {
                                        viewModel.dismissUpdate()
                                        viewModel.checkForUpdate()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp),
                                ) {
                                    Text("重试", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        is UpdateState.Available -> {
                            NewVersionContent(
                                info = state.info,
                                status = null,
                                progress = null,
                                primaryLabel = "下载更新",
                                primaryAction = viewModel::downloadUpdate,
                                secondaryLabel = "忽略更新",
                                secondaryAction = viewModel::ignoreUpdate,
                                onClose = viewModel::dismissUpdate,
                            )
                        }

                        is UpdateState.Downloading -> {
                            NewVersionContent(
                                info = state.info,
                                status = "正在下载 · ${(state.progress * 100).toInt()}%",
                                progress = state.progress,
                                primaryLabel = "下载中",
                                primaryAction = null,
                                secondaryLabel = "取消下载",
                                secondaryAction = viewModel::dismissUpdate,
                                onClose = viewModel::dismissUpdate,
                            )
                        }

                        is UpdateState.Ready -> {
                            NewVersionContent(
                                info = state.info,
                                status = "下载完成，可以安装\n签名校验已通过",
                                progress = 1f,
                                primaryLabel = "安装更新",
                                primaryAction = viewModel::installUpdate,
                                secondaryLabel = "稍后",
                                secondaryAction = viewModel::dismissUpdate,
                                onClose = viewModel::dismissUpdate,
                            )
                        }

                        UpdateState.Hidden -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogHeader(title: String, subtitle: String?, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable { onClose() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun NewVersionContent(
    info: UpdateInfo,
    status: String?,
    progress: Float?,
    primaryLabel: String,
    primaryAction: (() -> Unit)?,
    secondaryLabel: String,
    secondaryAction: () -> Unit,
    onClose: () -> Unit,
) {
    DialogHeader("发现新版本", "版本 ${info.versionName} (${info.versionCode})", onClose)
    Spacer(Modifier.height(14.dp))

    if (status != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(StateAccent.copy(alpha = 0.12f))
                .padding(14.dp),
        ) {
            Text(
                status,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = StateAccent,
            )
            if (progress != null) {
                Spacer(Modifier.height(10.dp))
                ProgressBar(progress)
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    VersionBox(info)
    Spacer(Modifier.height(16.dp))

    Text(
        "本次更新",
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = MiuixTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(6.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 210.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            "${info.versionName} (${info.versionCode})  ${info.publishedAt}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            info.changelog.trim(),
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.78f),
        )
    }

    Spacer(Modifier.height(18.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = secondaryAction,
            modifier = Modifier
                .weight(1f)
                .height(46.dp),
            colors = secondaryButtonColors(),
        ) {
            Text(secondaryLabel, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        if (primaryAction != null) {
            Button(
                onClick = primaryAction,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
            ) {
                Text(primaryLabel, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    primaryLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                )
            }
        }
    }
}

@Composable
private fun VersionBox(info: UpdateInfo) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(14.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(
                    "当前版本",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "更新至",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${info.versionName} (${info.versionCode})",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StateAccent,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "安装包",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                info.apkName,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProgressBar(progress: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(StateAccent),
        )
    }
}

@Composable
private fun secondaryButtonColors() = ButtonDefaults.buttonColors(
    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
    contentColor = MiuixTheme.colorScheme.onSurface,
)
