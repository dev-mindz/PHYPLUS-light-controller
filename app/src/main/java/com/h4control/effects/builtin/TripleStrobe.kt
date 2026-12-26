package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** A burst of N flashes on the left, then N on the right. */
internal object TripleStrobe : EffectSpec(
    title = "#x STROBE", subtitle = "#x left, #x right", glyph = Glyph.FLASH_ON, order = 110, usesFlashCount = true,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            show(t, false) // everything starts dark (the other side used to stay on)
            while (true) {
                for (g in listOf(a, b).filter { it.isNotEmpty() }) {
                    val f = (periodMs() / 8).coerceIn(35, 120)
                    show(t - g.toSet(), false)
                    repeat(flashCount.value) {
                        show(g, true); delay(f)
                        show(g, false); delay(f)
                    }
                    delay(half())
                }
                nextRound()
            }
        }
    }
}
