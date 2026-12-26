package com.h4control.effects.builtin

import com.h4control.effects.*

/** Racing hyperventilation panic gradually slowing down into steady, calm breaths. */
internal object PanicCalm : LightEffect(
    title = "PANIC TO CALM",
    subtitle = "Hyper pulse fading calm",
    glyph = Glyph.TIMER,
    order = 810,
    blendInMs = 150L,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val panicColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val calmColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Spiral from frantic rapid white pulses down to slow warm breaths
            val pulses = 12
            val pace = half / 120f // 1 at the default speed
            for (i in 0 until pulses) {
                val progress = i.toFloat() / (pulses - 1)
                val peak = 100f - 52f * progress
                val onMs = ((32f + 130f * progress) * pace).toLong()
                val offMs = ((32f + 190f * progress) * pace).toLong()

                for (lamp in lamps) {
                    val c = panicColor(lamp) + (calmColor(lamp) - panicColor(lamp)) * progress
                    paint(lamp, c, peak)
                }
                wait(onMs)

                for (lamp in lamps) {
                    val c = panicColor(lamp) + (calmColor(lamp) - panicColor(lamp)) * progress
                    paint(lamp, c, (12f * progress))
                }
                wait(offMs)
            }

            // Grounded steady exhale
            for (lamp in lamps) paint(lamp, calmColor(lamp), 18f)
            wait((half * 3).coerceAtLeast(320L))
        }
    }
}
