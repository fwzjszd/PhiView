package com.phigros.query.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phigros.query.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val SplashBackground = Color(0xFF0B0F14)
private val SplashCyan = Color(0xFF6FE8FF)
private val SplashWord = "Phi-Query"
private val LogoFont = FontFamily(Font(R.font.michroma))

/**
 * Cold-start splash: a dark mask with a glowing "Phi-Query" wordmark on top.
 * When it finishes, the mask tears open from the centre and reveals the UI below.
 */
@Composable
fun PhiQuerySplash(onFinished: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    val wordAlpha = remember { Animatable(0f) }
    val wordScale = remember { Animatable(0.94f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val glowRadius = with(LocalDensity.current) { 300.dp.toPx() }
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val logoSize = (screenWidth * 0.105f).coerceIn(26f, 42f).sp
    var exiting by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun playExit() {
        coroutineScope {
            launch {
                wordScale.animateTo(0.88f, tween(220, easing = LinearOutSlowInEasing))
            }
            launch {
                wordAlpha.animateTo(0f, tween(200, easing = LinearOutSlowInEasing))
            }
            launch {
                subtitleAlpha.animateTo(0f, tween(160, easing = LinearOutSlowInEasing))
            }
            launch {
                reveal.animateTo(1f, tween(560, easing = LinearOutSlowInEasing))
            }
            delay(580)
        }
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    LaunchedEffect(Unit) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            if (!finished) {
                finished = true
                onFinished()
            }
            return@LaunchedEffect
        }
        launch { wordAlpha.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
        launch { wordScale.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
        launch {
            delay(420)
            subtitleAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
        delay(1450)
        if (!exiting) {
            exiting = true
            playExit()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    if (!exiting) {
                        exiting = true
                        scope.launch { playExit() }
                    }
                }
            },
    ) {
        // Cyan glow under the mask; only visible through the opening hole.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(SplashCyan.copy(alpha = 0.20f), Color.Transparent),
                        radius = glowRadius,
                    ),
                )
                .graphicsLayer { alpha = wordAlpha.value },
        )

        // Dark mask with the irregular opening.
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    val progress = reveal.value
                    if (progress <= 0f) {
                        drawContent()
                    } else if (progress < 1f) {
                        val maxRadius = hypot(size.width, size.height) / 2f
                        val radius = maxRadius * progress
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val hole = splashBlob(center, radius)
                        clipPath(hole, ClipOp.Difference) {
                            this@drawWithContent.drawContent()
                        }
                        val glowEdge = radius + 90.dp.toPx()
                        drawCircle(
                            brush = Brush.radialGradient(
                                *arrayOf(
                                    0f to Color.Transparent,
                                    (radius / glowEdge).coerceIn(0f, 0.98f) to
                                        SplashCyan.copy(alpha = 0.5f * (1f - progress)),
                                    1f to Color.Transparent,
                                ),
                                center = center,
                                radius = glowEdge,
                            ),
                            radius = glowEdge,
                            center = center,
                        )
                    }
                }
                .background(SplashBackground),
        )

        // Wordmark + tap prompt.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    alpha = wordAlpha.value
                    scaleX = wordScale.value
                    scaleY = wordScale.value
                },
                contentAlignment = Alignment.Center,
            ) {
                LogoLayer(
                    logoSize = logoSize,
                    color = SplashCyan.copy(alpha = 0.36f),
                    shadowBlur = 30f,
                )
                LogoLayer(
                    logoSize = logoSize,
                    color = SplashCyan.copy(alpha = 0.62f),
                    shadowBlur = 16f,
                )
                LogoLayer(
                    logoSize = logoSize,
                    color = Color.White,
                    shadowBlur = 9f,
                )
            }
            Spacer(Modifier.height(18.dp))
            BasicText(
                text = "点击屏幕开始",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.72f * subtitleAlpha.value),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.9.sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@Composable
private fun LogoLayer(logoSize: androidx.compose.ui.unit.TextUnit, color: Color, shadowBlur: Float) {
    BasicText(
        text = SplashWord,
        style = TextStyle(
            color = color,
            fontSize = logoSize,
            fontFamily = LogoFont,
            letterSpacing = 1.sp,
            shadow = Shadow(
                color = SplashCyan.copy(alpha = 0.95f),
                offset = Offset.Zero,
                blurRadius = shadowBlur,
            ),
        ),
    )
}

// Irregular three-lobed opening path, matching the torn mask effect.
private fun splashBlob(center: Offset, radius: Float): Path {
    val path = Path()
    if (radius <= 0f) return path
    val segments = 60
    for (index in 0 until segments) {
        val angle = index / segments.toFloat() * 2f * PI.toFloat()
        val wobble = 1f + 0.045f * sin(angle * 3f)
        val distance = radius * wobble
        val x = center.x + distance * cos(angle)
        val y = center.y + distance * sin(angle)
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
