package com.phigros.query.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.phigros.query.data.SettingsStore
import com.phigros.query.glass.CardInnerShadow
import com.phigros.query.glass.GlassCapabilities
import com.phigros.query.glass.GlassGroup
import com.phigros.query.glass.GlassParam
import com.phigros.query.glass.GlassScene
import com.phigros.query.glass.GlassSceneState
import com.phigros.query.glass.GlassTuning
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val LabAccent = StateAccent

@Composable
internal fun GlassLabScreen(
    onBack: () -> Unit,
    backgroundSelection: String,
    backgroundBlur: Float,
    backgroundMask: Float,
    store: SettingsStore,
) {
    val backdrop = rememberLayerBackdrop()
    val scrollState = rememberScrollState()

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0F1E)),
    ) {
        AuroraBackdrop(
            Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(64.dp))

            GlassLabPanel(
                "修改预览",
                "直接在预览底栏上滑动切换调参对象；下方“设置参数”只修改该组",
            ) {
                Text(
                    text = "当前：${GlassTuning.editing.label} —— ${GlassTuning.editing.desc}",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.58f),
                )
                Spacer(Modifier.height(12.dp))
                GlassHomePreview(
                    selection = backgroundSelection,
                    color = MiuixTheme.colorScheme.background,
                    blurDp = backgroundBlur,
                    mask = backgroundMask,
                )
            }

            Spacer(Modifier.height(12.dp))

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
            ) {
                Spacer(Modifier.height(4.dp))

                GlassLabPanel(
                    "生效范围",
                    "选择风味玻璃在哪里生效；关闭后该界面回到实心样式",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassScene.entries.forEach { scene ->
                            GlassToggleRow(
                                title = scene.title,
                                summary = scene.summary,
                                checked = GlassSceneState.isEnabled(scene),
                                backdrop = backdrop,
                                onChange = {
                                    GlassSceneState.setEnabled(scene, it)
                                    GlassSceneState.save(store)
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                GlassLabPanel(
                    "设置参数",
                    "当前：${GlassTuning.editing.label}；该组没有绘制实现的参数会置灰并标注“该组不适用”",
                ) {
                    val spec = GlassTuning.spec(GlassTuning.editing)

                    Spacer(Modifier.height(10.dp))
                    GlassLabSection("背景透出", "背后内容透过玻璃的模糊程度与底色深浅")
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        GlassTuningSlider(
                            title = "模糊半径",
                            value = { spec.blurDp },
                            valueRange = 0f..24f,
                            format = { "${it.roundToInt()} dp" },
                            backdrop = backdrop,
                            onChange = { spec.blurDp = it },
                            onFinished = { GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.BLUR),
                        )
                        GlassTuningSlider(
                            title = "着色浓度",
                            value = { spec.tintAlpha },
                            valueRange = 0f..0.2f,
                            format = { "${(it * 100).roundToInt()}%" },
                            backdrop = backdrop,
                            onChange = { spec.tintAlpha = it },
                            onFinished = { GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.TINT),
                            leadingIcon = Icons.Rounded.FilterNone,
                            trailingIcon = Icons.Rounded.CropSquare,
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    GlassLabSection("折射与透镜", "边缘弯曲的量与方式，影响“玻璃厚度感”")
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        GlassTuningSlider(
                            title = "折射高度",
                            value = { spec.lensHeightDp },
                            valueRange = 0f..40f,
                            format = { "${it.roundToInt()} dp" },
                            backdrop = backdrop,
                            onChange = { spec.lensHeightDp = it },
                            onFinished = { GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.LENS_HEIGHT),
                        )
                        GlassTuningSlider(
                            title = "折射强度",
                            value = { spec.lensAmountDp },
                            valueRange = 0f..48f,
                            format = { "${it.roundToInt()} dp" },
                            backdrop = backdrop,
                            onChange = { spec.lensAmountDp = it },
                            onFinished = { GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.LENS_AMOUNT),
                        )
                        GlassToggleRow(
                            title = "深度折射",
                            summary = "按距边缘的距离模拟透镜厚度",
                            checked = spec.depth,
                            backdrop = backdrop,
                            onChange = { spec.depth = it; GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.DEPTH),
                        )
                        GlassToggleRow(
                            title = "边缘色散",
                            summary = "透镜边缘分离出细微彩色光边",
                            checked = spec.chromatic,
                            backdrop = backdrop,
                            onChange = { spec.chromatic = it; GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.CHROMATIC),
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    GlassLabSection("表面光效", "玻璃表面的高光、阴影与色彩饱和度")
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassToggleRow(
                            title = "顶部高光",
                            summary = "玻璃上缘的镜面反射亮边",
                            checked = spec.highlight,
                            backdrop = backdrop,
                            onChange = { spec.highlight = it; GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.HIGHLIGHT),
                        )
                        GlassToggleRow(
                            title = "内阴影",
                            summary = "内缘微弱阴影，增强厚度感",
                            checked = spec.innerShadow,
                            backdrop = backdrop,
                            onChange = { spec.innerShadow = it; GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.INNER_SHADOW),
                        )
                        GlassToggleRow(
                            title = "鲜艳度增强",
                            summary = "提升采样区域的饱和度与对比",
                            checked = spec.vibrancy,
                            backdrop = backdrop,
                            onChange = { spec.vibrancy = it; GlassTuning.save(store) },
                            enabled = GlassTuning.editing.supports(GlassParam.VIBRANCY),
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    GlassLabSection("交互动效", "仅影响点按反馈：该组件的按压回弹")
                    Spacer(Modifier.height(12.dp))
                    GlassToggleRow(
                        title = "弹性动效",
                        summary = "按压与选择时带弹性回弹",
                        checked = spec.bouncy,
                        backdrop = backdrop,
                        onChange = { spec.bouncy = it; GlassTuning.save(store) },
                        enabled = GlassTuning.editing.supports(GlassParam.BOUNCY),
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "玻璃折射 / 色散 / 高光由 Apache-2.0 许可的 backdrop 与 shapes 提供，" +
                        "页面仅调用其公开 API；视觉与参数组织为本项目独立实现。",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.42f),
                )
                Spacer(Modifier.height(28.dp))
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .height(120.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xE60A0F1E), Color(0x000A0F1E)),
                    ),
                ),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            top.yukonga.miuix.kmp.basic.IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = Color.White,
                )
            }
            Text("玻璃质感实验室", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

@Composable
private fun AuroraBackdrop(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auroraPhase",
    )
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auroraDrift",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF0B1020), Color(0xFF131A33), Color(0xFF0A0F1E)),
            ),
        )
        fun blob(cx: Float, cy: Float, radius: Float, color: Color, alpha: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(cx, cy),
            )
        }
        blob(w * (0.22f + 0.12f * drift), h * (0.20f + 0.05f * phase), w * 0.62f, Color(0xFF3B82F6), 0.50f)
        blob(w * (0.80f - 0.10f * phase), h * (0.34f + 0.08f * drift), w * 0.56f, Color(0xFF8B5CF6), 0.46f)
        blob(w * (0.52f + 0.10f * phase), h * (0.72f - 0.06f * drift), w * 0.50f, Color(0xFF22D3EE), 0.34f)
        for (i in 0 until 26) {
            val x = w * i / 25f
            drawLine(
                color = Color.White.copy(alpha = 0.055f),
                start = Offset(x, -h * 0.10f),
                end = Offset(x - h * 0.60f, h * 1.10f),
                strokeWidth = 1.6f,
            )
        }
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(
                    Color(0xFFFF6B6B), Color(0xFFFFD93D), Color(0xFF6BCB77),
                    Color(0xFF4D96FF), Color(0xFFB983FF),
                ).map { it.copy(alpha = 0.18f) },
            ),
            topLeft = Offset(0f, h * 0.60f),
            size = Size(w, h * 0.16f),
        )
        for (i in 0 until 42) {
            val x = w * ((i * 37 % 100) / 100f)
            val y = h * ((i * 61 % 100) / 100f)
            drawCircle(Color.White.copy(alpha = 0.22f), radius = 1.4f, center = Offset(x, y))
        }
    }
}

@Composable
private fun GlassLabSection(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f))
    }
}

@Composable
private fun GlassLabPanel(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(14.dp),
    ) {
        GlassLabSection(title, subtitle)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun GlassHomePreview(
    selection: String,
    color: Color,
    blurDp: Float,
    mask: Float,
    modifier: Modifier = Modifier,
) {
    val previewBackdrop = rememberLayerBackdrop()
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(336.dp)
            .clip(shape),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .layerBackdrop(previewBackdrop),
        ) {
            AppBackground(
                selection = selection,
                color = color,
                blurDp = blurDp,
                mask = mask,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PreviewHomeCard(
                    accent = Color(0xFF60A5FA),
                    icon = Icons.Rounded.Watch,
                    backdrop = previewBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(102.dp),
                )
                PreviewHomeCard(
                    accent = Color(0xFFA78BFA),
                    icon = Icons.Rounded.SwapHoriz,
                    backdrop = previewBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(102.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PreviewHomeMiniCard(
                    accent = Color(0xFF34D399),
                    icon = Icons.Rounded.History,
                    backdrop = previewBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                )
                PreviewHomeMiniCard(
                    accent = Color(0xFFFBBF24),
                    icon = Icons.Rounded.Notifications,
                    backdrop = previewBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PreviewHomeMiniCard(
                    accent = Color(0xFFF472B6),
                    icon = Icons.Rounded.Language,
                    backdrop = previewBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                )
                PreviewHomeMiniCard(
                    accent = Color(0xFF22D3EE),
                    icon = Icons.Rounded.Person,
                    backdrop = previewBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            GlassPreviewDock(backdrop = previewBackdrop)
        }
    }
}

@Composable
private fun PreviewHomeCard(
    accent: Color,
    icon: ImageVector,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        accent = accent,
        onClick = {},
        backdrop = backdrop,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        pressedScale = 1.02f,
    ) {
        Box(Modifier.fillMaxSize().padding(12.dp)) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f)),
            )
            Icon(
                icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(30.dp),
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .width(44.dp)
                    .height(6.dp)
                    .clip(Capsule())
                    .background(accent.copy(alpha = 0.38f)),
            )
        }
    }
}

@Composable
private fun PreviewHomeMiniCard(
    accent: Color,
    icon: ImageVector,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        accent = accent,
        onClick = {},
        backdrop = backdrop,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        pressedScale = 1.02f,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .width(28.dp)
                    .height(5.dp)
                    .clip(Capsule())
                    .background(accent.copy(alpha = 0.40f)),
            )
        }
    }
}

@Composable
private fun GlassPreviewDock(backdrop: Backdrop) {
    val shape = Capsule()
    val track = GlassTuning.track
    val thumb = GlassTuning.thumb
    val selected = GlassTuning.editing.ordinal
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val neutral = if (isDark) Color.White else Color.Black
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun selectAt(x: Float) {
                        val index = (x / size.width * GlassGroup.entries.size)
                            .toInt()
                            .coerceIn(0, GlassGroup.entries.lastIndex)
                        GlassTuning.editing = GlassGroup.entries[index]
                    }
                    selectAt(down.position.x)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        selectAt(change.position.x)
                        change.consume()
                    }
                }
            },
    ) {
        val itemWidth = (maxWidth - 8.dp) / GlassGroup.entries.size
        val targetX = 4.dp + itemWidth * selected.toFloat()
        val thumbX by animateDpAsState(
            targetValue = targetX,
            animationSpec = spring(dampingRatio = 1f, stiffness = 600f),
            label = "previewDockThumb",
        )
        Box(
            Modifier
                .matchParentSize()
                .clip(shape)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        if (track.vibrancy) vibrancy()
                        if (GlassCapabilities.canBlur && track.blurDp > 0f) {
                            blur(track.blurDp.dp.toPx())
                        }
                        if (GlassCapabilities.canRefract) {
                            lens(
                                track.lensHeightDp.dp.toPx(),
                                track.lensAmountDp.dp.toPx(),
                                track.depth,
                                track.chromatic,
                            )
                        }
                    },
                    highlight = {
                        if (track.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                    },
                    innerShadow = {
                        if (track.innerShadow) InnerShadow.Default else InnerShadow.Default.copy(alpha = 0f)
                    },
                    onDrawSurface = { drawRect(neutral.copy(alpha = track.tintAlpha)) },
                ),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbX)
                .width(itemWidth)
                .height(40.dp)
                .clip(shape)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        if (thumb.vibrancy) vibrancy()
                        if (GlassCapabilities.canRefract) {
                            lens(
                                maxOf(thumb.lensHeightDp, 12f).dp.toPx(),
                                maxOf(thumb.lensAmountDp, 18f).dp.toPx(),
                                thumb.depth,
                                thumb.chromatic,
                            )
                        }
                    },
                    highlight = {
                        if (thumb.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                    },
                    onDrawSurface = { drawRect(neutral.copy(alpha = thumb.tintAlpha)) },
                ),
        )
        Row(
            Modifier
                .matchParentSize()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icons = listOf(
                Icons.Rounded.Tune,
                Icons.Rounded.ViewStream,
                Icons.Rounded.TouchApp,
            )
            GlassGroup.entries.forEachIndexed { index, group ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icons.getOrElse(index) { Icons.Rounded.Tune },
                        contentDescription = group.label,
                        tint = if (index == selected) {
                            MiuixTheme.colorScheme.onSurface
                        } else {
                            MiuixTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassTuningSlider(
    title: String,
    value: () -> Float,
    valueRange: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    backdrop: Backdrop,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it != 0f } ?: 1f
    val current = value()
    val progress = ((current - valueRange.start) / span).coerceIn(0f, 1f)
    val onChangeLatest = rememberUpdatedState(onChange)
    val onFinishedLatest = rememberUpdatedState(onFinished)
    var dragging by remember { mutableStateOf(false) }
    val reduceMotion = remember { !ValueAnimator.areAnimatorsEnabled() }
    val thumb = GlassTuning.thumb
    val pressProgress = animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = if (reduceMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 1f, stiffness = 1000f)
        },
        label = "sliderPress",
    )
    val trackBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(
        backdrop,
        rememberBackdrop(trackBackdrop) { drawTrack ->
            val p = pressProgress.value
            scale(2f / 3f + (1f / 3f) * p, p) { drawTrack() }
        },
    )
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.92f),
            )
            Text(
                text = if (enabled) format(current) else "该组不适用",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) LabAccent else Color.White.copy(alpha = 0.35f),
            )
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(44.dp),
        ) {
            val density = LocalDensity.current
            val iconSize = 22.dp
            val iconGap = 8.dp
            val startInset = if (leadingIcon != null) iconSize + iconGap else 0.dp
            val endInset = if (trailingIcon != null) iconSize + iconGap else 0.dp
            val trackWidth = (maxWidth - startInset - endInset).coerceAtLeast(1.dp)
            val thumbWidth = 38.dp
            val thumbHeight = 28.dp
            val travel = (trackWidth - thumbWidth).coerceAtLeast(0.dp)
            val fillWidth = (travel * progress + thumbWidth / 2f).coerceIn(0.dp, trackWidth)
            val startInsetPx = with(density) { startInset.toPx() }
            val thumbHalfPx = with(density) { thumbWidth.toPx() / 2f }
            val travelPx = with(density) { travel.toPx() }

            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.52f),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(iconSize),
                )
            }
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.52f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(iconSize),
                )
            }

            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = startInset)
                    .width(trackWidth)
                    .height(6.dp)
                    .layerBackdrop(trackBackdrop),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(Capsule())
                        .background(Color(0xFF2E2E32)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(fillWidth)
                            .clip(Capsule())
                            .background(LabAccent),
                    )
                }
            }

            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = startInset + travel * progress)
                    .size(thumbWidth, thumbHeight)
                    .drawBackdrop(
                        backdrop = combinedBackdrop,
                        shape = { Capsule() },
                        effects = {
                            val p = pressProgress.value
                            if (thumb.vibrancy) vibrancy()
                            if (GlassCapabilities.canBlur) {
                                val restBlur = if (thumb.blurDp > 0f) thumb.blurDp else 8f
                                blur(restBlur.dp.toPx() * (1f - p))
                            }
                            if (GlassCapabilities.canRefract) {
                                lens(
                                    maxOf(thumb.lensHeightDp, 10f).dp.toPx() * p,
                                    maxOf(thumb.lensAmountDp, 14f).dp.toPx() * p,
                                    thumb.depth,
                                    thumb.chromatic,
                                )
                            }
                        },
                        highlight = {
                            if (thumb.highlight && pressProgress.value > 0.01f) {
                                Highlight.Default
                            } else {
                                Highlight.Plain.copy(alpha = 0f)
                            }
                        },
                        shadow = {
                            Shadow(
                                radius = 4.dp,
                                color = Color.Black.copy(alpha = 0.05f),
                            )
                        },
                        innerShadow = {
                            if (thumb.innerShadow) {
                                CardInnerShadow.copy(alpha = pressProgress.value)
                            } else {
                                CardInnerShadow.copy(alpha = 0f)
                            }
                        },
                        layerBlock = {
                            val p = pressProgress.value
                            scaleX = 1f + 0.5f * p
                            scaleY = 1f + 0.5f * p
                        },
                        onDrawSurface = {
                            drawRect(Color.White.copy(alpha = 1f - pressProgress.value))
                        },
                    ),
            )

            Box(
                Modifier
                    .matchParentSize()
                    .then(
                        if (enabled) {
                            Modifier.pointerInput(valueRange, span, startInsetPx, travelPx) {
                                awaitEachGesture {
                                    fun progressAt(x: Float): Float {
                                        val usable = travelPx.coerceAtLeast(1f)
                                        return ((x - startInsetPx - thumbHalfPx) / usable)
                                            .coerceIn(0f, 1f)
                                    }
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial,
                                    )
                                    dragging = true
                                    onChangeLatest.value(
                                        valueRange.start + span * progressAt(down.position.x),
                                    )
                                    down.consume()
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = event.changes
                                                .firstOrNull { it.id == down.id } ?: break
                                            val pressed = change.pressed
                                            if (pressed) {
                                                onChangeLatest.value(
                                                    valueRange.start + span * progressAt(change.position.x),
                                                )
                                            }
                                            change.consume()
                                            if (!pressed) break
                                        }
                                    } finally {
                                        dragging = false
                                        onFinishedLatest.value()
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
}

@Composable
private fun GlassToggleRow(
    title: String,
    summary: String,
    checked: Boolean,
    backdrop: Backdrop,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedRectangle(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    val b = GlassTuning.button
                    if (b.vibrancy) vibrancy()
                    if (GlassCapabilities.canBlur && b.blurDp > 0f) {
                        blur(b.blurDp.dp.toPx())
                    }
                    if (GlassCapabilities.canRefract) {
                        lens(
                            refractionHeight = b.lensHeightDp.dp.toPx(),
                            refractionAmount = b.lensAmountDp.dp.toPx(),
                            depthEffect = b.depth,
                            chromaticAberration = b.chromatic,
                        )
                    }
                },
                highlight = {
                    if (GlassTuning.button.highlight) {
                        Highlight.Default
                    } else {
                        Highlight.Plain.copy(alpha = 0f)
                    }
                },
                innerShadow = {
                    if (GlassTuning.button.innerShadow) {
                        CardInnerShadow
                    } else {
                        CardInnerShadow.copy(alpha = 0f)
                    }
                },
                onDrawSurface = { drawRect(Color.White.copy(alpha = GlassTuning.button.tintAlpha)) },
            )
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .then(if (enabled) Modifier.clickable { onChange(!checked) } else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = Color.White)
            Spacer(Modifier.height(2.dp))
            Text(summary, fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f))
        }
        GlassSwitch(
            checked = checked,
            onCheckedChange = { if (enabled) onChange(it) },
            glass = true,
            backdrop = backdrop,
        )
    }
}
