package com.phigros.query.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Unified press state: 0 = released, 1 = fully pressed.
 * Readers only touch the value inside graphicsLayer / drawBehind so the
 * composition does not restart every frame.
 */
internal class ElasticPressState(
    private val scope: CoroutineScope,
    private val dampingRatio: () -> Float = { Spring.DampingRatioMediumBouncy },
) {
    val press = Animatable(0f)

    fun pressDown() {
        scope.launch {
            press.animateTo(1f, spring(dampingRatio = dampingRatio(), stiffness = 1000f))
        }
    }

    fun release() {
        scope.launch {
            press.animateTo(0f, spring(dampingRatio = 1f, stiffness = 1000f))
        }
    }
}

/**
 * Observe only, never consume: take the down event in the Initial pass, then
 * watch the Initial pass for release. Clickables consume in the Main pass, so
 * stopping on a consumed event would cancel the press animation immediately.
 */
internal suspend fun PointerInputScope.trackElasticPress(
    state: ElasticPressState,
    onPressedChange: (Boolean) -> Unit,
) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    onPressedChange(true)
    state.pressDown()

    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        if (event.changes.size > 1) break
        if (event.changes.none { it.pressed }) break
    }

    onPressedChange(false)
    state.release()
}
