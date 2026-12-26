package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlin.math.PI
import kotlin.math.sin

/** Warm fluttering butterflies rising smoothly into a radiant golden embrace. */
internal object InLoveGlow : LightEffect(
    title = "IN LOVE GLOW",
    subtitle = "Warm flutter & embrace",
    glyph = Glyph.WB_TWILIGHT,
    order = 850,
    blendInMs = 450L,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val warmColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val sparkColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> 50f
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Gentle fluttering butterflies across individual lamps
            repeat(4) {
                val chosen = if (synced || lamps.size == 1) lamps else listOf(lamps[random.nextInt(lamps.size)])
                val others = lamps.filter { it !in chosen }
                for (lamp in others) paint(lamp, warmColor(lamp), 28f)
                for (lamp in chosen) paint(lamp, sparkColor(lamp), 82f)
                wait((half * 0.6f).toLong().coerceAtLeast(60L))
                for (lamp in chosen) paint(lamp, warmColor(lamp), 40f)
                wait((half * 0.5f).toLong().coerceAtLeast(50L))
            }

            // Slow radiant wave hugging the whole grid
            val steps = 16
            for (i in 0..steps) {
                val wave = sin(PI * i / steps).toFloat()
                val level = 32f + 68f * wave
                for (lamp in lamps) {
                    val c = warmColor(lamp) + (sparkColor(lamp) - warmColor(lamp)) * wave
                    paint(lamp, c, level)
                }
                wait((half * 0.55f).toLong().coerceAtLeast(50L))
            }

            // Soft lingering afterglow
            for (lamp in lamps) paint(lamp, warmColor(lamp), 32f)
            wait((half * 2).coerceAtLeast(220L))
        }
    }
}
