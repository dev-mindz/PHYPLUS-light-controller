package com.h4control.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Press and hold for [durationMs] to fire [onComplete] once. [onProgress] gets 0..1 while
 * holding and 0 on release. A quick tap fires [onShortTap] (used to explain the gesture).
 * Callbacks must not capture changing composition values (they are bound once).
 */
fun Modifier.holdFor(
    durationMs: Long,
    onProgress: (Float) -> Unit,
    onComplete: () -> Unit,
    onShortTap: () -> Unit = {},
): Modifier = pointerInput(durationMs) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        val t0 = System.currentTimeMillis()
        var done = false
        while (true) {
            val ev = withTimeoutOrNull(16) { awaitPointerEvent() }
            if (ev != null) {
                ev.changes.forEach { it.consume() }
                if (ev.changes.none { it.pressed }) break
            }
            val p = ((System.currentTimeMillis() - t0) / durationMs.toFloat()).coerceAtMost(1f)
            if (!done) onProgress(p)
            if (!done && p >= 1f) {
                done = true
                onComplete()
            }
        }
        onProgress(0f)
        if (!done && System.currentTimeMillis() - t0 < 400) onShortTap()
    }
}
