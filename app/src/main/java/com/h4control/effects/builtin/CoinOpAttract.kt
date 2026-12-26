package com.h4control.effects.builtin

import com.h4control.effects.*

/** Arcade cabinet attract mode cycling between coin blinks and marquee sweeps. */
internal object CoinOpAttract : LightEffect(
    title = "COIN ATTRACT",
    subtitle = "Insert coin marquee loop",
    glyph = Glyph.TOLL,
    order = 260,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val marquee: (Lamp, Int) -> Float = { lamp, step ->
                when {
                    multicolor -> if (step % 2 == 0) YELLOW else WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Fast attract-mode marquee cascade
            val seq = if (synced || lamps.size == 1) listOf(lamps) else path.map { listOf(it) }
            repeat(2) {
                for ((idx, step) in seq.withIndex()) {
                    allOff()
                    for (lamp in step) paint(lamp, marquee(lamp, idx), 100f)
                    wait((flash + 15L).coerceAtLeast(35L))
                }
            }

            // "INSERT COIN" rhythmic blink
            repeat(3) {
                for (lamp in lamps) paint(lamp, marquee(lamp, 0), 100f)
                wait((half / 2).coerceAtLeast(60L))
                allOff()
                wait((half / 2).coerceAtLeast(60L))
            }

            // Demo flash flourish
            for (lamp in lamps) paint(lamp, marquee(lamp, 1), 100f)
            wait(45L)
            allOff()
            wait(half.coerceAtLeast(90L))
        }
    }
}
