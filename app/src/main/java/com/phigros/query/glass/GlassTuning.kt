package com.phigros.query.glass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.shadow.InnerShadow
import com.phigros.query.data.SettingsStore

/** Individual parameter; used to grey out values a glass group does not draw. */
internal enum class GlassParam {
    BLUR, TINT, LENS_HEIGHT, LENS_AMOUNT, DEPTH, CHROMATIC, HIGHLIGHT, INNER_SHADOW, VIBRANCY, BOUNCY
}

/** Tuning group: which family of glass surfaces the lab is editing. */
internal enum class GlassGroup(val key: String, val label: String, val desc: String) {
    THUMB("thumb", "滑块", "底栏上滑动选择的块、设置页分段选择的选中块"),
    TRACK("track", "导轨", "底栏的导轨、设置页分段选择的轨道"),
    BUTTON("button", "触控按钮", "首页按钮卡片、设置页选项卡片与开关");

    /** Whether this group actually draws the parameter; unsupported ones are greyed out. */
    fun supports(param: GlassParam): Boolean = when (param) {
        GlassParam.INNER_SHADOW -> this != THUMB
        else -> true
    }
}

/** One group of glass parameters. */
internal class GlassSpec {
    var blurDp by mutableStateOf(8f)
    var lensHeightDp by mutableStateOf(18f)
    var lensAmountDp by mutableStateOf(20f)
    var tintAlpha by mutableStateOf(0.04f)
    var chromatic by mutableStateOf(true)
    var depth by mutableStateOf(false)
    var vibrancy by mutableStateOf(true)
    var highlight by mutableStateOf(true)
    var innerShadow by mutableStateOf(true)
    var bouncy by mutableStateOf(true)

    fun encode(): String = listOf(
        blurDp, lensHeightDp, lensAmountDp, tintAlpha,
        chromatic, depth, vibrancy, highlight, innerShadow, bouncy
    ).joinToString(",")

    fun decode(raw: String) {
        val f = raw.split(',')
        if (f.size < 10) return
        f[0].toFloatOrNull()?.let { blurDp = it }
        f[1].toFloatOrNull()?.let { lensHeightDp = it }
        f[2].toFloatOrNull()?.let { lensAmountDp = it }
        f[3].toFloatOrNull()?.let { tintAlpha = it }
        f[4].toBooleanStrictOrNull()?.let { chromatic = it }
        f[5].toBooleanStrictOrNull()?.let { depth = it }
        f[6].toBooleanStrictOrNull()?.let { vibrancy = it }
        f[7].toBooleanStrictOrNull()?.let { highlight = it }
        f[8].toBooleanStrictOrNull()?.let { innerShadow = it }
        f[9].toBooleanStrictOrNull()?.let { bouncy = it }
    }

    fun applyPreset(index: Int) {
        when (index) {
            // Power saving: disable expensive effects, keep only a light lens.
            0 -> {
                blurDp = 2f; lensHeightDp = 10f; lensAmountDp = 10f
                chromatic = false; depth = false; vibrancy = false
                tintAlpha = 0.02f; highlight = false; innerShadow = false; bouncy = false
            }
            // Extreme: stronger blur/refraction, depth and chromatic aberration.
            2 -> {
                blurDp = 12f; lensHeightDp = 30f; lensAmountDp = 36f
                chromatic = true; depth = true; vibrancy = true
                tintAlpha = 0.06f; highlight = true; innerShadow = true; bouncy = true
            }
            else -> {
                blurDp = 8f; lensHeightDp = 18f; lensAmountDp = 20f
                chromatic = true; depth = false; vibrancy = true
                tintAlpha = 0.04f; highlight = true; innerShadow = true; bouncy = true
            }
        }
    }
}

internal object GlassTuning {

    /** Slider: values tuned on device. */
    val thumb = GlassSpec().apply {
        blurDp = 20f; lensHeightDp = 5.5f; lensAmountDp = 6.3f; tintAlpha = 0.2f
        chromatic = true; depth = true; vibrancy = true
        highlight = true; innerShadow = true; bouncy = true
    }

    /** Rail: values tuned on device. */
    val track = GlassSpec().apply {
        blurDp = 22f; lensHeightDp = 30.7f; lensAmountDp = 13.3f; tintAlpha = 0.044f
        chromatic = true; depth = true; vibrancy = true
        highlight = true; innerShadow = true; bouncy = true
    }

    /** Touch buttons: values tuned on device. */
    val button = GlassSpec().apply {
        blurDp = 8f; lensHeightDp = 17.9f; lensAmountDp = 20f; tintAlpha = 0.0435f
        chromatic = true; depth = true; vibrancy = true
        highlight = true; innerShadow = true; bouncy = true
    }

    /** Group currently being edited in the lab. */
    var editing by mutableStateOf(GlassGroup.THUMB)

    fun spec(group: GlassGroup): GlassSpec = when (group) {
        GlassGroup.THUMB -> thumb
        GlassGroup.TRACK -> track
        GlassGroup.BUTTON -> button
    }

    fun load(store: SettingsStore) {
        GlassGroup.entries.forEach { group ->
            val raw = store.glassSpecOf(group.key)
            if (raw.isNotBlank()) spec(group).decode(raw)
        }
    }

    fun save(store: SettingsStore) {
        GlassGroup.entries.forEach { group -> store.setGlassSpec(group.key, spec(group).encode()) }
    }

    fun applyPreset(index: Int, store: SettingsStore) {
        GlassGroup.entries.forEach { spec(it).applyPreset(index) }
        save(store)
    }
}

/** Inner shadow for card/button glass: small radius and offset to avoid a grey band. */
internal val CardInnerShadow = InnerShadow(
    radius = 5.dp,
    offset = DpOffset(0.dp, 3.dp),
    color = Color.Black.copy(alpha = 0.10f)
)
