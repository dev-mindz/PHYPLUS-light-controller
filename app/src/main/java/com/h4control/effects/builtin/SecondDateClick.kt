package com.h4control.effects.builtin

import com.h4control.effects.*

/** Two separate rhythms drifting closer together until they finally lock in warm, effortless sync. */
internal object SecondDateClick : LightEffect(
    title = "SECOND DATE",
    subtitle = "Finally clicks in sync",
    glyph = Glyph.HUB,
    order = 380,
    blendInMs = 300L,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val warm: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val spark: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            val a = if (synced || right.isEmpty()) lamps else left
            val b = if (synced || right.isEmpty()) lamps else right

            // Slightly shy, off-beat alternating glances
            for (gap in listOf(half, half * 3 / 4, half / 2, half / 3)) {
                for (lamp in a) paint(lamp, warm(lamp), 65f)
                wait(gap)
                for (lamp in b) paint(lamp, spark(lamp), 65f)
                wait((half * 0.6f).toLong().coerceAtLeast(55L))
                allOff()
                wait(45L)
            }

            // Suddenly effortless harmony! Breathing warmly in unison
            for (level in listOf(45f, 75f, 100f, 82f, 52f, 25f)) {
                for (lamp in lamps) paint(lamp, warm(lamp), level)
                wait((half * 0.75f).toLong().coerceAtLeast(70L))
            }
            allOff()
            wait((half * 1.5f).toLong().coerceAtLeast(150L))
        }
    }
}
