package com.h4control.effects

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

internal suspend fun EffectsEngine.runCustom(ce: CustomEffect, t: List<EffectTarget>, rows: Int, cols: Int) {
    // LEFT / RIGHT / INNER / OUTER / TOP / BOTTOM are physical positions, independent of PER LIGHT / SYNCED.
    fun sideOf(x: EffectTarget): Int = physicalSide(x.row, x.col, rows, cols)
    fun sel(tg: Target): List<EffectTarget> = when (tg) {
        Target.All -> t
        Target.Left -> t.filter { sideOf(it) == 0 }
        Target.Right -> t.filter { sideOf(it) == 1 }
        Target.Inner -> centerOutRings(t, cols, sync = false).firstOrNull().orEmpty()
        Target.Outer -> centerOutRings(t, cols, sync = false).drop(1).flatten()
        Target.Top -> t.filter { it.row < (rows + 1) / 2 }
        Target.Bottom -> t.filter { it.row >= (rows + 1) / 2 }
        is Target.Slot -> t.filter { it.index == tg.index }
    }
    val colour = HashMap<Int, Float>()
    val on = HashMap<Int, Boolean>()
    fun put(list: List<EffectTarget>, state: Boolean) = list.forEach {
        on[it.index] = state
        emit(it, colour[it.index] ?: it.color, if (state) 100f else 0f)
    }
    val half = { (periodMs() / 2).coerceAtLeast(30) }

    put(t, false)
    if (ce.steps.isEmpty()) awaitCancellation()
    while (true) {
        var spent = 0L
        for (s in ce.steps) {
            val g = sel(s.target)
            when (s.type) {
                StepType.FLASH -> repeat(s.value.coerceIn(1, 50)) {
                    val h = half()
                    put(g, true); delay(h)
                    put(g, false); delay(h)
                    spent += 2 * h
                }
                StepType.ON -> put(g, true)
                StepType.OFF -> put(g, false)
                StepType.WAIT -> {
                    val ms = s.value.coerceIn(10, 60_000).toLong()
                    delay(ms)
                    spent += ms
                }
                StepType.COLOR -> g.forEach {
                    if (s.value < 0) colour.remove(it.index) else colour[it.index] = s.value.toFloat()
                    if (on[it.index] == true) emit(it, colour[it.index] ?: it.color, 100f)
                }
            }
        }
        nextRound()
        if (spent < 50) delay(100) // a loop without flashes or waits must not spin
    }
}
