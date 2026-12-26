package com.h4control.effects.builtin

import com.h4control.effects.*

/** Simulates revving through 4 gears with crisp shift cuts and exhaust pops. */
internal object RedlineShift : LightEffect(
    title = "REDLINE SHIFT",
    subtitle = "4-gear rev & exhaust pops",
    glyph = Glyph.TRENDING_UP,
    order = 770,
    flags = ColorFlags(multicolor = true),
) {
    /** Ramps the lamps up as RPM climbs through one gear. */
    private suspend fun Lights.pullGear(startMs: Long, endMs: Long, steps: Int) {
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val waitMs = (startMs + (endMs - startMs) * t).toLong().coerceAtLeast(30L)
            val level = 35f + 65f * t
            val color: (Lamp) -> Float = { lamp ->
                when {
                    multicolor -> YELLOW + (WHITE - YELLOW) * t
                    alternate -> if (round % 2 == 0) YELLOW else WHITE
                    else -> colorOf(lamp)
                }
            }
            for (lamp in lamps) paint(lamp, color(lamp), level)
            wait(waitMs)
            // Brief limiter flicker near the top of the gear
            if (i >= steps - 1) {
                off(lamps)
                wait(30L)
            }
        }
    }

    override suspend fun Lights.play() {
        forever {
            // 1st -> 4th gear pulls
            pullGear(half.coerceAtLeast(90L), 35L, 5)
            off(lamps); wait(75L) // Upshift cut

            pullGear((half * 0.9f).toLong().coerceAtLeast(75L), 32L, 6)
            off(lamps); wait(80L)

            pullGear((half * 0.8f).toLong().coerceAtLeast(65L), 30L, 6)
            off(lamps); wait(85L)

            // Redline bounce
            repeat(3) {
                on(lamps, 100f); wait(35L)
                off(lamps); wait(35L)
            }

            // Downshift pops & bangs
            val popTargets = if (synced || lamps.size == 1) listOf(lamps, lamps, lamps) else listOf(left, right, left, right)
            for (target in popTargets) {
                if (target.isEmpty()) continue
                val level = random.nextInt(70, 101).toFloat()
                if (multicolor) paint(target, YELLOW, level) else on(target, level)
                wait(35L)
                off(lamps)
                wait(random.nextLong(55L, 140L))
            }

            wait((half * 2).coerceAtLeast(180L))
        }
    }
}
