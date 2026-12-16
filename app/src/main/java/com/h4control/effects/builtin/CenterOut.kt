package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Inner lamps, then outer lamps (bouncing out from the centre line). */
internal object CenterOut : EffectSpec(
    title = "CENTER OUT", subtitle = "Inner / outer symmetry", glyph = Glyph.OPEN_IN_FULL, order = 100,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val rings = centerOutRings(t, cols, sync)
            val n = rings.size
            val seq = bounceOrder(n)
            while (true) {
                for (step in seq) {
                    rings.forEachIndexed { idx, group -> show(group, idx == step) }
                    delay(half())
                    if (n <= 1) {
                        show(t, false)
                        delay(half())
                    }
                }
                nextRound()
            }
        }
    }

    override fun pattern(g: GridCells): List<Set<Int>> =
        if (g.sync) listOf(g.all, emptySet())
        else centerOutRings(g.targets(), g.cols, sync = false).map { r -> r.map { it.index }.toSet() }.let { rings ->
            if (rings.size <= 1) listOf(rings.firstOrNull() ?: g.all, emptySet()) else bounceOrder(rings.size).map { rings[it] }
        }
}
