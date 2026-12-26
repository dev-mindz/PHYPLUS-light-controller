package com.h4control.effects.builtin

import com.h4control.effects.*

/** Massive monster stomping past, casting a rolling blackout shadow across each lamp. */
internal object GiantShadow : LightEffect(
    title = "GIANT SHADOW",
    subtitle = "Colossus stomps past",
    glyph = Glyph.GRADIENT,
    order = 270,
    blendInMs = 200L,
) {
    /** The street lights; Multicolor: yellow, white while the ground shakes. */
    private fun Lights.street(level: Float, shake: Boolean = false) =
        if (multicolor) paint(lamps, if (shake) WHITE else YELLOW, level) else on(lamps, level)

    override suspend fun Lights.play() {
        forever {
            // Normal lit street before the creature arrives
            street(80f)
            wait((half * 2).coerceAtLeast(220L))

            // Heavy earth-shaking footstep tremor
            street(45f, shake = true); wait(45L)
            street(90f, shake = true); wait(55L)
            street(35f, shake = true); wait(40L)

            // Massive shadow sweeps slowly across the grid blocking every lamp
            val sweep = if (synced || lamps.size == 1) listOf(lamps) else path.map { listOf(it) }
            for (step in sweep) {
                street(75f)
                off(step)
                wait((half * 1.1f).toLong().coerceAtLeast(100L))
            }

            // Full eclipse while it towers overhead
            allOff()
            wait((half * 2).coerceAtLeast(240L))

            // Distant retreating stomp
            street(75f)
            wait((half * 2).coerceAtLeast(220L))
        }
    }
}
