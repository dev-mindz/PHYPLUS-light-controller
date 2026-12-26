package com.h4control.effects.builtin

import com.h4control.effects.*

/** Warm flickering birthday candles waiting for a wish, then blown out one gust at a time. */
internal object BirthdayCandles : LightEffect(
    title = "BIRTHDAY BLOW",
    subtitle = "Warm glow blown out",
    glyph = Glyph.CANDLE,
    order = 300,
    blendInMs = 300L,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val flame: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Gentle flickering candles during the birthday song
            repeat(5) {
                for (lamp in lamps) paint(lamp, flame(lamp), random.nextInt(55, 88).toFloat())
                wait((half * 0.6f).toLong().coerceAtLeast(55L))
            }

            // Deep breath... pause
            for (lamp in lamps) paint(lamp, flame(lamp), 95f)
            wait((half * 0.9f).toLong().coerceAtLeast(85L))

            // Gust blows the candles out sequentially
            val row = if (synced || lamps.size == 1) listOf(lamps) else path.map { listOf(it) }
            val stillLit = lamps.toMutableList()
            for (step in row) {
                for (lamp in stillLit) paint(lamp, flame(lamp), 75f)
                wait(45L)
                off(step)
                stillLit.removeAll(step)
                wait((half * 0.5f).toLong().coerceAtLeast(45L))
            }

            // Smoke & wish silence in the dark
            allOff()
            wait((half * 3.5f).toLong().coerceAtLeast(350L))
        }
    }
}
