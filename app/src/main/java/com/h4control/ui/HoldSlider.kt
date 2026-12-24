package com.h4control.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp

/** The number on an open track, the same on every hold slider (owner's choice: 16 sp bold). */
val HoldSliderValueStyle: TextStyle
    @Composable get() = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)

/**
 * Preset buttons that morph into one continuous track when held.
 * Tap = [onTap] with the x-fraction (0 = left … 1 = right) of the touch.
 * Hold ≥ 200 ms = haptic tick, then [onSlide] follows the finger (final = true on release).
 */
@Composable
fun HoldSlider(
    enabled: Boolean,
    height: Dp,
    onTap: (Float) -> Unit,
    onSlide: (fraction: Float, final: Boolean) -> Unit,
    track: @Composable (fraction: Float) -> Unit,
    presets: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var sliding by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(0f) }
    val tap by rememberUpdatedState(onTap)
    val slide by rememberUpdatedState(onSlide)
    val isEnabled by rememberUpdatedState(enabled)

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.4f)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // Consume so the screen-level triple-tap (panic reset) never sees these taps, also while disabled.
                    down.consume()
                    if (!isEnabled) return@awaitEachGesture
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    fun frac(x: Float) = (x / w).coerceIn(0f, 1f)

                    // 0 = held long enough, 1 = released (tap), 2 = cancelled
                    var outcome = 0
                    withTimeoutOrNull(200) {
                        val up = waitForUpOrCancellation()
                        up?.consume()
                        outcome = if (up != null) 1 else 2
                    }
                    when (outcome) {
                        1 -> tap(frac(down.position.x))
                        0 -> {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            sliding = true
                            fraction = frac(down.position.x)
                            slide(fraction, false)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val f = frac(ch.position.x)
                                if (f != fraction) {
                                    fraction = f
                                    slide(f, false)
                                }
                                ch.consume()
                            }
                            slide(fraction, true)
                            sliding = false
                        }
                        else -> Unit
                    }
                }
            },
    ) {
        AnimatedContent(
            targetState = sliding,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
            label = "morph",
        ) { isSliding ->
            if (isSliding) track(fraction) else presets()
        }
    }
}
