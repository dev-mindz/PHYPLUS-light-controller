package com.h4control.effects

import kotlin.math.PI
import kotlin.math.abs

/**
 * Physical side of a lamp: 0 = left, 1 = right. By column when the grid has several columns,
 * else by row. Effects in SYNCHRONIZED mode put every lamp on side 0 themselves; Music and
 * custom effects always use this physical split.
 */
internal fun physicalSide(row: Int, col: Int, rows: Int, cols: Int): Int = when {
    cols > 1 -> if (col < (cols + 1) / 2) 0 else 1
    else -> if (row < (rows + 1) / 2) 0 else 1
}

/** Knight Rider order over [n] steps: 0, 1, … n-1, then back n-2 … 1 (one full cycle). */
internal fun bounceOrder(n: Int): List<Int> =
    if (n <= 1) listOf(0) else (0 until n).toList() + (n - 2 downTo 1).toList()

/**
 * Every lamp once, in a path through the grid that moves left to right: column by column,
 * down the first column, up the next (snake). 1xN and Nx1 grids are simply left to right.
 */
internal fun sweepOrder(t: List<EffectTarget>, rows: Int, cols: Int): List<EffectTarget> =
    if (cols <= 1) t.sortedBy { it.row }
    else t.sortedWith(compareBy<EffectTarget> { it.col }.thenBy { if (it.col % 2 == 0) it.row else -it.row })

/** Phase offset per lamp for wave effects: spread evenly over one cycle along [sweepOrder]. */
internal fun waveOffsetsOf(t: List<EffectTarget>, rows: Int, cols: Int, sync: Boolean): Map<Int, Double> {
    val path = sweepOrder(t, rows, cols)
    return path.withIndex().associate { (k, x) ->
        x.index to if (sync || path.size <= 1) 0.0 else 2 * PI * k / path.size
    }
}

/** Groups lamps by horizontal distance from the centerline (inner headlights vs outer fogs). */
internal fun centerOutRings(t: List<EffectTarget>, cols: Int, sync: Boolean): List<List<EffectTarget>> {
    if (sync) return listOf(t)
    val centerCol = (cols - 1) / 2.0
    return t.groupBy { abs(it.col - centerCol) }.entries.sortedBy { it.key }.map { it.value }
}

/**
 * On small grids some effects produce exactly the same on/off pattern (e.g. on 1x2 SWEEP and
 * CHECKER are both "left, right, left, …" like WIG-WAG). Returns the earlier effect (tile order)
 * this one duplicates for this grid and mode, or null when it looks different. Every effect with an
 * [EffectSpec.pattern] takes part.
 */
internal fun duplicateEffectOf(e: Effect, rows: Int, cols: Int, m: EffectMode): Effect? {
    val g = GridCells(rows, cols, m == EffectMode.SYNCHRONIZED)
    val mine = e.spec.pattern(g) ?: return null
    return Effect.entries.takeWhile { it != e }.firstOrNull { other -> other.spec.pattern(g)?.let { sameCycle(it, mine) } == true }
}

/** Same sequence, possibly starting at another step. */
private fun sameCycle(a: List<Set<Int>>, b: List<Set<Int>>): Boolean =
    a.size == b.size && a.indices.any { k -> a.indices.all { i -> a[(i + k) % a.size] == b[i] } }

/**
 * The Effects tab's tiles, each with the effect it duplicates on this grid + mode (or null): every
 * built-in effect in [Effect] order, DEMO last, and the duplicates (greyed out) after all of them.
 */
fun effectTiles(rows: Int, cols: Int, m: EffectMode): List<Pair<Effect, Effect?>> {
    val all = Effect.entries.filter { it.builtIn }.sortedBy { it == Effect.DEMO }
        .map { it to duplicateEffectOf(it, rows, cols, m) }
    return all.filter { it.second == null } + all.filter { it.second != null }
}
