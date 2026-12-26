package com.h4control.effects.builtin

import com.h4control.effects.*

/** Dramatic self-destruct countdown accelerating into a shockwave blast. */
internal object SelfDestruct : LightEffect(
    title = "SELF DESTRUCT",
    subtitle = "Countdown to core breach",
    glyph = Glyph.BOMB,
    order = 330,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val alertColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val blastColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Accelerating alarm countdown
            var delayMs = (half * 2.2f).toLong().coerceAtLeast(220L)
            while (delayMs >= 40L) {
                for (lamp in lamps) paint(lamp, alertColor(lamp), 100f)
                wait(40L)
                allOff()
                wait(delayMs)
                delayMs = (delayMs * 0.72f).toLong()
            }

            // Critical overload rapid stutter
            repeat(4) {
                for (lamp in lamps) paint(lamp, alertColor(lamp), 100f)
                wait(30L)
                allOff()
                wait(30L)
            }

            // Dead silence...
            allOff()
            wait((half * 2).coerceAtLeast(200L))

            // Core breach shockwave
            for (lamp in lamps) paint(lamp, blastColor(lamp), 100f)
            wait(90L)
            for (level in listOf(75f, 45f, 20f, 5f)) {
                for (lamp in lamps) paint(lamp, alertColor(lamp), level)
                wait(55L)
            }
            allOff()
            wait((half * 3).coerceAtLeast(280L))
        }
    }
}
