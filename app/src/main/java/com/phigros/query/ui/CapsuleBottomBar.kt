package com.phigros.query.ui

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.shapes.Capsule
import com.phigros.query.glass.ElasticPressState
import com.phigros.query.glass.GlassCapabilities
import com.phigros.query.glass.GlassScene
import com.phigros.query.glass.GlassSceneState
import com.phigros.query.glass.GlassTuning
import com.phigros.query.glass.trackElasticPress
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Root tabs: home, overview, analysis and tools. Settings lives behind the floating settings button. */
internal enum class RootTab { HOME, OVERVIEW, ANALYSIS, TOOLS }

@Composable
internal fun CapsuleBottomBar(
    pagerState: PagerState,
    onTabSelected: (RootTab) -> Unit,
    onOpenSettings: () -> Unit,
    liquidGlass: Boolean,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    val shape = Capsule()
    val dockGlass = liquidGlass && GlassCapabilities.canRefract &&
        GlassSceneState.isEnabled(GlassScene.BOTTOM_DOCK)
    val tabs = RootTab.entries
    val rail = GlassTuning.track
    val knob = GlassTuning.thumb
    val outerSolidColor = MiuixTheme.colorScheme.surface.copy(alpha = 0.82f)
    val outerGlassColor = MiuixTheme.colorScheme.surface.copy(alpha = rail.tintAlpha)
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val neutralColor = if (isDark) Color.White else Color.Black
    val reveal = remember { Animatable(0f) }
    var barPressed by remember { mutableStateOf(false) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    var hasTouch by remember { mutableStateOf(false) }
    val barSwayX = remember { Animatable(0f) }
    val barSwayY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val reduceMotion = remember { !ValueAnimator.areAnimatorsEnabled() }
    val pressState = remember {
        ElasticPressState(scope) {
            if (GlassTuning.track.bouncy) Spring.DampingRatioMediumBouncy else 1f
        }
    }
    val knobStretch = remember { mutableFloatStateOf(0f) }

    var selectedTabOrdinal by remember { mutableIntStateOf(pagerState.currentPage) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { selectedTabOrdinal = it }
    }

    LaunchedEffect(dockGlass, reduceMotion) {
        snapshotFlow {
            dockGlass && (barPressed || kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.01f)
        }
            .distinctUntilChanged()
            .collectLatest { active ->
                val target = if (active) 1f else 0f
                if (reduceMotion) {
                    reveal.snapTo(target)
                } else {
                    reveal.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 1000f),
                    )
                }
            }
    }

    LaunchedEffect(pagerState, reduceMotion) {
        if (reduceMotion) {
            knobStretch.floatValue = 0f
            return@LaunchedEffect
        }
        var previousPosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
        var previousFrame = withFrameNanos { it }
        var smoothedVelocity = 0f
        while (true) {
            val active = pagerState.isScrollInProgress || pressState.press.value > 0.01f
            if (!active && abs(smoothedVelocity) < 0.01f) {
                knobStretch.floatValue = 0f
                snapshotFlow {
                    pagerState.isScrollInProgress || pressState.press.value > 0.01f
                }.first { it }
                previousPosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
                previousFrame = withFrameNanos { it }
                smoothedVelocity = 0f
                continue
            }
            val frame = withFrameNanos { it }
            val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
            val dt = ((frame - previousFrame) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            val rawVelocity = if (active) (position - previousPosition) / dt else 0f
            val attack = if (abs(rawVelocity) > abs(smoothedVelocity)) 0.30f else 0.10f
            smoothedVelocity += (rawVelocity - smoothedVelocity) * attack
            if (abs(smoothedVelocity) < 0.005f) smoothedVelocity = 0f
            knobStretch.floatValue = (abs(smoothedVelocity) * 0.04f).coerceIn(0f, 0.18f)
            previousPosition = position
            previousFrame = frame
        }
    }

    Box(
        modifier
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
            .height(64.dp)
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .graphicsLayer {
                translationX = barSwayX.value * 4.dp.toPx()
                translationY = barSwayY.value * 3.dp.toPx()
            },
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(end = 72.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var tracking = false
                        var moved = false
                        var downX = 0f
                        var downY = 0f
                        var lastX = 0f
                        var lastY = 0f
                        var dragX = 0f
                        var dragY = 0f
                        val touchSlop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull()
                            if (change != null && change.pressed) {
                                if (!tracking) {
                                    tracking = true
                                    moved = false
                                    downX = change.position.x
                                    downY = change.position.y
                                    lastX = downX
                                    lastY = downY
                                    dragX = 0f
                                    dragY = 0f
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        barSwayX.snapTo(0f)
                                        barSwayY.snapTo(0f)
                                    }
                                }
                                touch = change.position
                                hasTouch = true
                                if (!moved) {
                                    moved = abs(change.position.x - downX) > touchSlop ||
                                        abs(change.position.y - downY) > touchSlop
                                }
                                if (moved) {
                                    dragX += change.position.x - lastX
                                    dragY += change.position.y - lastY
                                    val fx = (dragX / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f)
                                    val fy = (dragY / size.height.coerceAtLeast(1)).coerceIn(-1f, 1f)
                                    val ex = 1f - (1f - abs(fx)) * (1f - abs(fx))
                                    val ey = 1f - (1f - abs(fy)) * (1f - abs(fy))
                                    val tx = if (fx < 0f) -ex else ex
                                    val ty = if (fy < 0f) -ey else ey
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        barSwayX.snapTo(tx)
                                        barSwayY.snapTo(ty)
                                    }
                                }
                                lastX = change.position.x
                                lastY = change.position.y
                            } else if (tracking) {
                                tracking = false
                                hasTouch = false
                                scope.launch {
                                    barSwayX.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f))
                                }
                                scope.launch {
                                    barSwayY.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f))
                                }
                            }
                        }
                    }
                }
                .pointerInput(dockGlass, pagerState) {
                    trackElasticPress(pressState) { pressed ->
                        barPressed = pressed
                        if (pressed) hasTouch = true
                    }
                }
                .pointerInput(dockGlass, pagerState) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var engaged = false
                        var lastPosition = down.position
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        fun dragScale(): Float {
                            val pageWidth = pagerState.layoutInfo.pageSize
                            val knobWidth = (size.width - 8.dp.toPx()) / tabs.size
                            return if (pageWidth > 0 && knobWidth > 0f) pageWidth / knobWidth else 0f
                        }
                        val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            engaged = true
                            change.consume()
                            lastPosition = change.position
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val scale = dragScale()
                            if (scale > 0f) {
                                pagerState.dispatchRawDelta(over * scale)
                            }
                        }
                        if (dragStart != null && engaged) {
                            horizontalDrag(dragStart.id) { change ->
                                change.consume()
                                lastPosition = change.position
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val dragX = change.position.x - change.previousPosition.x
                                val scale = dragScale()
                                if (scale > 0f) {
                                    pagerState.dispatchRawDelta(dragX * scale)
                                }
                            }
                            velocityTracker.addPosition(SystemClock.uptimeMillis(), lastPosition)
                            val velocityX = velocityTracker.calculateVelocity().x
                            val scale = dragScale()
                            scope.launch {
                                if (reduceMotion) {
                                    pagerState.scrollToPage(pagerState.currentPage)
                                } else {
                                    val pageWidth = pagerState.layoutInfo.pageSize
                                    val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
                                    val projected = if (scale > 0f && pageWidth > 0) {
                                        position + (velocityX * scale / pageWidth) * 0.14f
                                    } else {
                                        position
                                    }
                                    val target = projected.roundToInt().coerceIn(0, tabs.size - 1)
                                    pagerState.animateScrollToPage(
                                        page = target,
                                        animationSpec = spring(dampingRatio = 1f, stiffness = 1000f),
                                    )
                                }
                            }
                        }
                    }
                },
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(56.dp)
                    .graphicsLayer {
                        val press = if (dockGlass) pressState.press.value else 0f
                        val s = 1f + 0.04f * press
                        scaleX = s
                        scaleY = s
                    }
                    .clip(shape)
                    .then(
                        if (dockGlass) {
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = { shape },
                                effects = {
                                    if (rail.vibrancy) vibrancy()
                                    if (GlassCapabilities.canBlur && rail.blurDp > 0f) {
                                        blur(rail.blurDp.dp.toPx())
                                    }
                                    if (GlassCapabilities.canRefract) {
                                        lens(
                                            rail.lensHeightDp.dp.toPx(),
                                            rail.lensAmountDp.dp.toPx(),
                                            rail.depth,
                                            rail.chromatic,
                                        )
                                    }
                                },
                                highlight = {
                                    if (rail.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                                },
                                innerShadow = {
                                    if (rail.innerShadow) InnerShadow.Default else InnerShadow.Default.copy(alpha = 0f)
                                },
                                onDrawSurface = { drawRect(outerGlassColor) },
                            )
                        } else {
                            Modifier.background(outerSolidColor)
                        },
                    ),
            )

            val tabWidth = maxWidth - 8.dp
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
                    .width(tabWidth / tabs.size)
                    .height(48.dp)
                    .graphicsLayer {
                        val pos = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                            .coerceIn(0f, (tabs.size - 1).toFloat())
                        translationX = pos * size.width
                        val stretch = 1f + knobStretch.floatValue
                        val squash = 1f / sqrt(stretch)
                        val press = if (dockGlass) pressState.press.value else 0f
                        val pressScale = 1f + 0.28f * press
                        scaleX = pressScale * stretch
                        scaleY = pressScale * squash
                    }
                    .clip(shape)
                    .then(
                        if (dockGlass) {
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = { shape },
                                effects = {
                                    if (knob.vibrancy) vibrancy()
                                    if (GlassCapabilities.canRefract) {
                                        lens(
                                            refractionHeight = maxOf(knob.lensHeightDp, 12f).dp.toPx(),
                                            refractionAmount = maxOf(knob.lensAmountDp, 18f).dp.toPx(),
                                            depthEffect = knob.depth,
                                            chromaticAberration = knob.chromatic,
                                        )
                                    }
                                },
                                highlight = {
                                    if (knob.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                                },
                                onDrawSurface = {
                                    drawRect(neutralColor.copy(alpha = knob.tintAlpha))
                                },
                            )
                        } else {
                            Modifier.drawBehind {
                                drawRoundRect(
                                    color = neutralColor.copy(alpha = 0.08f),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                                )
                            }
                        },
                    )
                    .then(
                        if (dockGlass) {
                            Modifier.drawBehind {
                                val pos = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                    .coerceIn(0f, (tabs.size - 1).toFloat())
                                val glowCenter = if (hasTouch) {
                                    Offset(
                                        x = (touch.x - 4.dp.toPx() - pos * size.width).coerceIn(0f, size.width),
                                        y = touch.y.coerceIn(0f, size.height),
                                    )
                                } else {
                                    Offset(size.width / 2f, size.height / 2f)
                                }
                                val radius = minOf(size.width, size.height) * 1.5f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            neutralColor.copy(alpha = 0.15f * reveal.value),
                                            Color.Transparent,
                                        ),
                                        center = glowCenter,
                                        radius = radius,
                                    ),
                                    radius = radius,
                                    center = glowCenter,
                                )
                                drawRoundRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            neutralColor.copy(alpha = 0.50f * reveal.value),
                                            Color.Transparent,
                                        ),
                                    ),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                                    style = Stroke(width = 1.dp.toPx()),
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            )

            Row(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    CapsuleTabItem(
                        tab = tab,
                        selected = tab.ordinal == selectedTabOrdinal,
                        onClick = {
                            selectedTabOrdinal = tab.ordinal
                            onTabSelected(tab)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (dockGlass) {
            GlassSurface(
                accent = StateAccent,
                onClick = onOpenSettings,
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(56.dp),
                shape = CircleShape,
                pressedScale = 1.04f,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "设置",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        } else {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "设置",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun RowScope.CapsuleTabItem(
    tab: RootTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val selectedColor = if (isDark) Color(0xFF7FCFFF) else Color(0xFF3FA9F5)
    val unselectedColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.60f)
    val contentColor by animateColorAsState(
        targetValue = if (selected) selectedColor else unselectedColor,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "tabContentColor",
    )
    val icon: ImageVector = when (tab) {
        RootTab.HOME -> Icons.Rounded.Home
        RootTab.OVERVIEW -> Icons.Rounded.Leaderboard
        RootTab.ANALYSIS -> Icons.Rounded.Insights
        RootTab.TOOLS -> Icons.Rounded.Handyman
    }
    val label = when (tab) {
        RootTab.HOME -> "首页"
        RootTab.OVERVIEW -> "概览"
        RootTab.ANALYSIS -> "分析"
        RootTab.TOOLS -> "工具"
    }
    Column(
        modifier
            .fillMaxHeight()
            .clip(Capsule())
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
