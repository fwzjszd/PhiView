package com.phigros.query.glass

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Glass capability probe: refraction needs RuntimeShader (API 33+), blur needs
 * RenderEffect (API 31+). Older devices fall back to solid surfaces instead of
 * pretending to refract.
 */
internal object GlassCapabilities {

    val canRefract: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val canBlur: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun isLowRam(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.isLowRamDevice
    }
}
