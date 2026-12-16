package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Checkerboard: the diagonals flash in turn. */
internal object Checkerboard : EffectSpec(
    title = "CHECKER", subtitle = "Diagonal flash", glyph = Glyph.GRID_ON, order = 80,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val even = if (sync) t else t.filter { (it.row + it.col) % 2 == 0 }
            val odd = if (sync) emptyList() else t.filter { (it.row + it.col) % 2 != 0 }
            while (true) {
                show(even, true); show(odd, false); delay(half())
                show(even, false); show(odd, true); delay(half())
                nextRound()
            }
        }
    }

    override fun pattern(g: GridCells): List<Set<Int>> =
        if (g.sync) listOf(g.all, emptySet())
        else listOf(g.all.filter { (g.row(it) + g.col(it)) % 2 == 0 }.toSet(), g.all.filter { (g.row(it) + g.col(it)) % 2 != 0 }.toSet())
}
