# BiliMax 开屏遮罩复刻指南

> 记录对象：手机端 APK（Jetpack Compose）的冷启动开屏。
> 源码位置：`BiliMax-APK-anim/app/src/main/java/moe/mcns/BiliMax/MainActivity.kt`。
> 手表端 RPK 没有这套开屏；本文只针对 Android/Compose 实现，同时给出跨平台复刻思路。
>
> 说明：本文代码按“单文件复刻”整理，`BiliMaxSplash` 等函数保留了原项目的 `private`。如果你把它们拆到单独的 `SplashDemo.kt` 并从 `MainActivity` 调用，请把需要跨文件访问的函数改成 `internal` 或去掉 `private`。

## 环境要求

- Android `minSdk 26+`（`ValueAnimator.areAnimatorsEnabled()` 需要 API 26）。
- Jetpack Compose；原项目使用 Compose BOM `2026.06.01`。
- 不需要图片资源、第三方库或自定义字体，全部用系统字体和 Canvas 绘制。
- 开屏只用硬编码颜色和系统字体，不依赖 Miuix/Material 主题；放在 `MiuixTheme` 里或纯 Compose 里都能跑。

---

## 1. 效果概述

冷启动时先铺一层近黑深蓝遮罩，中央逐字浮出 `BilimaxSync` 字标和中文副标题；停留约 1.4 秒后，遮罩从屏幕中心以**不规则三瓣圆洞**向外撕开，洞口边缘带暖色光晕，字标同步缩小、淡出，最终露出下面的首页或首次启动引导页。

一句话拆解：

```text
深色底 + 逐字字标 + 中心不规则洞口裁切 + 洞口暖色边缘光 + 字标缩小淡出
```

视觉分层（从下到上）：

```text
┌──────────────────────────────────────┐
│ 3. 字标层  BilimaxSync + 副标题       │  ← 最上层
│ 2. 遮罩层  深色背景 + 洞口 + 边缘光晕  │  ← 中间层，负责“撕开”
│ 1. 背景暖光  径向渐变                  │  ← 透过洞口可见
│ 0. 应用内容  首页 / 引导页              │  ← 最底层
└──────────────────────────────────────┘
```

> 关键点：开屏不是一个简单的 `alpha` 淡出，而是用 `drawWithContent + clipPath(ClipOp.Difference)` 在深色遮罩上“挖洞”。洞内不画遮罩，所以能透出下面的背景暖光和应用内容。

---

## 2. 参数速查表

### 2.1 文案与颜色

| 参数 | 原值 | 说明 |
|---|---|---|
| 字标 | `BilimaxSync` | 11 个字符；`Bili` 和 `Sync` 用品牌蓝，`max` 用白色 |
| 首次启动副标题 | `Bilimax助手` | 未完成引导时显示 |
| 再次启动副标题 | `欢迎回来` | 已完成引导时显示 |
| 遮罩底色 | `#0B0F14` | 近黑深蓝，固定不随主题变化 |
| 品牌蓝 | `#4C8DFF` | 字标两端颜色、可选蓝色光晕 |
| 洞口暖光 | `#FFB067` | 暖橙色；如果项目要求纯蓝主题，可换成 `#4C8DFF` 或 `#6EA8FF` |

### 2.2 字标与副标题

| 参数 | 原值 | 说明 |
|---|---|---|
| 字标字号 | `40.sp` | `FontWeight.SemiBold` |
| 字标字重 | `SemiBold` | |
| 字标逐字起始延迟 | `120ms` | `playWordmarkIn` 开头 `delay(120)` |
| 字标逐字间隔 | `50ms` | 第 `i` 个字母再延迟 `i * 50ms` |
| 字标逐字时长 | `480ms` | `FastOutSlowInEasing` |
| 字标 Y 位移 | `18dp` | 从 `(1-t)*18dp` 到 0 |
| 字标 X 展开距离 | `8dp × 索引差` | 初始 `spread=1` 时向两侧展开 |
| 字标缩放 | `0.92 → 1.0` | 每个字母独立缩放 |
| 字距收拢时长 | `600ms` | `spread: 1 → 0`，`FastOutSlowInEasing` |
| 副标题字号 | `13.sp` | `FontWeight.Medium` |
| 副标题颜色 | `White 72%` | `Color.White.copy(alpha = 0.72f)` |
| 副标题字距 | `0.9.sp` | |
| 副标题逐字起始延迟 | `300ms` | 在 `playWordmarkIn` 的 `delay(120)` 之后再等 300ms；第 `i` 个字再延迟 `i * 30ms` |
| 副标题逐字时长 | `320ms` | `FastOutSlowInEasing` |
| 副标题 Y 位移 | `10dp` | 从 `(1-t)*10dp` 到 0 |
| 副标题缩放 | `0.94 → 1.0` | |
| 字标与副标题间距 | `15dp` | `Spacer(Modifier.height(15.dp))` |

### 2.3 开屏时间轴

| 时间 | 事件 |
|---|---|
| `0ms` | 开屏进入组合；字标 `alpha=0`，`spread=1` |
| `120ms` | 字标逐字入场开始 |
| `120 + i×50ms` | 第 `i` 个字母开始，持续 `480ms` |
| `420 + i×30ms` | 第 `i` 个副标题字开始（120ms 起奏 + 300ms），持续 `320ms` |
| `720ms` | `playWordmarkIn` 返回（`spread` 收拢完成；最后一个字母约在 `1100ms` 落位） |
| `1420ms` | 定格等待 `700ms` 结束，开始退场 |
| `1420ms` | 字标缩放到 `0.86`（220ms） + 遮罩洞口 `reveal: 0→1`（560ms） |
| `1500ms` | 字标整体 `alpha` 开始淡出（180ms） |
| `1680ms` | 字标淡出完成 |
| `1980ms` | 洞口完全展开（`reveal=1`） |
| `2000ms` | `onFinished()`，移除开屏 |

> 时间轴是“从开屏组合开始”计算的近似值。`playWordmarkIn` 只等待 `spread` 动画，不等待每个字母的 `launch`，所以 700ms 定格等待是从 720ms 开始算的。

### 2.4 遮罩与洞口

| 参数 | 原值 | 说明 |
|---|---|---|
| 洞口最大半径 | `hypot(width, height) / 2` | 屏幕对角线的一半（像素），保证能覆盖最远角 |
| 洞口进度 | `reveal: 0 → 1` | `Animatable(0f)` |
| 洞口展开时长 | `560ms` | `LinearOutSlowInEasing` |
| 洞口多边形分段 | `60` | 60 段折线近似圆 |
| 洞口起伏幅度 | `4.5%` | `1f + 0.045f * sin(angle * 3f)` |
| 洞口瓣数 | `3` | `sin(3θ)`，形成三瓣轻微起伏 |
| 边缘光晕外扩 | `90dp` | `glowEdge = radius + 90.dp.toPx()` |
| 边缘光晕透明度 | `0.5 × (1 - progress)` | 随洞口展开淡出 |
| 背景暖光半径 | `260dp` | 全屏径向渐变 |
| 背景暖光透明度 | `0.18` | 再乘以字标字母平均 `alpha` |
| 遮罩裁切方式 | `ClipOp.Difference` | 画“除了洞口以外”的区域 |
| 减少动画 | `ValueAnimator.areAnimatorsEnabled()` | 系统关闭动画时直接结束，不空等 |

### 2.5 调参速查

| 想要的效果 | 调整方式 |
|---|---|
| 开屏更短 | `delay(700)` 降到 `300~500ms`；或缩短 `revealDuration` |
| 开屏更长 | `delay(700)` 提高到 `900~1200ms` |
| 洞口边缘更“撕裂” | `blobWobble` 从 `0.045` 提到 `0.07~0.10`；或 `sin(angle * 3f)` 改成 `5f` |
| 洞口展开更慢 | `revealDuration` 从 `560ms` 提到 `700~900ms` |
| 洞口光晕更强 | 背景暖光 `0.18` 提到 `0.25`；边缘光 `0.5` 提到 `0.7` |
| 字标入场更快 | 逐字时长 `480ms` 降到 `360ms`；间隔 `50ms` 降到 `35ms` |
| 字标入场更慢 | 逐字时长 `480ms` 提到 `600ms`；间隔 `50ms` 提到 `65ms` |
| 字标停留更久 | `delay(700)` 提高；或把 `holdAfterWordmarkIn` 单独抽成参数 |
| 不要暖橙光 | `SplashGlow` 改成 `SplashBlue` 或 `#6EA8FF` |

---

## 3. 完整 Compose 代码

下面是一份可以直接放进单文件 `SplashDemo.kt` 的实现。包名按你的项目改。

原实现函数索引：

| 原函数 | 本文对应 | 作用 |
|---|---|---|
| `BiliMaxSplash` | 3.6 | 开屏根组合、遮罩、洞口、时间轴 |
| `BiliMaxWordmark` / `BiliMaxWordmarkBlock` | 3.4 | 字标与副标题逐字渲染 |
| `rememberWordmarkAnim` | 3.3 | 为每个字母创建 `Animatable` |
| `playWordmarkIn` | 3.5 | 入场：逐字浮现 + 字距收拢 |
| `playOut` | 3.5 | 引导页出场：倒放散开 |
| `splashBlob` | 3.6 | 生成不规则三瓣洞口路径 |

### 3.1 导入

```kotlin
package com.example.splash

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
```

### 3.2 常量与颜色

```kotlin
private const val SPLASH_WORD = "BilimaxSync"
private const val SPLASH_SUBTITLE = "Bilimax助手"
private const val SPLASH_SUBTITLE_RETURNING = "欢迎回来"

private val SplashBackground = Color(0xFF0B0F14)
private val SplashGlow = Color(0xFFFFB067)
private val SplashBlue = Color(0xFF4C8DFF)

// "Bili" 与 "Sync" 用品牌蓝，中间 "max" 保持白色
private fun splashLetterColor(index: Int): Color =
    if (index < 4 || index >= SPLASH_WORD.length - 4) SplashBlue else Color.White
```

### 3.3 字标动画状态

```kotlin
private class WordmarkAnim(
    val letters: List<Animatable<Float, AnimationVector1D>>,
    val subLetters: List<Animatable<Float, AnimationVector1D>>,
    val spread: Animatable<Float, AnimationVector1D>,
    val scale: Animatable<Float, AnimationVector1D>,
    val alpha: Animatable<Float, AnimationVector1D>
)

@Composable
private fun rememberWordmarkAnim(
    shown: Boolean = false,
    subtitle: String = SPLASH_SUBTITLE
): WordmarkAnim = remember(subtitle) {
    WordmarkAnim(
        letters = List(SPLASH_WORD.length) { Animatable(if (shown) 1f else 0f) },
        subLetters = List(subtitle.length) { Animatable(if (shown) 1f else 0f) },
        spread = Animatable(if (shown) 0f else 1f),
        scale = Animatable(1f),
        alpha = Animatable(1f)
    )
}
```

### 3.4 字标渲染

```kotlin
@Composable
private fun BiliMaxWordmark(
    anim: WordmarkAnim,
    modifier: Modifier = Modifier.fillMaxSize(),
    fontSize: TextUnit = 40.sp
) {
    Row(
        modifier.graphicsLayer { alpha = anim.alpha.value },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SPLASH_WORD.forEachIndexed { index, char ->
            BasicText(
                text = char.toString(),
                style = TextStyle(
                    color = splashLetterColor(index),
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier.graphicsLayer {
                    // 动画值在绘制阶段读取：不触发重组，也不逐帧重建 RenderEffect
                    val t = anim.letters[index].value
                    alpha = t
                    translationY = (1f - t) * 18.dp.toPx()
                    translationX =
                        (index - (SPLASH_WORD.length - 1) / 2f) * anim.spread.value * 8.dp.toPx()
                    val s = (0.92f + 0.08f * t) * anim.scale.value
                    scaleX = s
                    scaleY = s
                }
            )
        }
    }
}

@Composable
private fun BiliMaxWordmarkBlock(
    anim: WordmarkAnim,
    modifier: Modifier = Modifier.fillMaxSize(),
    subtitle: String = SPLASH_SUBTITLE
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BiliMaxWordmark(anim, Modifier.fillMaxWidth())
        Spacer(Modifier.height(15.dp))
        Row(
            Modifier.graphicsLayer { alpha = anim.alpha.value },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            subtitle.forEachIndexed { index, char ->
                BasicText(
                    text = char.toString(),
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.9.sp
                    ),
                    modifier = Modifier.graphicsLayer {
                        val t = anim.subLetters[index].value
                        alpha = t
                        translationY = (1f - t) * 10.dp.toPx()
                        val s = (0.94f + 0.06f * t) * anim.scale.value
                        scaleX = s
                        scaleY = s
                    }
                )
            }
        }
    }
}
```

### 3.5 入场 / 出场动画

```kotlin
/** 入场：120ms 起奏，逐字母间隔 50ms、480ms 浮现，同时字距在 600ms 内收拢 */
private suspend fun CoroutineScope.playWordmarkIn(anim: WordmarkAnim) {
    delay(120)
    anim.letters.forEachIndexed { index, letter ->
        launch {
            delay(index * 50L)
            letter.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        }
    }
    // 副标题沿用同一套逐字错峰浮现的节奏，稍晚一点起奏
    anim.subLetters.forEachIndexed { index, letter ->
        launch {
            delay(300L + index * 30L)
            letter.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
        }
    }
    anim.spread.animateTo(0f, tween(durationMillis = 600, easing = FastOutSlowInEasing))
}

/** 出场倒放：字距重新拉开、整体缩小淡出，字母自右向左逐个散掉（引导页用） */
private suspend fun WordmarkAnim.playOut() = coroutineScope {
    launch { spread.animateTo(1f, tween(durationMillis = 460, easing = FastOutSlowInEasing)) }
    launch { scale.animateTo(0.9f, tween(durationMillis = 380, easing = LinearOutSlowInEasing)) }
    launch {
        delay(90)
        alpha.animateTo(0f, tween(durationMillis = 220, easing = LinearOutSlowInEasing))
    }
    letters.indices.reversed().forEachIndexed { order, index ->
        launch {
            delay(order * 32L)
            letters[index].animateTo(0f, tween(durationMillis = 260, easing = LinearOutSlowInEasing))
        }
    }
    subLetters.indices.reversed().forEachIndexed { order, index ->
        launch {
            delay(order * 24L)
            subLetters[index].animateTo(0f, tween(durationMillis = 220, easing = LinearOutSlowInEasing))
        }
    }
}

/** 无动画环境下的定格态 */
private suspend fun WordmarkAnim.snapToShown() {
    letters.forEach { it.snapTo(1f) }
    subLetters.forEach { it.snapTo(1f) }
    spread.snapTo(0f)
    scale.snapTo(1f)
    alpha.snapTo(1f)
}
```

### 3.6 开屏与遮罩

```kotlin
@Composable
private fun BiliMaxSplash(
    onFinished: () -> Unit,
    subtitle: String = SPLASH_SUBTITLE
) {
    val wordmark = rememberWordmarkAnim(subtitle = subtitle)
    val reveal = remember { Animatable(0f) }
    val glowRadius = with(LocalDensity.current) { 260.dp.toPx() }

    LaunchedEffect(Unit) {
        // 系统关闭动画时（时长缩放为 0 或无障碍设置）直接跳过，避免用户空等
        if (!ValueAnimator.areAnimatorsEnabled()) {
            onFinished()
            return@LaunchedEffect
        }
        playWordmarkIn(wordmark)
        // 字标定格：逐字入场里最后一个字母约在 1.1s 落位，这里再等 700ms，
        // 让副标题完整可见约 300ms 后才开始退场
        delay(700)
        // 字标向内收缩淡出，同时深色遮罩从中心裂开露出首页
        launch { wordmark.scale.animateTo(0.86f, tween(durationMillis = 220, easing = LinearOutSlowInEasing)) }
        launch { reveal.animateTo(1f, tween(durationMillis = 560, easing = LinearOutSlowInEasing)) }
        delay(80)
        wordmark.alpha.animateTo(0f, tween(durationMillis = 180, easing = LinearOutSlowInEasing))
        delay(320)
        onFinished()
    }

    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        // 1) 背景暖光：随字标一起出现、一起隐去
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(SplashGlow.copy(alpha = 0.18f), Color.Transparent),
                        radius = glowRadius
                    )
                )
                .graphicsLayer {
                    // 在绘制阶段求平均，避免组合阶段逐帧重组，也不产生临时 List
                    var sum = 0f
                    wordmark.letters.forEach { sum += it.value }
                    alpha = sum / wordmark.letters.size * wordmark.alpha.value
                }
        )
        // 2) 深色遮罩：洞口展开时把首页让出来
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
                        // 洞口边缘的暖色光晕
                        val glowEdge = radius + 90.dp.toPx()
                        drawCircle(
                            brush = Brush.radialGradient(
                                *arrayOf(
                                    0f to Color.Transparent,
                                    (radius / glowEdge).coerceIn(0f, 0.98f) to
                                        SplashGlow.copy(alpha = 0.5f * (1f - progress)),
                                    1f to Color.Transparent
                                ),
                                center = center,
                                radius = glowEdge
                            ),
                            radius = glowEdge,
                            center = center
                        )
                    }
                }
                .background(SplashBackground)
        )
        // 3) 字标
        BiliMaxWordmarkBlock(wordmark, subtitle = subtitle)
    }
}

// 中心洞口的不规则圆形路径（三瓣轻微起伏，模拟参考视频的撕裂边缘）
private fun splashBlob(center: Offset, radius: Float): Path {
    val path = Path()
    if (radius <= 0f) return path
    val segments = 60
    for (i in 0 until segments) {
        val angle = i / segments.toFloat() * 2f * PI.toFloat()
        val wobble = 1f + 0.045f * sin(angle * 3f)
        val r = radius * wobble
        val x = center.x + r * cos(angle)
        val y = center.y + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
```

---

## 4. 接入方式

### 4.1 最小示例

```kotlin
@Composable
fun DemoScreen() {
    var showSplash by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize()) {
        // 你的应用内容：首页、引导页都可以
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF10141A))
        ) {
            BasicText(
                text = "Home",
                style = TextStyle(color = Color.White, fontSize = 24.sp),
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 开屏必须是根 Box 的最后一个子项，才能盖住应用内容
        if (showSplash) {
            BiliMaxSplash(
                onFinished = { showSplash = false },
                subtitle = "欢迎回来"
            )
        }
    }
}
```

### 4.2 冷启动底色：避免白屏闪一下

Compose 的第一帧出来之前，系统会先画 `windowBackground`。如果它是默认白色，冷启动会先闪一下白屏，再进入深色开屏。

原项目在 `res/values/themes.xml` 里把窗口底色设成和开屏完全一致的颜色：

```xml
<style name="Theme.BiliMaxCompanion" parent="android:Theme.Material.Light.NoActionBar">
    <item name="android:statusBarColor">@android:color/transparent</item>
    <item name="android:windowLightStatusBar">true</item>
    <item name="android:windowBackground">#FF0B0F14</item>
</style>
```

复刻时至少要做到：

```xml
<item name="android:windowBackground">#FF0B0F14</item>
```

`windowLightStatusBar` 按你的状态栏图标颜色设置：深色开屏上通常用浅色图标（`false`）；原项目设了 `true`，是因为它的状态栏/系统 UI 由 `enableEdgeToEdge` 和页面自己控制。不要盲目照抄这一项。

> Android 12+ 还会先画一层系统 SplashScreen（默认是应用图标 + `windowBackground`）。如果出现“系统图标 → Compose 开屏”的两段式，可以用 `androidx.core:core-splashscreen` 的 `installSplashScreen()` 把系统背景设成同一颜色，并保持到 Compose 第一帧。

### 4.3 接入 `MainActivity` 的冷启动分流

原项目的做法如下（省略了 `themeMode`、`fontColorMode` 等与开屏无关的参数）：

```kotlin
var onboarded by remember { mutableStateOf(AppPrefs.get(context).onboarded) }
// 仅冷启动播放启动页；旋转屏幕等重建不再重复播放
var splashVisible by remember { mutableStateOf(savedInstanceState == null) }

Box(Modifier.fillMaxSize()) {
    if (!onboarded) {
        OnboardingScreen(
            themeMode = themeMode,
            onThemeModeChange = { themeMode = it },
            onFinished = { onboarded = true }
        )
    } else {
        AppRoot(...)
    }

    if (splashVisible) {
        BiliMaxSplash(
            onFinished = { splashVisible = false },
            subtitle = if (onboarded) SPLASH_SUBTITLE_RETURNING else SPLASH_SUBTITLE
        )
    }
}
```

要点：

1. `splashVisible` 只在 `savedInstanceState == null` 时为 `true`，保证旋转屏幕、进程内重建不会重播。
2. 应用内容要**先组合**，开屏只是盖在上面；不能写成 `if (!splashVisible) AppContent()`，否则洞口后面是空的。
3. 首次启动时，下面的 `OnboardingScreen` 也会用自己的 `rememberWordmarkAnim` 播放同一套字标入场；两套动画参数一致，开屏淡出时能无缝交接。
4. 再次启动时，下面直接是首页，副标题换成“欢迎回来”。

### 4.4 如果不想让开屏拦截所有手势

原实现用 `clickable(indication = null) {}` 吃掉点击。若你发现滑动仍能穿透到底层，可以再加一层全屏 `pointerInput`：

```kotlin
// 需要额外 import：
// androidx.compose.ui.input.pointer.PointerEventPass
// androidx.compose.ui.input.pointer.pointerInput
Modifier
    .fillMaxSize()
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }
```

> 加了这层后，开屏期间所有触摸都会被消费；等 `onFinished()` 移除开屏后，底层才恢复交互。

---

## 5. 关键实现细节

### 5.1 为什么用 `drawWithContent + clipPath`，而不是 `alpha`

如果只是给深色遮罩做 `alpha: 1 → 0`，整个屏幕会均匀变亮，没有“从中心撕开”的方向感。
`drawWithContent` 允许先拿到遮罩自己的绘制内容（也就是那层深色背景），然后：

```kotlin
clipPath(hole, ClipOp.Difference) {
    this@drawWithContent.drawContent()
}
```

`ClipOp.Difference` 表示“画洞口以外的部分”，于是洞内完全透明，直接露出下面的应用内容。洞的形状由 `splashBlob()` 控制，所以能做到不规则、带起伏的撕裂边缘。

### 5.2 Modifier 顺序不能反

原代码是：

```kotlin
Modifier
    .fillMaxSize()
    .drawWithContent { ... }
    .background(SplashBackground)
```

`drawWithContent` 在外层，`background` 在内层；`drawContent()` 画出来的就是深色背景，然后被 `clipPath` 裁掉洞口。
如果写成：

```kotlin
Modifier
    .fillMaxSize()
    .background(SplashBackground)
    .drawWithContent { ... }
```

背景会画在裁切之外，洞口会被深色填满，看起来就像“没有洞”。这是复刻时最容易踩的坑。

### 5.3 洞口为什么要 60 段、三瓣起伏

`splashBlob()` 用 60 个点连成多边形：

```kotlin
val wobble = 1f + 0.045f * sin(angle * 3f)
```

- `60` 段：在手机屏幕上足够平滑，计算量也很小。
- `0.045`：半径 4.5% 的起伏，肉眼能看出“不是完美圆”，但不会变成明显的花瓣。
- `sin(angle * 3f)`：三瓣，模拟参考视频里不规则的撕裂边缘。
- 每个点都用 `radius * wobble`，所以洞口整体还是随 `reveal` 均匀放大，只是边缘略有起伏。

如果想让洞口更“撕裂”，可以把 `0.045` 提高到 `0.07~0.10`，或把 `3f` 改成 `5f`；但不要太高，否则边缘会出现明显尖角。

### 5.4 洞口边缘光晕

光晕不是单独一张图，而是用径向渐变画一个圆：

```kotlin
val glowEdge = radius + 90.dp.toPx()
drawCircle(
    brush = Brush.radialGradient(
        *arrayOf(
            0f to Color.Transparent,
            (radius / glowEdge).coerceIn(0f, 0.98f) to
                SplashGlow.copy(alpha = 0.5f * (1f - progress)),
            1f to Color.Transparent
        ),
        center = center,
        radius = glowEdge
    ),
    radius = glowEdge,
    center = center
)
```

- 中间色标的位置是 `radius / glowEdge`，也就是洞口边缘；这样暖光刚好贴在洞口上。
- `coerceIn(0f, 0.98f)` 防止色标跑到 `1f`，否则光晕会消失或出现硬边。
- 透明度 `0.5f * (1f - progress)` 随洞口展开淡出，避免开完后还留一圈橙色。
- 光晕是在 `clipPath` 之后画的，所以它会盖在遮罩上，形成“洞口边缘发光”的效果。

### 5.5 背景暖光与字标同步

背景暖光在遮罩下面，只有透过洞口才看得到。它的 `alpha` 不是固定值，而是：

```kotlin
var sum = 0f
wordmark.letters.forEach { sum += it.value }
alpha = sum / wordmark.letters.size * wordmark.alpha.value
```

也就是“所有字母进度的平均值 × 字标整体透明度”。这样暖光会跟着字标一起出现、一起消失，不会在字标已经没了之后还亮着。

### 5.6 字标逐字动画为什么不用 `Text`

`Text` 只能整体做动画；要每个字母独立错峰、独立位移，必须把字符串拆成单个字符，每个字符一个 `BasicText`，每个字符一个 `Animatable`。

原实现把动画值放在 `graphicsLayer` 的绘制阶段读取：

```kotlin
modifier = Modifier.graphicsLayer {
    val t = anim.letters[index].value
    alpha = t
    translationY = (1f - t) * 18.dp.toPx()
    // ...
}
```

`graphicsLayer` 的 lambda 在绘制阶段执行，不会因为动画值变化而触发重组，也不会每帧重建 `RenderEffect`。这是手环/低端机上很值得保留的写法。

代价是逐字符 `BasicText` 会失去整段文本的 kerning/连字；原版接受这个取舍。如果复刻时对字距要求很高，可以用 `TextMeasurer` 先测量整段文本，再按每个字符的测量位置绘制，但这会明显增加复杂度。

### 5.7 冷启动只播一次

```kotlin
var splashVisible by remember { mutableStateOf(savedInstanceState == null) }
```

- 冷启动：`savedInstanceState == null`，播放。
- 旋转屏幕/配置变更：`savedInstanceState != null`，不播放。
- 从后台回到前台：不会重新组合 `MainActivity`，也不会播放。

如果你用 `rememberSaveable` 存“是否已经播过”，也能达到同样效果，但要记得在 `onFinished` 里写回。

### 5.8 减少动画

```kotlin
if (!ValueAnimator.areAnimatorsEnabled()) {
    onFinished()
    return@LaunchedEffect
}
```

当系统“动画时长缩放”为 0，或用户开启“移除动画”时，直接结束开屏，避免用户对着静止画面等待 2 秒。
如果你希望这种场景下保留一个静态品牌页，可以改成：

```kotlin
if (!ValueAnimator.areAnimatorsEnabled()) {
    wordmark.snapToShown()
    delay(600)
    onFinished()
    return@LaunchedEffect
}
```

---

## 6. 跨平台复刻

这套效果不依赖 Compose 特有绘制能力，核心只有三件事：

1. 一个深色全屏遮罩；
2. 一个随时间增大的不规则多边形洞；
3. 用“遮罩减去洞”的方式裁切。

### 6.1 洞口多边形伪代码

```text
segments = 60
for i in 0..segments-1:
    angle = i / segments * 2π
    wobble = 1 + 0.045 * sin(angle * 3)
    r = radius * wobble
    x = centerX + r * cos(angle)
    y = centerY + r * sin(angle)
    if i == 0: moveTo(x, y)
    else: lineTo(x, y)
closePath()
```

### 6.2 各平台对应关系

| Compose | Web / CSS | 说明 |
|---|---|---|
| `FastOutSlowInEasing` | `cubic-bezier(0.4, 0, 0.2, 1)` | Material 标准缓动 |
| `LinearOutSlowInEasing` | `cubic-bezier(0, 0, 0.2, 1)` | 减速缓动 |
| `tween(480)` | `transition: 480ms` | 时长 |
| `Animatable` | `requestAnimationFrame` / CSS 变量 | 逐帧驱动 |
| `clipPath(hole, ClipOp.Difference)` | SVG `<mask>` 或 `clip-path: evenodd` | 遮罩减去洞 |
| `Brush.radialGradient` | `radial-gradient(circle, ...)` | 洞口边缘光 |
| `graphicsLayer { alpha = ... }` | `opacity` | 字标整体透明度 |

### 6.3 Web 版思路

```html
<div class="splash">
  <div class="glow"></div>
  <div class="mask"></div>
  <div class="wordmark">BilimaxSync</div>
</div>
```

- `.mask` 用 `mask-image` 或 `clip-path` 挖洞；洞的 `d` 属性由 JS 每帧生成。
- `.glow` 是 `radial-gradient(circle, rgba(255,176,103,.18), transparent 260px)`。
- 字标用 `span` 包每个字母，CSS `transition-delay: calc(var(--i) * 50ms)` 做错峰。
- 洞口边缘光可以用一个 `box-shadow: 0 0 90px rgba(255,176,103,.5)` 或多层 `radial-gradient` 模拟。

---

## 7. 复刻检查清单

- [ ] 开屏是根 `Box` 的最后一个子项，盖在应用内容上。
- [ ] 应用内容在开屏下面仍然组合，洞口后面不是空的。
- [ ] `drawWithContent` 在 `.background(SplashBackground)` 前面。
- [ ] 用的是 `ClipOp.Difference`，不是 `Intersect`。
- [ ] `splashBlob()` 最后调用了 `path.close()`。
- [ ] 洞口半径用 `hypot(width, height) / 2`，能覆盖屏幕最远角。
- [ ] 60 段、4.5% 起伏、三瓣，洞口不是完美圆。
- [ ] 光晕中间色标用 `radius / glowEdge`，并 `coerceIn(0f, 0.98f)`。
- [ ] 字标每个字母独立 `BasicText`，独立 `Animatable`。
- [ ] 字标动画值在 `graphicsLayer` 绘制阶段读取，避免重组。
- [ ] 冷启动才播放，旋转屏幕不重播。
- [ ] `ValueAnimator.areAnimatorsEnabled()` 为 false 时直接结束。
- [ ] 开屏期间点击不穿透；需要的话加全屏 `pointerInput`。
- [ ] 小屏/大字体下字标不溢出（必要时降字号或换行）。

---

## 8. 常见问题

### Q1：洞口是黑的，透不出首页

检查 Modifier 顺序。必须是：

```kotlin
.drawWithContent { ... }
.background(SplashBackground)
```

如果反过来，背景会盖住裁切结果。

### Q2：洞口是反的，只显示一个圆

确认用的是 `ClipOp.Difference`，不是 `ClipOp.Intersect`。`Intersect` 是“只画洞里”，`Difference` 是“画洞外”。

### Q3：字标挤在一起 / 溢出屏幕

原版字标是 40sp、11 个字符，在窄屏或大字体下可能溢出。可以：

- 把 `fontSize` 降到 `28~32.sp`；
- 把 `SPLASH_WORD` 拆成两行；
- 用 `Modifier.horizontalScroll` 或 `basicMarquee`；
- 按屏幕宽度动态计算字号：`fontSize = (screenWidthDp / 14).sp`（`screenWidthDp` 是 dp 值，不是 px）。

### Q4：开屏在旋转屏幕后又播了一次

不要用 `remember { mutableStateOf(true) }`。用 `savedInstanceState == null` 或 `rememberSaveable` 记录“已经播过”。

### Q5：开屏结束后首页闪一下

确保 `onFinished()` 是在洞口完全展开后调用。原版在 `reveal` 560ms 结束后还等了约 20ms 才移除开屏；如果你提前移除，遮罩会瞬间消失，看起来像闪一下。
另外，如果首页本身有入场动画，开屏移除的时机要和首页首帧对齐，避免白屏/黑屏一帧。

### Q6：想要纯蓝主题，不想要橙色

只改一个常量：

```kotlin
private val SplashGlow = Color(0xFF4C8DFF)
```

字标、遮罩、洞口参数都不变。橙色同时用在背景暖光和洞口边缘光，换成品牌蓝后会更接近“蓝色玻璃”风格。

### Q7：手表/小屏能用吗

这套是手机 APK 的开屏方案，手表端 RPK 没有使用。若要在手表上复刻，建议：

- 字标字号降到 `18~22.sp`；
- 背景暖光半径从 `260dp` 降到 `100~140dp`；
- 字标 X 展开距离从 `8dp` 降到 `3~4dp`；
- 洞口边缘光从 `90dp` 降到 `24~32dp`；
- 总时长从 `2.0s` 缩到 `1.2~1.5s`。

手表 GPU 和内存都有限，不建议在开屏上叠加实时模糊/大半径阴影。

---

## 9. 原版参数一览（便于逐项对照）

```text
// 文案
SPLASH_WORD = "BilimaxSync"
SPLASH_SUBTITLE = "Bilimax助手"
SPLASH_SUBTITLE_RETURNING = "欢迎回来"

// 颜色
SplashBackground = Color(0xFF0B0F14)
SplashGlow = Color(0xFFFFB067)
SplashBlue = Color(0xFF4C8DFF)

// 字标
fontSize = 40.sp
fontWeight = FontWeight.SemiBold
letterStagger = 50ms
letterDuration = 480ms
letterStartDelay = 120ms
letterTranslationY = 18dp
letterSpreadPerIndex = 8dp   // 实际 X = (index - (length-1)/2) * spread * 8dp
letterScaleFrom = 0.92f
spreadDuration = 600ms

// 副标题
subtitleFontSize = 13.sp
subtitleFontWeight = FontWeight.Medium
subtitleColor = Color.White.copy(alpha = 0.72f)
subtitleLetterSpacing = 0.9.sp
subtitleStagger = 30ms
subtitleDuration = 320ms
subtitleStartDelay = 300ms   // playWordmarkIn 内 120ms 起奏之后再等 300ms
subtitleTranslationY = 10dp
subtitleScaleFrom = 0.94f

// 退场
holdAfterWordmarkIn = 700ms
wordmarkExitScale = 0.86f
wordmarkExitScaleDuration = 220ms
revealDuration = 560ms
wordmarkFadeDelay = 80ms
wordmarkFadeDuration = 180ms
finishDelayAfterFade = 320ms

// 遮罩
maskColor = SplashBackground
maxRadius = hypot(width, height) / 2
blobSegments = 60
blobWobble = 0.045f
blobLobes = 3
glowEdgePadding = 90dp
glowAlpha = 0.5f * (1f - progress)
backgroundGlowRadius = 260dp
backgroundGlowAlpha = 0.18f
```
