package com.phigros.query.glass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.phigros.query.data.SettingsStore

/**
 * Glass scenes: a bitmask stores disabled scenes, 0 means everything is enabled.
 * Only append bits so old preferences naturally inherit new scenes as enabled.
 */
internal enum class GlassScene(val bit: Int, val title: String, val summary: String) {
    HOME_CARDS(1, "首页卡片", "首页信息流卡片与行动按钮"),
    SETTINGS_CARDS(2, "设置页卡片", "设置页的卡片与开关行"),
    SUB_PAGE_CARDS(4, "子页面卡片", "概览、背景图、关于等页面"),
    BOTTOM_DOCK(8, "底部导航", "胶囊底栏的导轨与滑块"),
    SEGMENTED(16, "分段选择器", "分段控件的轨道与滑块");
}

internal object GlassSceneState {

    var disabledMask by mutableIntStateOf(0)
        private set

    fun isEnabled(scene: GlassScene): Boolean = disabledMask and scene.bit == 0

    fun setEnabled(scene: GlassScene, enabled: Boolean) {
        disabledMask = if (enabled) {
            disabledMask and scene.bit.inv()
        } else {
            disabledMask or scene.bit
        }
    }

    fun load(store: SettingsStore) {
        disabledMask = store.glassDisabledMask
    }

    fun save(store: SettingsStore) {
        store.glassDisabledMask = disabledMask
    }
}

/** Scene of the current screen; provided by each screen root, read-only for cards. */
internal val LocalGlassScene = staticCompositionLocalOf { GlassScene.HOME_CARDS }
