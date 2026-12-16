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
        forever {
            for (lamp in path) {
                allOff()
                on(lamp)
                wait(half)
                if (path.size == 1) { allOff(); wait(half) } // one lamp (or Synced): blink
            }
        }
    }
}
