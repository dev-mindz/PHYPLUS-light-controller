package com.h4control.effects.builtin

import com.h4control.effects.*

/**
 * Random lamps flash after random pauses (the same lamp may come again): single flashes, quick
 * double and triple strobes, and now and then a wild burst that jumps around or hits every lamp.
 */
internal object RandomFlash : LightEffect(
    title = "RANDOM FLASH",
    subtitle = "Random lamps flash",
    glyph = Glyph.CASINO,
    order = 200,
) {
    /** One lamp comes at most this often in a row, so no lamp seems to be stuck. */
    private const val MAX_IN_A_ROW = 2

    override suspend fun Lights.play() {
        var last: Lamp? = null
        var inARow = 0

        // Any lamp, also the last one: on two lamps "never twice" would just be left, right, left …
        fun pick(): List<Lamp> {
            val choice = if (inARow >= MAX_IN_A_ROW && lamps.size > 1) lamps.filter { it != last } else lamps
            val lamp = choice.random(random)
            inARow = if (lamp == last) inARow + 1 else 1
            last = lamp
            if (lamps.size > 3 && random.nextBoolean()) return listOf(lamp, lamps.filter { it != lamp }.random(random))
            return listOf(lamp)
        }

        suspend fun strobe(times: Int, next: () -> List<Lamp>) {
            repeat(times) { i ->
                val quick = flash.coerceIn(40, 70) // stays a quick strobe at slow speeds too
                if (i > 0) wait(quick)
                val lit = next()
                on(lit); wait(quick)
                off(lit)
            }
        }

        allOff()
        forever {
            when (random.nextInt(10)) {
                in 0..3 -> { val lit = pick(); on(lit); wait(flash); off(lit) }
                in 4..5 -> { val lit = pick(); strobe(2) { lit } }
                in 6..7 -> { val lit = pick(); strobe(3) { lit } }
                8 -> strobe(random.nextInt(5, 9)) { pick() } // jumps around
                else -> strobe(random.nextInt(2, 4)) { lamps } // every lamp at once
            }
            // Mostly short pauses, sometimes a long one (squared), never dark for more than 1.5 s.
            val r = random.nextDouble()
            val shortest = half * 0.75
            val longest = (half * 4.25).coerceAtMost(1_500.0)
            wait((shortest + (longest - shortest) * r * r).toLong())
        }
    }
}
