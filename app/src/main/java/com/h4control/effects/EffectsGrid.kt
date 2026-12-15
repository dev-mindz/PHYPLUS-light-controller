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
    return t.groupBy { abs(it.col - centerCol) }.toSortedMap().values.toList()
}

/**
 * On small grids some effects produce exactly the same on/off pattern (e.g. on 1x2 SWEEP and
 * CHECKER are both "left, right, left, …" like WIG-WAG). Returns the earlier effect this one
 * duplicates for this grid and mode, or null when it looks different.
 */
internal fun duplicateEffectOf(e: Effect, rows: Int, cols: Int, m: EffectMode): Effect? {
    val candidates = listOf(
        Effect.WIG_WAG,
        Effect.GRID_SWEEP,
        Effect.CHECKERBOARD,
        Effect.CENTER_OUT,
        Effect.ROW_ALTERNATE,
        Effect.CROSSFIRE,
    )
    if (e !in candidates) return null
    val mine = pattern(e, rows, cols, m) ?: return null
    return candidates.takeWhile { it != e }.firstOrNull { other -> pattern(other, rows, cols, m)?.let { sameCycle(it, mine) } == true }
}

/** One cycle of lit-lamp sets, one entry per half-period step (as EffectsEngine.run() plays them). */
private fun pattern(e: Effect, rows: Int, cols: Int, m: EffectMode): List<Set<Int>>? {
    val sync = m == EffectMode.SYNCHRONIZED
    val all = (0 until rows * cols).toSet()
    fun row(i: Int) = i / cols
    fun col(i: Int) = i % cols
    fun side(i: Int) = if (sync) 0 else physicalSide(row(i), col(i), rows, cols)
    return when (e) {
        Effect.WIG_WAG -> listOf(all.filter { side(it) == 0 }.toSet(), all.filter { side(it) == 1 }.toSet())
        Effect.CHECKERBOARD ->
            if (sync) listOf(all, emptySet())
            else listOf(all.filter { (row(it) + col(it)) % 2 == 0 }.toSet(), all.filter { (row(it) + col(it)) % 2 != 0 }.toSet())
        Effect.ROW_ALTERNATE ->
            if (sync) listOf(all, emptySet())
            else listOf(all.filter { row(it) % 2 == 0 }.toSet(), all.filter { row(it) % 2 != 0 }.toSet())
        Effect.CROSSFIRE ->
            if (sync) listOf(all, emptySet())
            else if (rows > 1 && cols > 1) listOf(all.filter { (row(it) + col(it)) % 2 == 0 }.toSet(), all.filter { (row(it) + col(it)) % 2 != 0 }.toSet())
            else listOf(all.filter { it % 2 == 0 }.toSet(), all.filter { it % 2 != 0 }.toSet())
        Effect.CENTER_OUT ->
            if (sync) listOf(all, emptySet())
            else {
                val centerCol = (cols - 1) / 2.0
                val rings = all.groupBy { abs(col(it) - centerCol) }.toSortedMap().values.map { it.toSet() }
                val n = rings.size
                if (n <= 1) listOf(rings.firstOrNull() ?: all, emptySet())
                else bounceOrder(n).map { rings[it] }
            }
        Effect.GRID_SWEEP -> {
            val path = sweepOrder(all.map { EffectTarget(it, row(it), col(it)) }, rows, cols).map { setOf(it.index) }
            val n = path.size
            if (n <= 1) listOf(path.firstOrNull() ?: all, emptySet())
            else bounceOrder(n).map { path[it] }
        }
        else -> null
    }
}

/** Same sequence, possibly starting at another step. */
private fun sameCycle(a: List<Set<Int>>, b: List<Set<Int>>): Boolean =
    a.size == b.size && a.indices.any { k -> a.indices.all { i -> a[(i + k) % a.size] == b[i] } }
