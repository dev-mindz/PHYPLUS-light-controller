package com.h4control.effects.builtin

import com.h4control.effects.*

/** Driving into a tunnel whose overhead lights pass rhythmically and never reach daylight. */
internal object EndlessTunnel : LightEffect(
    title = "ENDLESS TUNNEL",
    subtitle = "No daylight ahead",
    glyph = Glyph.ALL_INCLUSIVE,
    order = 620,
    blendInMs = 350L,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val sodium: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Daylight fades as you enter
            for (level in listOf(95f, 70f, 45f, 22f)) {
                for (lamp in lamps) paint(lamp, sodium(lamp), level)
                wait((half * 0.8f).toLong().coerceAtLeast(75L))
            }

            // Hypnotic overhead tunnel lights sliding endlessly deeper
            val lanes = if (synced || lamps.size == 1) listOf(lamps) else path.map { listOf(it) }
            repeat(4) {
                for (step in lanes) {
                    for (lamp in lamps) paint(lamp, sodium(lamp), 12f)
                    for (lamp in step) paint(lamp, sodium(lamp), 82f)
                    wait((half * 0.65f).toLong().coerceAtLeast(60L))
                }
            }

            // Deep dark silence before the next tube
            allOff()
            wait((half * 2.5f).toLong().coerceAtLeast(250L))
        }
    }
}
