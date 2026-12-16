package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlinx.coroutines.delay

/** Left and right half flash in turn. */
internal object WigWag : EffectSpec(
    title = "WIG-WAG", subtitle = "Left / right flash", glyph = Glyph.SWAP_HORIZ, order = 10,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            while (true) {
                show(a, true); show(b, false); delay(half())
                show(a, false); show(b, true); delay(half())
                nextRound()
            }
        }
    }

    override fun pattern(g: GridCells): List<Set<Int>> =
        listOf(g.all.filter { g.side(it) == 0 }.toSet(), g.all.filter { g.side(it) == 1 }.toSet())
}
