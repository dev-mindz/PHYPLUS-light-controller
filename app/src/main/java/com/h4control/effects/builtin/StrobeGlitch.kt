package com.h4control.effects.builtin

import com.h4control.effects.*

/** Chaotic cyberpunk glitch with sudden blackouts and colour tearing. */
internal object StrobeGlitch : LightEffect(
    title = "GLITCH",
    subtitle = "Chaotic signal tearing",
    glyph = Glyph.SHUFFLE,
    order = 700,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            // Brief calm "signal lock" before it breaks
            on(lamps, 80f)
            wait(random.nextLong((half * 1.5f).toLong().coerceAtLeast(120L), (half * 3).coerceAtLeast(240L)))

            // Sudden burst of random tearing frames
            val frames = random.nextInt(5, 11)
            repeat(frames) {
                if (synced || lamps.size == 1) {
                    val mode = random.nextInt(4)
                    when (mode) {
                        0 -> off(lamps)
                        1 -> if (multicolor) paint(lamps, WHITE) else on(lamps)
                        2 -> if (multicolor) paint(lamps, YELLOW) else on(lamps)
                        else -> on(lamps, random.nextInt(20, 75).toFloat())
                    }
                } else {
                    for (lamp in lamps) {
                        when (random.nextInt(5)) {
                            0 -> off(lamp)
                            1 -> if (multicolor) paint(lamp, WHITE) else on(lamp)
                            2 -> if (multicolor) paint(lamp, YELLOW) else on(lamp)
                            else -> on(lamp, random.nextInt(15, 95).toFloat())
                        }
                    }
                }
                wait(random.nextLong(30L, 65L))
            }

            // Hard blackout drop
            allOff()
            wait(random.nextLong(90L, 200L))
        }
    }
}
