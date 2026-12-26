package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Lamp after lamp: N flashes and stays on, then N flashes and goes off. */
internal object Stack : EffectSpec(
    title = "STACK", subtitle = "#x on, then #x off", glyph = Glyph.LAYERS, order = 240, usesFlashCount = true,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            // One lamp after the other (grid order): N flashes and stay on … then N flashes and off.
            val groups = if (sync) listOf(t) else t.sortedBy { it.index }.map { listOf(it) }
            show(t, false)
            while (true) {
                for (stayOn in listOf(true, false)) {
                    for (g in groups) {
                        val f = (periodMs() / 8).coerceIn(35, 120)
                        repeat(flashCount.value) {
                            show(g, !stayOn); delay(f)
                            show(g, stayOn); delay(f)
                        }
                        show(g, stayOn)
                        delay(half())
                    }
                }
                nextRound()
            }
        }
    }
}
