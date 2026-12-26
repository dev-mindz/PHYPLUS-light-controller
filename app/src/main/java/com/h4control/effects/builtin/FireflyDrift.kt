package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlin.math.PI
import kotlin.math.sin

/** A lone firefly glows gently on one lamp, drifts to another, then vanishes. */
internal object FireflyDrift : LightEffect(
    title = "FIREFLY DRIFT",
    subtitle = "Glowing, drifting away",
    glyph = Glyph.BUBBLE_CHART,
    order = 840,
    blendInMs = 300L,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val fireflyColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Pick a random spot to glow
            val spot = if (synced || lamps.size == 1) lamps else listOf(lamps[random.nextInt(lamps.size)])
            val steps = 10
            for (i in 0..steps) {
                val level = 90f * sin(PI * i / steps).toFloat()
                for (lamp in spot) paint(lamp, fireflyColor(lamp), level)
                wait((half / 2).coerceAtLeast(40L))
            }

            // Dark flight to the next spot
            allOff()
            wait(random.nextLong((half * 1.5f).toLong().coerceAtLeast(140L), (half * 3).coerceAtLeast(280L)))

            // Quick faint double-blink further away
            val spot2 = if (synced || lamps.size == 1) lamps else listOf(lamps[random.nextInt(lamps.size)])
            repeat(2) {
                for (lamp in spot2) paint(lamp, fireflyColor(lamp), 45f)
                wait(40L)
                allOff()
                wait(55L)
            }

            wait((half * 2).coerceAtLeast(200L))
        }
    }
}
