package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlinx.coroutines.delay

/** Smooth white ⇝ yellow ⇝ white gradient, as a wave over the lamps. */
internal object ColorShift : EffectSpec(
    title = "COLOR SHIFT", subtitle = "White to yellow fade", glyph = Glyph.CONTRAST, order = 40, demoMs = 7_000L, blendInMs = 700L,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            // Smooth gradient white ⇝ yellow ⇝ white. Group B runs in counter-phase.
            val tick = 40L
            fun mix(ph: Double) = (50.0 + 50.0 * cos(ph)).toFloat()
            // Start the gradient at the lamp's current colour so there is no jump.
            var phase = acos(((t.firstOrNull()?.color ?: 100f) - 50.0) / 50.0)
            val offs = waveOffsets(t, rows, cols, sync)
            while (true) {
                val periodT = (periodMs() * 3).coerceAtLeast(500)
                t.forEach { emit(it, mix(phase + offs.getValue(it.index)), 100f, allowMulti = false, invertible = false) }
                phase += 2 * PI * tick / periodT
                delay(tick)
            }
        }
    }
}
