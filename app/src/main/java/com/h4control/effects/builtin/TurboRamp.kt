package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlin.math.pow
import kotlinx.coroutines.delay

/** A wig-wag that speeds up into a strobe, then starts again. */
internal object TurboRamp : EffectSpec(
    title = "TURBO RAMP", subtitle = "Accelerating strobe", glyph = Glyph.SPEED, order = 170,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val totalSteps = 18
            while (true) {
                for (step in 0 until totalSteps) {
                    val progress = step / (totalSteps - 1).toFloat()
                    val stepDelay = (360.0 * (32.0 / 360.0).pow(progress.toDouble())).toLong()
                    if (sync || step >= totalSteps - 6) {
                        show(t, step % 2 == 0)
                    } else {
                        val leftOn = step % 2 == 0
                        show(a, leftOn)
                        show(b, !leftOn)
                    }
                    delay(stepDelay)
                }
                show(t, false)
                delay(280)
                nextRound()
            }
        }
    }
}
