@file:OptIn(ExperimentalJsExport::class)

package com.h4control.tester

import kotlin.math.roundToInt

/**
 * The frames of [simulate] as a short text timeline: one line per change of what the lamps show,
 * with how long it stays that way. Cheap to read for an AI (no screenshots needed):
 *
 *     2x2 INDEPENDENT  WIG-WAG  speed 0.625 (cycle 240 ms)
 *       W-|W-  120ms
 *       -W|-W  120ms
 *
 * One character per lamp, rows separated by "|":
 *   - off   W white   Y yellow   N in between (colour 34..66)
 *   uppercase = full brightness, lowercase = dimmed; with [levels] each lamp is "W100" style.
 *   F = the lamp's own firmware flash (HW FLASH; its rhythm comes from the lamp, not the app).
 *
 * With [compact], a part that repeats (seen at least twice) is printed once as "loop of N ms".
 */
@JsExport
fun timeline(name: String, o: SimOptions, levels: Boolean = false, compact: Boolean = true): String {
    val f = simulate(name, o)
    val error = lastError()
    val n = o.rows * o.cols
    val color = DoubleArray(n) { o.color }
    val bright = DoubleArray(n)
    val firmware = BooleanArray(n)
    val lines = ArrayList<Pair<String, Double>>() // state, start time
    var i = 0
    while (i < f.size) {
        val t = f[i]
        while (i < f.size && f[i] == t) {
            val lamp = f[i + 1].toInt()
            if (lamp < 0) firmware[-1 - lamp] = f[i + 2] > 0.5
            else { color[lamp] = f[i + 2]; bright[lamp] = f[i + 3] }
            i += 4
        }
        val s = state(o, color, bright, firmware, levels)
        if (lines.isEmpty() || lines.last().first != s) lines += s to t
    }
    val sb = StringBuilder()
    val cycle = periodMs(o.speed)
    val flags = listOfNotNull("multicolor".takeIf { o.multicolor }, "alternate".takeIf { o.alternate && !o.multicolor }, "invert".takeIf { o.invert }, "background ${o.backgroundLevel}%".takeIf { o.background })
    sb.append("${o.rows}x${o.cols} ${if (o.sync) "SYNC" else "INDEPENDENT"}  $name  speed ${o.speed} (cycle $cycle ms)")
    if (flags.isNotEmpty()) sb.append("  ").append(flags.joinToString("+"))
    if (o.flashes != 3) sb.append("  flashes ${o.flashes}")
    duplicateOf(name, o.rows, o.cols, o.sync).takeIf { it.isNotEmpty() }?.let { sb.append("  (same as $it on this grid)") }
    sb.append('\n')
    if (error.isNotEmpty()) sb.append("  ERROR: the effect crashed: ").append(error).append('\n')
    // (state, duration) per line; the last one is cut off by the end of the run.
    val steps = lines.mapIndexed { k, (st, t) ->
        st to ((if (k + 1 < lines.size) lines[k + 1].second else o.durationMs.toDouble()) - t).roundToInt()
    }
    val full = steps.dropLast(1)
    val loop = if (compact) findLoop(full) else null
    fun line(st: String, ms: Int, note: String = "") { sb.append("  ").append(st).append("  ").append(ms).append("ms").append(note).append('\n') }
    if (loop == null) {
        full.forEach { line(it.first, it.second) }
    } else {
        val (start, len) = loop
        val reps = (full.size - start) / len
        full.take(start).forEach { line(it.first, it.second) }
        sb.append("  loop of ${full.subList(start, start + len).sumOf { it.second }} ms, seen $reps times in this run:\n")
        full.subList(start, start + len).forEach { line(it.first, it.second) }
        sb.append("  end loop (repeats until stopped)\n")
        return sb.toString()
    }
    steps.lastOrNull()?.let { line(it.first, it.second, " (cut off by the end of the run)") }
    return sb.toString()
}

private fun state(o: SimOptions, color: DoubleArray, bright: DoubleArray, fw: BooleanArray, levels: Boolean): String =
    (0 until o.rows).joinToString("|") { r ->
        (0 until o.cols).joinToString(if (levels) " " else "") { c ->
            val k = r * o.cols + c
            lamp(color[k], bright[k], fw[k], o.brightness, levels)
        }
    }

private fun lamp(color: Double, b: Double, fw: Boolean, max: Double, levels: Boolean): String {
    if (fw) return if (levels) "F---" else "F"
    if (b <= 0.0) return if (levels) "----" else "-"
    val letter = when {
        color >= 66.5 -> 'W'
        color <= 33.5 -> 'Y'
        else -> 'N'
    }
    if (levels) return letter + (b / max * 100).roundToInt().coerceIn(0, 100).toString().padStart(3, ' ')
    return if (b >= max * 0.99) letter.toString() else letter.lowercaseChar().toString()
}

/** Shortest repeating block (start, length) seen at least twice, starting within the first 4 lines. */
private fun findLoop(x: List<Pair<String, Int>>): Pair<Int, Int>? {
    for (len in 1..x.size / 2) for (start in 0..minOf(3, x.size - 2 * len)) {
        if ((start until x.size - len).all { x[it] == x[it + len] }) return start to len
    }
    return null
}
