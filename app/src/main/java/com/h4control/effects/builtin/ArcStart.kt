package com.h4control.effects.builtin

import com.h4control.effects.*

/** Cold arc flicker followed by a smooth warm-up ramp. */
internal object ArcStart : LightEffect(
    title = "ARC START",
    subtitle = "Cold strike & warm-up",
    glyph = Glyph.HIGHLIGHT,
    order = 750,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val strikeColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val warmColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Cold strikes
            val strikers = if (synced || lamps.size == 1) listOf(lamps) else listOf(left, right)
            repeat(2) {
                for (group in strikers) {
                    if (group.isEmpty()) continue
                    for (lamp in group) paint(lamp, strikeColor(lamp), 100f)
                    wait(flash.coerceAtLeast(30L))
                    off(group)
                    wait(flash.coerceAtLeast(30L))
                }
            }

            // Smooth warm-up ramp
            val steps = 8
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                val level = 25f + 75f * t
                for (lamp in lamps) {
                    val color = strikeColor(lamp) + (warmColor(lamp) - strikeColor(lamp)) * t
                    paint(lamp, color, level)
                }
                wait((half / 2).coerceAtLeast(40L))
            }

            wait(half * 2)
            allOff()
            wait(half)
        }
    }
}
