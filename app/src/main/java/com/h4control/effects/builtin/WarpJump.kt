package com.h4control.effects.builtin

import com.h4control.effects.*

/** Hyperspace spool-up, blinding flash jump, and quiet arrival fade. */
internal object WarpJump : LightEffect(
    title = "WARP JUMP",
    subtitle = "Charge, flash & arrive",
    glyph = Glyph.ROCKET_LAUNCH,
    order = 790,
    blendInMs = 200L,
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
            val hot: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> WHITE
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }

            // Drive spool-up: accelerating shimmer from center outward
            val orderGroups = if (synced || rings.size <= 1) listOf(lamps) else rings
            val steps = 8
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                val level = 15f + 75f * t
                val waitMs = (half * (1.2f - 0.9f * t)).toLong().coerceAtLeast(30L)
                for ((gIdx, group) in orderGroups.withIndex()) {
                    val lag = if (gIdx == 0) 1f else (0.5f + 0.5f * t)
                    for (lamp in group) {
                        val c = warm(lamp) + (hot(lamp) - warm(lamp)) * t
                        paint(lamp, c, level * lag)
                    }
                }
                wait(waitMs)
            }

            // Snap to vacuum silence right before the jump
            allOff()
            wait((half / 2).coerceAtLeast(45L))

            // Blinding warp flash
            for (lamp in lamps) paint(lamp, hot(lamp), 100f)
            wait(55L)
            allOff()
            wait(35L)
            for (lamp in lamps) paint(lamp, hot(lamp), 95f)
            wait(45L)

            // Drift out of hyperspace
            for (level in listOf(70f, 45f, 25f, 10f)) {
                for (lamp in lamps) paint(lamp, warm(lamp), level)
                wait((half / 2).coerceAtLeast(50L))
            }
            allOff()
            wait((half * 3).coerceAtLeast(240L))
        }
    }
}
