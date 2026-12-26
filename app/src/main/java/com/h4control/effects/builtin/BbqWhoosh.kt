package com.h4control.effects.builtin

import com.h4control.effects.*

/** Stubborn BBQ refusing to light, clicking endlessly until the gas erupts in a giant whoosh. */
internal object BbqWhoosh : LightEffect(
    title = "BBQ WHOOSH",
    subtitle = "Clicks, gas & fireball",
    glyph = Glyph.HEAT,
    order = 360,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val spark: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val flame: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Frustrated piezo igniter clicks... nothing happens
            repeat(4) {
                val post = if (synced || lamps.size == 1) lamps else listOf(lamps.first())
                for (lamp in post) paint(lamp, spark(lamp), 95f)
                wait(25L)
                allOff()
                wait((half * 1.1f).toLong().coerceAtLeast(105L))
            }

            // Quiet gas build-up...
            allOff()
            wait((half * 1.5f).toLong().coerceAtLeast(150L))

            // WHOOSH! Eyebrow-singeing fireball
            for (lamp in lamps) paint(lamp, spark(lamp), 100f)
            wait(85L)
            for (lamp in lamps) paint(lamp, flame(lamp), 100f)
            wait(110L)

            // Steady glowing charcoal embers
            for (level in listOf(75f, 55f, 40f, 30f)) {
                for (lamp in lamps) paint(lamp, flame(lamp), level)
                wait((half * 0.8f).toLong().coerceAtLeast(75L))
            }
            allOff()
            wait((half * 2).coerceAtLeast(200L))
        }
    }
}
