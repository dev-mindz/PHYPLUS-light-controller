package com.h4control.effects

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
