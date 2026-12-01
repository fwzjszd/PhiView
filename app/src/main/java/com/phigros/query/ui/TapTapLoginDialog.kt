package com.phigros.query.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.phigros.query.AppViewModel
import com.phigros.query.data.generateQrBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * TapTap scan-to-login dialog. The QR code is fetched from TapTap's device-code
 * endpoint and the app polls until the user confirms in the TapTap app.
 */
@Composable
fun TapTapLoginDialog(viewModel: AppViewModel) {
    if (!viewModel.loginDialogVisible) return
    val ui = LocalAppUiColors.current
    val qrUrl = viewModel.loginQrUrl

    Dialog(
        onDismissRequest = viewModel::closeTapTapLogin,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                colors = CardColors(
                    color = MiuixTheme.colorScheme.surface,
                    contentColor = MiuixTheme.colorScheme.onSurface,
                ),
                cornerRadius = 24.dp,
                insideMargin = PaddingValues(20.dp),
            ) {
                Text(
                    text = "TapTap 扫码登录",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ui.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "使用 TapTap App 扫码并确认，即可自动获取 ${
                        if (viewModel.settings.globalServer) "国际服" else "国服"
                    } Session Token。",
                    fontSize = 12.sp,
                    color = ui.secondaryText,
                )
                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(244.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .background(Color.White, RoundedCornerShape(16.dp))
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (qrUrl != null) {
                            val bitmap by produceState<android.graphics.Bitmap?>(null, qrUrl) {
                                value = withContext(Dispatchers.Default) {
                                    generateQrBitmap(qrUrl, 720)
                                }
                            }
                            val image = bitmap
                            if (image != null) {
                                Image(
                                    bitmap = image.asImageBitmap(),
                                    contentDescription = "TapTap 登录二维码",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                )
                            } else {
                                Text(
                                    text = "二维码生成失败，请刷新",
                                    fontSize = 12.sp,
                                    color = Color(0xFF666666),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            Text(
                                text = if (viewModel.loginFailed) "二维码获取失败" else "正在生成二维码…",
                                fontSize = 12.sp,
                                color = Color(0xFF666666),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = viewModel.loginStatus,
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = when {
                        viewModel.loginFailed -> ui.danger
                        viewModel.loginScanned -> ui.success
                        else -> ui.accent
                    },
                    textAlign = TextAlign.Center,
                )
                if (viewModel.loginUserCode.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "也可在 TapTap 设备授权页输入代码 ${viewModel.loginUserCode}",
                        modifier = Modifier.fillMaxWidth(),
                        fontSize = 11.sp,
                        color = ui.secondaryText,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = viewModel::startTapTapLogin,
                        modifier = Modifier.weight(1f),
                        enabled = !viewModel.loginLoading,
                    ) {
                        Text(
                            text = if (viewModel.loginLoading) "获取中…" else "刷新二维码",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Button(
                        onClick = viewModel::closeTapTapLogin,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "关闭",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
