package com.h4control.effects.builtin

import com.h4control.effects.*

/** A roulette ball spinning furiously around the wheel, slowing tick by tick, and dropping squarely onto zero. */
internal object RouletteGreenZero : LightEffect(
    title = "ROULETTE",
    subtitle = "Spins, slows and lands",
    glyph = Glyph.CYCLONE,
    order = 250,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val ball: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val zero: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            val wheel = if (synced || lamps.size == 1) listOf(lamps) else path.map { listOf(it) }
            var tickMs = half / 4 // 30 ms at the default speed
            repeat(4) {
                for (step in wheel) {
                    allOff()
                    for (lamp in step) paint(lamp, ball(lamp), 90f)
                    wait(tickMs)
                }
                tickMs = (tickMs * 1.48f).toLong().coerceAtMost(half * 5 / 4)
            }

            // Drops into a pocket: hold it lit
            val pocket = if (synced || lamps.size == 1) lamps else listOf(lamps.last())
            for (lamp in pocket) paint(lamp, zero(lamp), 100f)
            wait((half * 2.2f).toLong().coerceAtLeast(220L))
            allOff()
            wait((half * 1.4f).toLong().coerceAtLeast(135L))
        }
    }
}
