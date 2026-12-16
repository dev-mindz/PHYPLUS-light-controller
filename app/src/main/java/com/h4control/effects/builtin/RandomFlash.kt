package com.h4control.effects.builtin

import com.h4control.effects.*

/** Drop-in example: one or two random lamps flash at a time, never the same lamp twice in a row. */
internal object RandomFlash : LightEffect(
    title = "RANDOM FLASH",
    subtitle = "Random lamps flash",
    glyph = Glyph.AUTO_AWESOME,
    order = 200,
) {
    override suspend fun Lights.play() {
        var last: Lamp? = null
        forever {
            val pick = lamps.filter { it != last || lamps.size == 1 }.random(random)
            last = pick
            allOff()
            on(pick)
            if (lamps.size > 3 && random.nextBoolean()) on(lamps.filter { it != pick }.random(random))
            wait(flash)
            allOff()
            wait(half)
        }
    }
}
