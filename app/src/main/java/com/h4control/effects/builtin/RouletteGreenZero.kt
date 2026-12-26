package com.h4control.effects.builtin

import com.h4control.effects.*

/**
 * Real roulette: the ball races around the lamps, slows down hop by hop and stays lying on a
 * random lamp. Every spin has another length, so nobody can tell where it will end. With one lamp
 * (or Synced) the wheel is a blink that slows down in the same way and then stays lit.
 */
internal object RouletteGreenZero : LightEffect(
    title = "ROULETTE",
    subtitle = "Lands on a random lamp",
    glyph = Glyph.CYCLONE,
    order = 610,
    flags = ColorFlags(multicolor = true),
) {
    /** One lamp wins at most this often in a row, so the wheel never seems rigged. */
    private const val MAX_IN_A_ROW = 2

    /** Shortest spin, in hops; big grids get at least two laps. */
    private const val MIN_HOPS = 15

    override suspend fun Lights.play() {
        val wheel = path
        var pocket = random.nextInt(wheel.size)
        var inARow = 0

        forever {
            fun color(lamp: Lamp, won: Boolean): Float = when {
                multicolor -> if (won) YELLOW else WHITE
                alternate -> if (round % 2 == 0) YELLOW else WHITE
                else -> colorOf(lamp)
            }

            // The number of hops decides who wins. The spread is a whole number of laps: every lamp has the same chance.
            val laps = (8 + wheel.size - 1) / wheel.size
            var hops = maxOf(MIN_HOPS, wheel.size * 2) + random.nextInt(laps * wheel.size)
            val step = if (random.nextBoolean()) 1 else wheel.size - 1
            fun lampAfter(n: Int) = (pocket + step * n) % wheel.size
            if (wheel.size > 1 && inARow >= MAX_IN_A_ROW && lampAfter(hops) == pocket) hops++
            val winner = lampAfter(hops)

            // How far the ball slows down differs per spin too.
            val fastest = (half / 3).coerceIn(30L, 150L)
            val slowest = (half * (2.0 + random.nextDouble())).toLong().coerceIn(fastest * 2, 800L)
            for (hop in 1 until hops) {
                val k = hop / (hops - 1f)
                val tick = fastest + ((slowest - fastest) * k * k * k).toLong()
                val lamp = wheel[lampAfter(hop)]
                allOff()
                paint(lamp, color(lamp, won = false), 85f)
                if (wheel.size > 1) {
                    wait(tick)
                } else {
                    wait(tick / 2)
                    off(lamp)
                    wait(tick / 2)
                }
            }

            // The ball lies still: the winner stays lit for a moment.
            allOff()
            paint(wheel[winner], color(wheel[winner], won = true), 100f)
            wait((half * 9).coerceIn(500L, 2_500L))
            allOff()
            wait((half * 2).coerceIn(150L, 800L))

            inARow = if (winner == pocket) inARow + 1 else 1
            pocket = winner
        }
    }
}
