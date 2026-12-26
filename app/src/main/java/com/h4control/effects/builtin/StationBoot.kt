package com.h4control.effects.builtin

import com.h4control.effects.*

/** Space station sectors powering up one by one into full grid lock. */
internal object StationBoot : LightEffect(
    title = "STATION BOOT",
    subtitle = "Sectors power up online",
    glyph = Glyph.STAIRS,
    order = 290,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            allOff()
            wait(half.coerceAtLeast(90L))

            val bootColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val onlineColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            val seq = if (synced || lamps.size == 1) listOf(lamps) else path.map { listOf(it) }
            val powered = mutableListOf<Lamp>()

            for (sector in seq) {
                // Relay click + cough before stabilizing
                for (lamp in sector) paint(lamp, bootColor(lamp), 100f)
                wait(35L)
                off(sector)
                wait(40L)
                for (lamp in sector) paint(lamp, bootColor(lamp), 55f)
                wait(55L)

                powered.addAll(sector)
                for (lamp in powered) paint(lamp, bootColor(lamp), 35f)
                wait((half / 2).coerceAtLeast(60L))
            }

            // All sectors locked -> shift to full crisp online power
            for (level in listOf(55f, 80f, 100f)) {
                for (lamp in lamps) paint(lamp, onlineColor(lamp), level)
                wait((half / 2).coerceAtLeast(60L))
            }
            wait((half * 3).coerceAtLeast(280L))

            // Brief power brown-out before cycling
            for (lamp in lamps) paint(lamp, bootColor(lamp), 18f)
            wait(half.coerceAtLeast(90L))
            allOff()
            wait((half * 2).coerceAtLeast(180L))
        }
    }
}
