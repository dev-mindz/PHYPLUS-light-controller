package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Heartbeat: two quick flashes per side, then a pause. */
internal object DoubleTap : EffectSpec(
    title = "DOUBLE TAP", subtitle = "Heartbeat twin flash", glyph = Glyph.DOUBLE_ARROW, order = 130,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val groups = if (sync || b.isEmpty()) listOf(t) else listOf(a, b)
            show(t, false)
            while (true) {
                for (g in groups) {
                    val tap = (periodMs() / 6).coerceIn(30, 85)
                    val pause = (periodMs() * 0.75).toLong().coerceAtLeast(120)
                    show(t - g.toSet(), false)
                    repeat(2) {
                        show(g, true); delay(tap)
                        show(g, false); delay(tap)
                    }
                    delay(pause)
                }
                nextRound()
            }
        }
    }
}
