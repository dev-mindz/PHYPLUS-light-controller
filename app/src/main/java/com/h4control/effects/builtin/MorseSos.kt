package com.h4control.effects.builtin

import com.h4control.effects.*

/** Classic S-O-S distress pattern in Morse code. */
internal object MorseSos : LightEffect(
    title = "MORSE SOS",
    subtitle = "Classic ... --- ... code",
    glyph = Glyph.SIREN,
    order = 400,
) {
    /** Emits a single Morse pulse (dot or dash) on the given lamps. */
    private suspend fun Lights.pulse(target: List<Lamp>, durationMs: Long, gapMs: Long) {
        if (target.isEmpty()) return
        on(target, 100f)
        wait(durationMs)
        off(target)
        wait(gapMs)
    }

    override suspend fun Lights.play() {
        forever {
            val dot = flash.coerceAtLeast(35L)
            val dash = (dot * 3).coerceAtLeast(105L)
            val gap = dot
            val letterGap = (dot * 3).coerceAtLeast(105L)

            // S (...): alternating sides on multi-lamp grids
            val dots = if (synced || right.isEmpty()) listOf(lamps, lamps, lamps) else listOf(left, right, left)
            for (group in dots) pulse(group, dot, gap)
            wait(letterGap)

            // O (---): full grid together
            repeat(3) { pulse(lamps, dash, gap) }
            wait(letterGap)

            // S (...): reversed alternating sides
            val dotsEnd = if (synced || right.isEmpty()) listOf(lamps, lamps, lamps) else listOf(right, left, right)
            for (group in dotsEnd) pulse(group, dot, gap)

            wait((half * 3).coerceAtLeast(250L))
        }
    }
}
