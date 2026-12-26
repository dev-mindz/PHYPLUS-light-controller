package com.h4control.effects.builtin

import com.h4control.effects.*

/** Submarine sonar ping that fades out and echoes back off a target. */
internal object SonarPing : LightEffect(
    title = "SONAR PING",
    subtitle = "Deep pulse & echo return",
    glyph = Glyph.TARGET,
    order = 370,
    blendInMs = 200L,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun Lights.play() {
        forever {
            val pingColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            val echoColor: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Strong outgoing ping
            for (lamp in lamps) paint(lamp, pingColor(lamp), 100f)
            wait((flash + 20L).coerceAtLeast(50L))

            // Smooth exponential decay
            var level = 75f
            while (level > 4f) {
                for (lamp in lamps) paint(lamp, pingColor(lamp), level)
                wait(45L)
                level *= 0.62f
            }
            off(lamps)

            // Silent travel through the deep
            wait((half * 3).coerceAtLeast(250L))

            // Faint echo returning on a single side or random lamp
            val echoTarget = if (synced || lamps.size == 1) lamps else listOf(lamps[random.nextInt(lamps.size)])
            for (lamp in echoTarget) paint(lamp, echoColor(lamp), 48f)
            wait(55L)
            for (lamp in echoTarget) paint(lamp, echoColor(lamp), 18f)
            wait(65L)
            off(lamps)

            wait((half * 3).coerceAtLeast(280L))
        }
    }
}
