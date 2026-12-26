package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Every lamp strobes together (the pads strobe uses the same rhythm). */
internal object RapidStrobe : EffectSpec(
    title = "RAPID STROBE", subtitle = "All lights", glyph = Glyph.BOLT, order = 100,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            while (true) {
                repeat(flashCount.value) {
                    val f = strobeFlashMs()
                    show(t, true); delay(f)
                    show(t, false); delay(f)
                }
                nextRound()
            }
        }
    }
}
