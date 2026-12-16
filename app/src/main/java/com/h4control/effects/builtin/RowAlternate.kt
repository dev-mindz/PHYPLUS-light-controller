package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Even rows (headlights) and odd rows (fogs) flash in turn. */
internal object RowAlternate : EffectSpec(
    title = "TOP / BOTTOM", subtitle = "Headlights / fogs", glyph = Glyph.SWAP_VERT, order = 110,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val top = if (sync) t else t.filter { it.row % 2 == 0 }
            val bottom = if (sync) emptyList() else t.filter { it.row % 2 != 0 }
            while (true) {
                show(top, true); show(bottom, false); delay(half())
                show(top, false); show(bottom, true); delay(half())
                nextRound()
            }
        }
    }

    override fun pattern(g: GridCells): List<Set<Int>> =
        if (g.sync) listOf(g.all, emptySet())
        else listOf(g.all.filter { g.row(it) % 2 == 0 }.toSet(), g.all.filter { g.row(it) % 2 != 0 }.toSet())
}
