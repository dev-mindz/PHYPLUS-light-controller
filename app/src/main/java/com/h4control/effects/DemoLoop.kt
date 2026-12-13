package com.h4control.effects

import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Showcase: a smooth sweep through every colour and brightness, then each effect for a few
 * seconds, each in another colour / brightness. Loops until stopped.
 */
internal suspend fun EffectsEngine.runDemo(t: List<EffectTarget>, rows: Int, cols: Int) {
    val looks = listOf(WHITE to 100f, 50f to 70f, YELLOW to 100f, WHITE to 45f, YELLOW to 60f, 50f to 100f)
    val order = listOf(
        Effect.WIG_WAG, Effect.TRIPLE_STROBE, Effect.STACK, Effect.GRID_SWEEP,
        Effect.CHECKERBOARD, Effect.PULSE, Effect.COLOR_SHIFT, Effect.RAPID_STROBE,
    )
    try {
        while (true) {
            // 1) colours and brightness, smoothly: white → yellow while fading 100 → 20 → 100 %.
            _runningTitle.value = "DEMO · COLORS"
            val sweepMs = 6_000L
            val start = clock()
            while (true) {
                val k = ((clock() - start) / sweepMs.toFloat()).coerceAtMost(1f)
                demoColor = 100f - 100f * k
                demoBright = 100f
                val level = (60.0 + 40.0 * cos(2 * PI * k)).toFloat() // 100 → 20 → 100 %
                t.forEach { emit(it, it.color, level, allowMulti = false, invertible = false) }
                if (k >= 1f) break
                delay(40)
            }
            // 2) every effect for a few seconds, each with its own look.
            order.filter { duplicateOf(it, rows, cols) == null }.forEachIndexed { i, e ->
                val (c, b) = looks[i % looks.size]
                demoColor = c
                demoBright = b
                _runningTitle.value = "DEMO · ${e.title(flashCount.value)}"
                show(t, false)
                withTimeoutOrNull(if (e == Effect.PULSE || e == Effect.COLOR_SHIFT) 7_000L else 5_000L) {
                    run(e, t, rows, cols)
                }
            }
        }
    } finally {
        demoColor = null
        demoBright = null
    }
}
