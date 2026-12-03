package com.phigros.query.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val AgreementBackground = Color(0xFF0B0F14)
private val AgreementAccent = Color(0xFF6FE8FF)

private val agreementSections = listOf(
    "1. 非官方工具" to
        "本项目由个人开发，与 Pigeon Games、TapTap 及其关联公司没有任何隶属、授权或合作关系。" +
        "应用内所有成绩与分析结果仅供参考，最终数据请以 Phigros 游戏内显示为准。",
    "2. 数据来源与账号授权" to
        "使用扫码登录即表示你本人授权本应用读取该 TapTap 账号下的 Phigros 云存档。" +
        "登录凭证（Session Token）仅保存在本机应用私有目录，不会上传到任何第三方服务器；" +
        "本应用不读取、不存储他人的账号或成绩数据。",
    "3. 第三方服务" to
        "登录、云存档读取与版本检查依赖 TapTap、GitHub 等第三方服务提供的接口。" +
        "这些服务可能调整、限流或中断，因此本应用不保证服务的连续性、及时性与数据完全准确。",
    "4. 使用风险" to
        "因使用本工具导致的账号异常、数据偏差、设备问题或其他任何后果，由使用者自行承担。" +
        "请勿将本工具用于商业用途、代打、账号交易，或任何破坏游戏公平性与他人权益的行为。",
    "5. 隐私说明" to
        "本应用不收集真实姓名、手机号等个人身份信息，不包含广告或第三方统计 SDK。" +
        "除登录、读取存档和检查更新所必需的请求外，不会主动向外部上传数据；" +
        "卸载应用会清除本地设置与登录凭证。",
    "6. 知识产权" to
        "Phigros 的名称、曲绘、谱面数据、字体及相关素材版权归 Pigeon Games 及各自权利人所有。" +
        "本项目仅用于个人学习与技术交流，非商业用途；如权利人提出异议，将及时停止相关资源的提供。",
    "7. 条款更新" to
        "本协议可能随功能调整而更新，更新后继续使用即视为接受新条款。" +
        "如你不同意本协议的任何内容，请退出应用并卸载。",
)

/**
 * First-launch disclaimer. The confirm button stays disabled for 10 seconds
 * after the splash is gone, so the terms cannot be accepted instantly.
 */
@Composable
fun AgreementScreen(
    active: Boolean,
    onAccept: () -> Unit,
    readOnly: Boolean = false,
) {
    var remaining by rememberSaveable { mutableStateOf(if (readOnly) 0 else 10) }
    LaunchedEffect(active, readOnly) {
        if (readOnly || !active) return@LaunchedEffect
        while (remaining > 0) {
            delay(1000)
            remaining -= 1
        }
    }
    val enabled = remaining == 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AgreementBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(26.dp))
        BasicText(
            text = "用户协议与免责声明",
            style = TextStyle(
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Spacer(Modifier.height(6.dp))
        BasicText(
            text = "首次使用前请阅读并同意以下条款",
            style = TextStyle(
                color = Color.White.copy(alpha = 0.60f),
                fontSize = 12.sp,
            ),
        )
        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            agreementSections.forEach { (title, body) ->
                Spacer(Modifier.height(16.dp))
                BasicText(
                    text = title,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = body,
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                    ),
                )
            }
            Spacer(Modifier.height(18.dp))
            BasicText(
                text = "最后更新：2026-12-03",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.38f),
                    fontSize = 11.sp,
                ),
            )
            Spacer(Modifier.height(18.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(if (enabled) AgreementAccent else Color.White.copy(alpha = 0.10f))
                .clickable(enabled = enabled) { onAccept() },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = when {
                    readOnly -> "返回"
                    enabled -> "确认并进入应用"
                    else -> "确认（${remaining}s）"
                },
                style = TextStyle(
                    color = if (enabled) Color(0xFF06222A) else Color.White.copy(alpha = 0.45f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = when {
                readOnly -> "本协议仅用于说明功能与免责事项"
                enabled -> "点击即表示你已阅读并同意上述条款"
                else -> "请阅读条款，计时结束后即可确认"
            },
            style = TextStyle(
                color = Color.White.copy(alpha = 0.38f),
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
    }
}
