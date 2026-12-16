package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Diagonal X pattern; on a single row or column every other lamp. */
internal object Crossfire : EffectSpec(
    title = "CROSSFIRE", subtitle = "Diagonal X-pattern", glyph = Glyph.CLOSE, order = 120,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val crossA = if (sync) t else if (rows > 1 && cols > 1) {
                t.filter { (it.row + it.col) % 2 == 0 }
            } else {
                t.filterIndexed { idx, _ -> idx % 2 == 0 }
            }
            val crossB = if (sync) emptyList() else t - crossA.toSet()
            while (true) {
                show(crossA, true); show(crossB, false); delay(half())
                show(crossA, false); show(crossB, true); delay(half())
                nextRound()
            }
        }
    }

    override fun pattern(g: GridCells): List<Set<Int>> =
        if (g.sync) listOf(g.all, emptySet())
        else if (g.rows > 1 && g.cols > 1) listOf(g.all.filter { (g.row(it) + g.col(it)) % 2 == 0 }.toSet(), g.all.filter { (g.row(it) + g.col(it)) % 2 != 0 }.toSet())
        else listOf(g.all.filter { it % 2 == 0 }.toSet(), g.all.filter { it % 2 != 0 }.toSet())
}
