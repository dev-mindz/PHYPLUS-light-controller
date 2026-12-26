package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlin.math.abs

/** Dark rumble punctuated by random localized or full-grid lightning strikes. */
internal object ThunderStorm : LightEffect(
    title = "THUNDERSTORM",
    subtitle = "Random lightning strikes",
    glyph = Glyph.THUNDERSTORM,
    order = 410,
    flags = ColorFlags(multicolor = true),
) {
    /** Computes the grid distance between two lamps for splash strikes. */
    private fun distance(a: Lamp, b: Lamp): Int = abs(a.row - b.row) + abs(a.col - b.col)

    /** Picks a random lightning intensity profile around an epicenter lamp. */
    private fun Lights.pickStrike(): Map<Lamp, Float> {
        if (synced || lamps.size == 1) {
            return lamps.associateWith { 100f }
        }
        val epicenter = lamps[random.nextInt(lamps.size)]
        val roll = random.nextInt(10)
        return when {
            roll < 4 -> mapOf(epicenter to 100f)
            roll < 8 -> lamps
                .filter { distance(it, epicenter) <= 1 }
                .associateWith { if (it == epicenter) 100f else 70f }
            else -> lamps.associateWith { if (it == epicenter) 100f else 85f }
        }
    }

    override suspend fun Lights.play() {
        forever {
            val strikeColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Calm dark rumble before the strike
            val sky: (Lamp) -> Float = { lamp -> if (multicolor) YELLOW else strikeColor(lamp) }
            for (lamp in lamps) paint(lamp, sky(lamp), 12f)
            wait(random.nextLong(half * 2, half * 5).coerceAtLeast(180L))

            val strike = pickStrike()

            // Primary flash + quick after-strike
            for ((lamp, level) in strike) paint(lamp, strikeColor(lamp), level)
            wait(flash.coerceAtLeast(35L))
            for (lamp in strike.keys) paint(lamp, sky(lamp), 10f)
            wait(random.nextLong(40L, 90L))
            for ((lamp, level) in strike) paint(lamp, strikeColor(lamp), (level * 0.85f))
            wait((flash + 20L).coerceAtLeast(50L))
            for (lamp in lamps) paint(lamp, sky(lamp), 8f)
            wait(half.coerceAtLeast(80L))
        }
    }
}
