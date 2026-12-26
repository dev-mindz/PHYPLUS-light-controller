package com.h4control.effects.builtin

import com.h4control.effects.*

/** Flickering faulty fluorescent tube with random dropouts. */
internal object DyingTube : LightEffect(
    title = "DYING TUBE",
    subtitle = "Faulty buzzing tube",
    glyph = Glyph.FLUORESCENT,
    order = 400,
    blendInMs = 150L,
) {
    /** Multicolor: healthy tubes are white, a failing one turns yellow. */
    private fun Lights.tube(target: List<Lamp>, level: Float, failing: Boolean) =
        if (multicolor) paint(target, if (failing) YELLOW else WHITE, level) else on(target, level)

    override suspend fun Lights.play() {
        forever {
            if (synced || lamps.size == 1) {
                val steady = random.nextInt(3) == 0
                if (steady) {
                    tube(lamps, random.nextInt(70, 101).toFloat(), failing = false)
                    wait((half * 2).coerceAtLeast(120L))
                } else {
                    repeat(random.nextInt(2, 6)) {
                        val level = if (random.nextBoolean()) random.nextInt(5, 35).toFloat() else 100f
                        tube(lamps, level, failing = level < 100f)
                        wait(random.nextLong(30L, 95L))
                        off(lamps)
                        wait(random.nextLong(30L, 75L))
                    }
                }
            } else {
                val faulty = lamps[random.nextInt(lamps.size)]
                for (lamp in lamps) {
                    if (lamp == faulty) {
                        val level = if (random.nextInt(4) == 0) 0f else random.nextInt(15, 101).toFloat()
                        tube(listOf(lamp), level, failing = true)
                    } else {
                        val dip = if (random.nextInt(5) == 0) 60f else 100f
                        tube(listOf(lamp), dip, failing = false)
                    }
                }
                wait(random.nextLong(35L, 110L))
            }
        }
    }
}
