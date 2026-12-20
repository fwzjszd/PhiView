package com.phigros.query.data

import android.content.Context

data class AppSettings(
    val themeMode: String = SettingsStore.MODE_SYSTEM,
    val fontColorMode: String = SettingsStore.FONT_INVERSE,
    val glassEnabled: Boolean = false,
    val sessionToken: String = "",
    val globalServer: Boolean = false,
    val autoQuery: Boolean = true,
)

/**
 * Lightweight preference store shared by the whole app.
 *
 * Theme / token / server switches live in [AppSettings]; the liquid-glass tuning
 * values and the user's background collection are read and written directly by
 * the glass lab and the background picker.
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("phigros_query_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        themeMode = prefs.getString(KEY_THEME, MODE_SYSTEM) ?: MODE_SYSTEM,
        fontColorMode = prefs.getString(KEY_FONT_COLOR, FONT_INVERSE) ?: FONT_INVERSE,
        glassEnabled = prefs.getBoolean(KEY_GLASS, false),
        sessionToken = prefs.getString(KEY_TOKEN, "").orEmpty(),
        globalServer = prefs.getBoolean(KEY_GLOBAL, false),
        autoQuery = prefs.getBoolean(KEY_AUTO_QUERY, true),
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_THEME, settings.themeMode)
            .putString(KEY_FONT_COLOR, settings.fontColorMode)
            .putBoolean(KEY_GLASS, settings.glassEnabled)
            .putString(KEY_TOKEN, settings.sessionToken)
            .putBoolean(KEY_GLOBAL, settings.globalServer)
            .putBoolean(KEY_AUTO_QUERY, settings.autoQuery)
            .apply()
    }

    /** Current custom background file name; blank means the default theme background. */
    var backgroundSelection: String
        get() = prefs.getString(KEY_BACKGROUND_SELECTED, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BACKGROUND_SELECTED, value).apply()
        }

    /** Background blur in dp (0 = off). */
    var backgroundBlur: Float
        get() = prefs.getFloat(KEY_BACKGROUND_BLUR, 0f).coerceIn(0f, 30f)
        set(value) {
            prefs.edit().putFloat(KEY_BACKGROUND_BLUR, value.coerceIn(0f, 30f)).apply()
        }

    /** Black mask applied over the background, 0 = transparent, 1 = black. */
    var backgroundMask: Float
        get() = prefs.getFloat(KEY_BACKGROUND_MASK, 0f).coerceIn(0f, 1f)
        set(value) {
            prefs.edit().putFloat(KEY_BACKGROUND_MASK, value.coerceIn(0f, 1f)).apply()
        }

    /** File names of user-added backgrounds, in insertion order. */
    var customBackgrounds: List<String>
        get() = prefs.getString(KEY_CUSTOM_BACKGROUNDS, "").orEmpty()
            .split('\n')
            .filter { it.isNotBlank() }
        set(value) {
            prefs.edit()
                .putString(KEY_CUSTOM_BACKGROUNDS, value.filter { it.isNotBlank() }.joinToString("\n"))
                .apply()
        }

    /** Liquid glass scene bitmask: bits that are set are disabled, 0 = every scene enabled. */
    var glassDisabledMask: Int
        get() = prefs.getInt(KEY_GLASS_DISABLED_MASK, 0)
        set(value) {
            prefs.edit().putInt(KEY_GLASS_DISABLED_MASK, value).apply()
        }

    /** Whether the first-launch user agreement has been accepted. */
    var agreementAccepted: Boolean
        get() = prefs.getBoolean(KEY_AGREEMENT, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AGREEMENT, value).apply()
        }

    /**
     * RKS points recorded locally on every successful query. TapTap only keeps
     * one latest save, so the cloud history alone cannot show growth.
     */
    var localRksHistory: List<RksPoint>
        get() = prefs.getString(KEY_RKS_HISTORY, "").orEmpty()
            .lineSequence()
            .mapNotNull { line ->
                val timestamp = line.substringBefore(':', "").toLongOrNull() ?: return@mapNotNull null
                val rks = line.substringAfter(':', "").toDoubleOrNull() ?: return@mapNotNull null
                RksPoint(timestamp, rks)
            }
            .toList()
        set(value) {
            val text = value.takeLast(MAX_RKS_POINTS)
                .joinToString("\n") { "${it.timestamp}:${it.rks}" }
            prefs.edit().putString(KEY_RKS_HISTORY, text).apply()
        }

    /** Release tag the user chose to ignore for the automatic update prompt. */
    var ignoredUpdateTag: String
        get() = prefs.getString(KEY_IGNORED_UPDATE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_IGNORED_UPDATE, value).apply()
        }

    /**
     * Chart-player timing offset in milliseconds (Rizline-style): positive
     * delays the simulated hit feedback behind the falling notes, negative
     * advances it. Range ±[MAX_CHART_OFFSET_MS], clamped on write.
     */
    var chartAudioOffsetMs: Int
        get() = prefs.getInt(KEY_CHART_AUDIO_OFFSET_MS, 0)
            .coerceIn(-MAX_CHART_OFFSET_MS, MAX_CHART_OFFSET_MS)
        set(value) {
            prefs.edit()
                .putInt(KEY_CHART_AUDIO_OFFSET_MS, value.coerceIn(-MAX_CHART_OFFSET_MS, MAX_CHART_OFFSET_MS))
                .apply()
        }

    /** Tuning values for one glass group (thumb / track / button). */
    fun glassSpecOf(group: String): String = prefs.getString("glass_spec_$group", "").orEmpty()

    fun setGlassSpec(group: String, value: String) {
        prefs.edit().putString("glass_spec_$group", value).apply()
    }

    companion object {
        const val MODE_SYSTEM = "system"
        const val MODE_LIGHT = "light"
        const val MODE_DARK = "dark"

        const val FONT_INVERSE = "inverse"
        const val FONT_WHITE = "white"
        const val FONT_BLACK = "black"

        private const val KEY_THEME = "theme_mode"
        private const val KEY_FONT_COLOR = "font_color_mode"
        private const val KEY_GLASS = "glass_enabled"
        private const val KEY_TOKEN = "session_token"
        private const val KEY_GLOBAL = "global_server"
        private const val KEY_AUTO_QUERY = "auto_query"
        private const val KEY_BACKGROUND_SELECTED = "background_selected"
        private const val KEY_BACKGROUND_BLUR = "background_blur"
        private const val KEY_BACKGROUND_MASK = "background_mask"
        private const val KEY_CUSTOM_BACKGROUNDS = "custom_backgrounds"
        private const val KEY_GLASS_DISABLED_MASK = "glass_disabled_mask"
        private const val KEY_AGREEMENT = "agreement_accepted"
        private const val KEY_RKS_HISTORY = "rks_history"
        private const val KEY_IGNORED_UPDATE = "ignored_update_tag"
        private const val KEY_CHART_AUDIO_OFFSET_MS = "chart_audio_offset_ms"
        const val MAX_CHART_OFFSET_MS = 500
        private const val MAX_RKS_POINTS = 500
    }
}
