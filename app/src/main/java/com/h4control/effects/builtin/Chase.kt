package com.h4control.effects.builtin

import com.h4control.effects.*

/** Drop-in example: one lamp at a time runs along the grid and starts over (no bounce). */
internal object Chase : LightEffect(
    title = "CHASE",
    subtitle = "One lamp runs along",
    glyph = Glyph.DOUBLE_ARROW,
    order = 210,
) {
    override suspend fun Lights.play() {
        // Synced: every lamp is one group, so they all blink together.
        val steps = if (synced) listOf(lamps) else path.map { listOf(it) }
        forever {
            for (step in steps) {
                allOff()
                on(step)
                wait(half)
                if (steps.size == 1) { allOff(); wait(half) }
            }
        }
    }
}
