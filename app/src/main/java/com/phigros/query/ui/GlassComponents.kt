package com.phigros.query.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.kyant.shapes.RoundedRectangle
import com.phigros.query.glass.CardInnerShadow
import com.phigros.query.glass.GlassCapabilities
import com.phigros.query.glass.GlassScene
import com.phigros.query.glass.GlassSceneState
import com.phigros.query.glass.GlassTuning
import com.phigros.query.glass.LocalGlassScene
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import kotlin.math.roundToInt

internal val LocalSubPageGlass = androidx.compose.runtime.compositionLocalOf { false }
internal val LocalSubPageBackdrop = androidx.compose.runtime.compositionLocalOf<Backdrop?> { null }

/** Card container used across settings/overview; switches to liquid glass when enabled. */
@Composable
internal fun SettingCard(
    glass: Boolean,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    hasBackground: Boolean = false,
    cornerRadius: Dp = 18.dp,
    accent: Color = StateAccent,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (glass && GlassCapabilities.canRefract &&
        GlassSceneState.isEnabled(LocalGlassScene.current)
    ) {
        val shape = RoundedRectangle(cornerRadius)
        val interaction = remember { MutableInteractionSource() }
        val btn = GlassTuning.button
        Box(
            modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        if (btn.vibrancy) vibrancy()
                        if (GlassCapabilities.canBlur && btn.blurDp > 0f) {
                            blur(btn.blurDp.dp.toPx())
                        }
                        if (GlassCapabilities.canRefract) {
                            lens(
                                btn.lensHeightDp.dp.toPx(),
                                btn.lensAmountDp.dp.toPx(),
                                btn.depth,
                                btn.chromatic,
                            )
                        }
                    },
                    highlight = {
                        if (btn.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                    },
                    innerShadow = {
                        if (btn.innerShadow) CardInnerShadow else CardInnerShadow.copy(alpha = 0f)
                    },
                    onDrawSurface = { drawRect(accent.copy(alpha = btn.tintAlpha)) },
                )
                .border(BorderStroke(1.dp, accent.copy(alpha = 0.24f)), shape)
                .then(
                    if (onClick == null) {
                        Modifier
                    } else {
                        Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onClick,
                        )
                    },
                ),
        ) {
            content()
        }
        return
    }
    if (onClick != null) {
        Card(
            modifier = modifier,
            cornerRadius = cornerRadius,
            pressFeedbackType = PressFeedbackType.Sink,
            showIndication = true,
            colors = CardColors(
                color = if (hasBackground) {
                    lerp(MiuixTheme.colorScheme.surface, StateAccent, 0.12f).copy(alpha = 0.75f)
                } else {
                    MiuixTheme.colorScheme.surface
                },
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
            onClick = onClick,
        ) {
            content()
        }
    } else {
        Card(
            modifier = modifier,
            cornerRadius = cornerRadius,
            colors = CardColors(
                color = if (hasBackground) {
                    lerp(MiuixTheme.colorScheme.surface, StateAccent, 0.12f).copy(alpha = 0.75f)
                } else {
                    MiuixTheme.colorScheme.surface
                },
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
        ) {
            content()
        }
    }
}

@Composable
internal fun GlassSurface(
    accent: Color,
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedRectangle(18.dp),
    pressedScale: Float = 1.06f,
    tintAlpha: Float? = null,
    borderAlpha: Float = 0.24f,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val btn = GlassTuning.button
    val surfaceColor = accent.copy(alpha = tintAlpha ?: btn.tintAlpha)
    val borderColor = accent.copy(alpha = borderAlpha)
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = if (btn.bouncy) Spring.DampingRatioMediumBouncy else 1f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glassPressScale",
    )
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    if (btn.vibrancy) vibrancy()
                    if (GlassCapabilities.canBlur && btn.blurDp > 0f) {
                        blur(btn.blurDp.dp.toPx())
                    }
                    if (GlassCapabilities.canRefract) {
                        lens(
                            btn.lensHeightDp.dp.toPx(),
                            btn.lensAmountDp.dp.toPx(),
                            btn.depth,
                            btn.chromatic,
                        )
                    }
                },
                highlight = {
                    if (btn.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                },
                innerShadow = {
                    if (btn.innerShadow) CardInnerShadow else CardInnerShadow.copy(alpha = 0f)
                },
                layerBlock = {
                    scaleX = scale
                    scaleY = scale
                },
                onDrawSurface = { drawRect(surfaceColor) },
            )
            .border(BorderStroke(1.dp, borderColor), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        content()
    }
}

@Composable
internal fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    glass: Boolean,
    backdrop: Backdrop,
) {
    if (!glass || !GlassCapabilities.canRefract ||
        !GlassSceneState.isEnabled(LocalGlassScene.current)
    ) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = true,
            colors = SwitchDefaults.switchColors(checkedTrackColor = StateAccent),
        )
        return
    }
    val shape = Capsule()
    val targetTint = if (checked) {
        StateAccent.copy(alpha = 0.85f)
    } else {
        Color(0xFF787880).copy(alpha = 0.22f)
    }
    val trackTint by animateColorAsState(targetValue = targetTint, label = "trackTint")
    val borderTint by animateColorAsState(
        targetValue = if (checked) StateAccent.copy(alpha = 0.90f) else Color(0xFF787880).copy(alpha = 0.40f),
        label = "borderTint",
    )
    Box {
        val btn = GlassTuning.button
        Box(
            Modifier
                .matchParentSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        if (btn.vibrancy) vibrancy()
                        if (GlassCapabilities.canBlur && btn.blurDp > 0f) {
                            blur(btn.blurDp.dp.toPx())
                        }
                        if (GlassCapabilities.canRefract) {
                            lens(
                                btn.lensHeightDp.dp.toPx() * 0.55f,
                                btn.lensAmountDp.dp.toPx(),
                                btn.depth,
                                btn.chromatic,
                            )
                        }
                    },
                    highlight = {
                        if (btn.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                    },
                    onDrawSurface = { drawRect(trackTint) },
                )
                .border(1.dp, borderTint, shape),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = true,
            colors = SwitchDefaults.switchColors(
                checkedThumbColor = Color.White,
                uncheckedThumbColor = Color.White,
                checkedTrackColor = Color.Transparent,
                uncheckedTrackColor = Color.Transparent,
            ),
        )
    }
}

/** Slider-like segmented control: rounded rail + a thumb that animates to the selection. */
@Composable
internal fun SegmentedSlider(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glass: Boolean = false,
    backdrop: Backdrop? = null,
    selectedTextColor: Color = Color.White,
    unselectedTextColor: Color? = null,
) {
    val count = options.size.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, count - 1)
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val neutralColor = if (isDark) Color.White else Color.Black
    val trackSpec = GlassTuning.track
    val thumbSpec = GlassTuning.thumb
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(Capsule())
            .then(
                if (glass && backdrop != null && GlassCapabilities.canRefract &&
                    GlassSceneState.isEnabled(GlassScene.SEGMENTED)
                ) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            if (trackSpec.vibrancy) vibrancy()
                            if (GlassCapabilities.canBlur && trackSpec.blurDp > 0f) {
                                blur(trackSpec.blurDp.dp.toPx())
                            }
                            if (GlassCapabilities.canRefract) {
                                lens(
                                    trackSpec.lensHeightDp.dp.toPx(),
                                    trackSpec.lensAmountDp.dp.toPx(),
                                    trackSpec.depth,
                                    trackSpec.chromatic,
                                )
                            }
                        },
                        highlight = {
                            if (trackSpec.highlight) Highlight.Default else Highlight.Plain.copy(alpha = 0f)
                        },
                        innerShadow = {
                            if (trackSpec.innerShadow) {
                                InnerShadow.Default
                            } else {
                                InnerShadow.Default.copy(alpha = 0f)
                            }
                        },
                        onDrawSurface = { drawRect(neutralColor.copy(alpha = trackSpec.tintAlpha)) },
                    )
                } else {
                    Modifier.background(MiuixTheme.colorScheme.surfaceContainer)
                },
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
    ) {
        val itemWidth = maxWidth / count
        val animatedOffset by animateDpAsState(
            targetValue = itemWidth * safeIndex,
            label = "thumbOffset",
        )
        Box(
            modifier = Modifier
                .offset(x = animatedOffset + 4.dp, y = 4.dp)
                .width(itemWidth - 8.dp)
                .height(32.dp)
                .clip(Capsule())
                .then(
                    if (glass && backdrop != null && GlassCapabilities.canRefract &&
                        GlassSceneState.isEnabled(GlassScene.SEGMENTED)
                    ) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                if (thumbSpec.vibrancy) vibrancy()
                                if (GlassCapabilities.canBlur && thumbSpec.blurDp > 0f) {
                                    blur(thumbSpec.blurDp.dp.toPx())
                                }
                                if (GlassCapabilities.canRefract) {
                                    lens(
                                        refractionHeight = thumbSpec.lensHeightDp.dp.toPx(),
                                        refractionAmount = thumbSpec.lensAmountDp.dp.toPx(),
                                        depthEffect = thumbSpec.depth,
                                        chromaticAberration = thumbSpec.chromatic,
                                    )
                                }
                            },
                            highlight = {
                                if (thumbSpec.highlight) {
                                    Highlight.Default
                                } else {
                                    Highlight.Plain.copy(alpha = 0f)
                                }
                            },
                            onDrawSurface = {
                                drawRect(neutralColor.copy(alpha = thumbSpec.tintAlpha))
                            },
                        )
                    } else {
                        Modifier.background(StateAccent)
                    },
                ),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val selected = index == safeIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) {
                        selectedTextColor
                    } else {
                        unselectedTextColor ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    label = "segText",
                )
                Box(
                    modifier = Modifier
                        .width(itemWidth)
                        .fillMaxHeight()
                        .clip(Capsule())
                        .then(
                            if (enabled) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onSelected(index) }
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingRow(
    icon: ImageVector,
    title: String,
    summary: String,
    valueText: String?,
    onClick: () -> Unit,
    glass: Boolean = false,
    backdrop: Backdrop? = null,
    hasBackground: Boolean = false,
) {
    if (glass && backdrop != null) {
        SettingCard(
            glass = true,
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            hasBackground = hasBackground,
            onClick = onClick,
        ) {
            SettingRowContent(icon, title, summary, valueText)
        }
        return
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        colors = CardColors(
            color = if (hasBackground) {
                lerp(MiuixTheme.colorScheme.surface, StateAccent, 0.12f).copy(alpha = 0.75f)
            } else {
                MiuixTheme.colorScheme.surface
            },
            contentColor = MiuixTheme.colorScheme.onSurface,
        ),
        onClick = onClick,
    ) {
        SettingRowContent(icon, title, summary, valueText)
    }
}

@Composable
private fun SettingRowContent(
    icon: ImageVector,
    title: String,
    summary: String,
    valueText: String?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = StateAccent,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (summary.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    summary,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        if (valueText != null) {
            Text(
                valueText,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.size(8.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
internal fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    glass: Boolean = false,
    backdrop: Backdrop,
    hasBackground: Boolean = false,
) {
    SettingCard(
        glass = glass,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        hasBackground = hasBackground,
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = StateAccent,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    summary,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            GlassSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                glass = glass,
                backdrop = backdrop,
            )
        }
    }
}

/** Large square status card, the BilimaxSync service/target-device card equivalent. */
@Composable
internal fun SquareStatusCard(
    title: String,
    statusText: String,
    detail: String,
    secondaryText: String?,
    accent: Color,
    backgroundIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glass: Boolean = false,
    hasBackground: Boolean = false,
    backdrop: Backdrop,
) {
    val content: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
            Icon(
                imageVector = backgroundIcon,
                contentDescription = null,
                tint = accent.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 20.dp, y = 24.dp)
                    .size(114.dp),
            )
            Column(Modifier.padding(16.dp)) {
                Text(
                    title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    statusText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    detail,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                secondaryText?.takeIf { it.isNotEmpty() }?.let { name ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = accent,
                    )
                }
            }
        }
    }
    if (glass && GlassCapabilities.canRefract &&
        GlassSceneState.isEnabled(LocalGlassScene.current)
    ) {
        GlassSurface(
            accent = accent,
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            tintAlpha = 0.14f,
            borderAlpha = 0.24f,
        ) {
            content()
        }
        return
    }
    Card(
        modifier = modifier,
        cornerRadius = 18.dp,
        colors = CardColors(
            color = if (hasBackground) {
                lerp(MiuixTheme.colorScheme.surface, accent, 0.12f).copy(alpha = 0.75f)
            } else {
                accent.copy(alpha = 0.14f)
            },
            contentColor = MiuixTheme.colorScheme.onSurface,
        ),
        pressFeedbackType = PressFeedbackType.Tilt,
        showIndication = true,
        onClick = onClick,
    ) {
        content()
    }
}

/** Right-column function entry: tinted card with icon + label. */
@Composable
internal fun ActionEntryButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    glass: Boolean = false,
    hasBackground: Boolean = false,
    backdrop: Backdrop,
    onClick: () -> Unit,
) {
    if (glass && GlassCapabilities.canRefract &&
        GlassSceneState.isEnabled(LocalGlassScene.current)
    ) {
        GlassSurface(
            accent = accent,
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
        ) {
            ActionEntryContent(icon = icon, label = label, accent = accent)
        }
        return
    }
    Card(
        modifier = modifier,
        cornerRadius = 18.dp,
        colors = CardColors(
            color = if (hasBackground) {
                lerp(MiuixTheme.colorScheme.surface, accent, 0.10f).copy(alpha = 0.75f)
            } else {
                accent.copy(alpha = 0.10f)
            },
            contentColor = MiuixTheme.colorScheme.onSurface,
        ),
        pressFeedbackType = PressFeedbackType.Tilt,
        showIndication = true,
        onClick = onClick,
    ) {
        ActionEntryContent(icon = icon, label = label, accent = accent)
    }
}

@Composable
private fun ActionEntryContent(
    icon: ImageVector,
    label: String,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** Full-width bottom bar button, matching BilimaxSync's home actions. */
@Composable
internal fun GlassBarButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    glass: Boolean,
    backdrop: Backdrop,
) {
    if (glass && GlassCapabilities.canRefract &&
        GlassSceneState.isEnabled(LocalGlassScene.current)
    ) {
        GlassSurface(
            accent = accent,
            onClick = onClick,
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
            pressedScale = 1.04f,
            tintAlpha = 0.20f,
            borderAlpha = 0.38f,
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, modifier = Modifier.size(18.dp), tint = accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent,
                )
            }
        }
        return
    }
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            color = accent,
            contentColor = Color.White,
        ),
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp), tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
}

/** Shared sub-page scaffold: collapsed top bar + transparent content for glass/background. */
@Composable
internal fun SubPageScaffold(
    title: String,
    onBack: (() -> Unit)?,
    transparent: Boolean = false,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val containerColor = if (transparent) Color.Transparent else MiuixTheme.colorScheme.surface
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = title,
                color = containerColor,
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = bottomBar,
        containerColor = containerColor,
    ) { padding ->
        content(padding)
    }
}
