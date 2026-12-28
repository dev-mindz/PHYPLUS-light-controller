package com.h4control.effects.builtin

import com.h4control.effects.Effect
import com.h4control.effects.EffectRun
import com.h4control.effects.EffectSpec
import com.h4control.effects.EffectsEngine
import com.h4control.effects.Glyph
import com.h4control.effects.WHITE
import com.h4control.effects.YELLOW
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Showcase: a smooth sweep through every colour and brightness, then each effect for a few
 * seconds (every tile with a [EffectSpec.demoMs], in tile order, without the ones that look the
 * same as an earlier one on this grid), each in another colour / brightness. Loops until stopped.
 */
internal object Demo : EffectSpec(
    title = "DEMO", subtitle = "Showcase of everything", glyph = Glyph.AUTO_AWESOME, demoMs = null, order = 900,
) {
    /** Tests only: limit the DEMO to these effects (the golden recording ignores newly added ones). */
    internal var only: Set<Effect>? = null

    private val looks = listOf(WHITE to 100f, 50f to 70f, YELLOW to 100f, WHITE to 45f, YELLOW to 60f, 50f to 100f)

    override suspend fun EffectsEngine.play(r: EffectRun) {
        val (t, rows, cols) = Triple(r.t, r.rows, r.cols)
        try {
            while (true) {
                // 1) colours and brightness, smoothly: white → yellow while fading 100 → 20 → 100 %.
                _runningTitle.value = "DEMO · COLORS"
                forgetDark()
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
                Effect.entries
                    .filter { it.spec.tile && it.spec.demoMs != null && duplicateOf(it, rows, cols) == null }
                    .filter { only?.contains(it) ?: true }
                    .forEachIndexed { i, e ->
                        val (c, b) = looks[i % looks.size]
                        demoColor = c
                        demoBright = b
                        _runningTitle.value = "DEMO · ${e.title(flashCount.value)}"
                        show(t, false)
                        forgetDark() // only a lamp that this effect itself switches off gets a background
                        withTimeoutOrNull(e.spec.demoMs!!) { run(e, t, rows, cols) }
                    }
            }
        } finally {
            demoColor = null
            demoBright = null
        }
    }
}
