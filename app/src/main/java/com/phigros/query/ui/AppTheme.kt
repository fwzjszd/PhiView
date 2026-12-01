package com.phigros.query.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.phigros.query.R
import com.phigros.query.data.SettingsStore
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles

// Status colors shared by every screen, matching the BilimaxSync language.
val StateSuccess = Color(0xFF22C55E)
val StateWarning = Color(0xFFF59E0B)
val StateDanger = Color(0xFFFF5A5F)
val StateAccent = Color(0xFF3B82F6)
val StatePurple = Color(0xFF8B5CF6)
val StateCyan = Color(0xFF22D3EE)

@Immutable
data class AppUiColors(
    val isDark: Boolean,
    val glassEnabled: Boolean,
    val cardColor: Color,
    val heroColor: Color,
    val heroText: Color,
    val heroSecondaryText: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val danger: Color,
    val success: Color,
)

val LocalAppUiColors = staticCompositionLocalOf {
    AppUiColors(
        isDark = true,
        glassEnabled = false,
        cardColor = Color(0xFF14161F),
        heroColor = Color(0xFF243C7A),
        heroText = Color.White,
        heroSecondaryText = Color.White.copy(alpha = 0.65f),
        primaryText = Color.White,
        secondaryText = Color.White.copy(alpha = 0.62f),
        accent = StateAccent,
        danger = StateDanger,
        success = StateSuccess,
    )
}

private val sairaFamily: FontFamily by lazy {
    FontFamily(Font(R.font.saira_regular, FontWeight.Normal))
}

private fun appTextStyles(): TextStyles {
    val base = defaultTextStyles()
    return base.copy(
        main = base.main.copy(fontFamily = sairaFamily),
        paragraph = base.paragraph.copy(fontFamily = sairaFamily),
        body1 = base.body1.copy(fontFamily = sairaFamily),
        body2 = base.body2.copy(fontFamily = sairaFamily),
        button = base.button.copy(fontFamily = sairaFamily),
        footnote1 = base.footnote1.copy(fontFamily = sairaFamily),
        footnote2 = base.footnote2.copy(fontFamily = sairaFamily),
        headline1 = base.headline1.copy(fontFamily = sairaFamily),
        headline2 = base.headline2.copy(fontFamily = sairaFamily),
        subtitle = base.subtitle.copy(fontFamily = sairaFamily),
        title1 = base.title1.copy(fontFamily = sairaFamily),
        title2 = base.title2.copy(fontFamily = sairaFamily),
        title3 = base.title3.copy(fontFamily = sairaFamily),
        title4 = base.title4.copy(fontFamily = sairaFamily),
    )
}

/** Force text colors only; buttons and semantic accent colors stay untouched. */
private fun Colors.withFontColor(mode: String): Colors = when (mode) {
    SettingsStore.FONT_WHITE -> copy(
        onBackground = Color.White,
        onBackgroundVariant = Color.White.copy(alpha = 0.84f),
        onSurface = Color.White,
        onSurfaceSecondary = Color.White.copy(alpha = 0.82f),
        onSurfaceVariantSummary = Color.White.copy(alpha = 0.72f),
        onSurfaceVariantActions = Color.White,
        disabledOnSurface = Color.White.copy(alpha = 0.38f),
        onSurfaceContainer = Color.White,
        onSurfaceContainerVariant = Color.White.copy(alpha = 0.82f),
        onSurfaceContainerHigh = Color.White,
        onSurfaceContainerHighest = Color.White,
    )
    SettingsStore.FONT_BLACK -> copy(
        onBackground = Color.Black,
        onBackgroundVariant = Color.Black.copy(alpha = 0.84f),
        onSurface = Color.Black,
        onSurfaceSecondary = Color.Black.copy(alpha = 0.82f),
        onSurfaceVariantSummary = Color.Black.copy(alpha = 0.72f),
        onSurfaceVariantActions = Color.Black,
        disabledOnSurface = Color.Black.copy(alpha = 0.38f),
        onSurfaceContainer = Color.Black,
        onSurfaceContainerVariant = Color.Black.copy(alpha = 0.82f),
        onSurfaceContainerHigh = Color.Black,
        onSurfaceContainerHighest = Color.Black,
    )
    else -> this
}

@Composable
fun PhigrosTheme(
    themeModeValue: String,
    fontColorValue: String,
    glassEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val controller = remember(themeModeValue) {
        ThemeController(
            when (themeModeValue) {
                SettingsStore.MODE_LIGHT -> ColorSchemeMode.Light
                SettingsStore.MODE_DARK -> ColorSchemeMode.Dark
                else -> ColorSchemeMode.System
            },
        )
    }
    val baseColors = controller.currentColors()
    val colors = remember(baseColors, fontColorValue) {
        baseColors.withFontColor(fontColorValue)
    }
    val textStyles = remember { appTextStyles() }

    MiuixTheme(colors = colors, textStyles = textStyles) {
        val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f ||
            (themeModeValue == SettingsStore.MODE_SYSTEM && isSystemInDarkTheme())
        val uiColors = AppUiColors(
            isDark = isDark,
            glassEnabled = glassEnabled,
            cardColor = MiuixTheme.colorScheme.surface,
            heroColor = if (isDark) Color(0xE2233B78) else Color(0xFFE4EDFF),
            heroText = if (isDark) Color.White else Color(0xFF0C1B3A),
            heroSecondaryText = if (isDark) {
                Color.White.copy(alpha = 0.66f)
            } else {
                Color(0xFF0C1B3A).copy(alpha = 0.62f)
            },
            primaryText = MiuixTheme.colorScheme.onSurface,
            secondaryText = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            accent = StateAccent,
            danger = StateDanger,
            success = StateSuccess,
        )
        val view = LocalView.current

        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }

        CompositionLocalProvider(
            LocalAppUiColors provides uiColors,
            content = content,
        )
    }
}
