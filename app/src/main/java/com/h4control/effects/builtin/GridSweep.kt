package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Knight Rider over every single lamp in snake order; Synced: all lamps blink together on its beat. */
internal object GridSweep : EffectSpec(
    title = "SWEEP", subtitle = "Knight Rider", glyph = Glyph.LINEAR_SCALE, order = 200,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            // Knight Rider over every single lamp (snake order through the grid), not per column.
            val path = if (sync) listOf(t) else sweepPath(t, rows, cols).map { listOf(it) }
            val n = path.size
            val seq = bounceOrder(n)
            while (true) {
                for (p in seq) {
                    path.forEachIndexed { k, g -> show(g, k == p) }
                    delay(half())
                    if (n <= 1) { show(t, false); delay(half()) }
                }
                nextRound()
            }
        }
    }

    override fun pattern(g: GridCells): List<Set<Int>> =
        if (g.sync) listOf(g.all, emptySet())
        else g.targets().let { sweepOrder(it, g.rows, g.cols) }.map { setOf(it.index) }.let { path ->
            if (path.size <= 1) listOf(path.firstOrNull() ?: g.all, emptySet()) else bounceOrder(path.size).map { path[it] }
        }
}
