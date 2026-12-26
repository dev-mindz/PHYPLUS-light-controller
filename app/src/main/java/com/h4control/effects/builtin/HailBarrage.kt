package com.h4control.effects.builtin

import com.h4control.effects.*

/** Relentless hailstones rattling harder and faster against the glass before tapering into silence. */
internal object HailBarrage : LightEffect(
    title = "HAIL BARRAGE",
    subtitle = "Icy pellets rattle hard",
    glyph = Glyph.AC_UNIT,
    order = 420,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val ice: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val glass: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // First warning taps on the windshield
            repeat(4) {
                allOff()
                val tap = if (synced || lamps.size == 1) lamps else listOf(lamps[random.nextInt(lamps.size)])
                for (lamp in tap) paint(lamp, ice(lamp), 70f)
                wait(28L)
                allOff()
                wait((half * 0.7f).toLong().coerceAtLeast(65L))
            }

            val pace = half / 120f // 1 at the default speed
            // Heavy hail barrage hammering every pane at once
            repeat(14) { tick ->
                allOff()
                val hit = if (synced || lamps.size == 1) lamps else lamps.shuffled(random).take(random.nextInt(1, lamps.size + 1))
                for (lamp in hit) paint(lamp, if (tick % 3 == 0) glass(lamp) else ice(lamp), 100f)
                wait((random.nextLong(30L, 45L) * pace).toLong())
                allOff()
                wait((random.nextLong(30L, 45L) * pace).toLong())
            }

            // Sudden hush as the squall passes
            allOff()
            wait((half * 2.5f).toLong().coerceAtLeast(250L))
        }
    }
}
