package com.h4control.effects.builtin

import com.h4control.effects.*

/** Cozy organic crackling fire with occasional bright ember pops. */
internal object Campfire : LightEffect(
    title = "CAMPFIRE",
    subtitle = "Warm crackling embers",
    glyph = Glyph.LOCAL_FIRE_DEPARTMENT,
    order = 340,
    blendInMs = 500L,
    invertible = false,
) {
    override suspend fun Lights.play() {
        forever {
            for (lamp in lamps) {
                val baseLevel = random.nextInt(28, 72).toFloat()
                val flare = if (random.nextInt(10) == 0) random.nextInt(20, 29).toFloat() else 0f
                val level = (baseLevel + flare).coerceAtMost(100f)
                val color = when {
                    multicolor -> YELLOW + random.nextInt(0, 32).toFloat()
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
                paint(lamp, color, level)
            }
            wait(random.nextLong(45L, 120L))
        }
    }
}
