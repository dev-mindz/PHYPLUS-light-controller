package com.h4control.effects.builtin

import com.h4control.effects.*

/** Double-thump heartbeat pulse with a short rest. */
internal object Heartbeat : LightEffect(
    title = "HEARTBEAT",
    subtitle = "Double-thump pulse",
    glyph = Glyph.VITAL_SIGNS,
    order = 310,
    blendInMs = 300L,
) {
    /** Plays one beat ramp up and down on the given lamps. */
    private suspend fun Lights.thump(peak: Float, riseMs: Long, fallMs: Long) {
        val step = 30L
        val upSteps = (riseMs / step).coerceAtLeast(1)
        for (i in 1..upSteps) {
            on(lamps, peak * i / upSteps)
            wait(step)
        }
        val downSteps = (fallMs / step).coerceAtLeast(1)
        for (i in downSteps - 1 downTo 0) {
            on(lamps, peak * i / downSteps)
            wait(step)
        }
    }

    override suspend fun Lights.play() {
        forever {
            val beat = half.coerceAtLeast(60L)
            thump(100f, beat / 2, beat)
            wait(beat / 2)
            thump(65f, beat / 2, beat * 2)
            off(lamps)
            wait(beat * 2)
        }
    }
}
