package com.h4control.effects.builtin

import com.h4control.effects.ColorFlags
import com.h4control.effects.EffectRun
import com.h4control.effects.EffectSpec
import com.h4control.effects.EffectsEngine
import com.h4control.effects.Glyph
import com.h4control.effects.WHITE
import com.h4control.effects.YELLOW
import kotlinx.coroutines.delay

/**
 * Both halves stay on; built around Multicolor (switched on when it is picked): left white, right
 * yellow, swapping every half cycle. With Alternate instead every lamp takes the round's colour;
 * with neither each lamp keeps its own colour.
 */
internal object DualTone : EffectSpec(
    title = "DUAL TONE", subtitle = "White / yellow split", glyph = Glyph.CONTRAST, order = 160,
    flags = ColorFlags(multicolor = true),
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            while (true) {
                val swap = round % 2 == 1
                when {
                    multicolor.value -> {
                        val leftCol = if (swap) YELLOW else WHITE
                        val rightCol = if (swap) WHITE else YELLOW
                        a.forEach { emit(it, leftCol, 100f, allowMulti = false) }
                        b.forEach { emit(it, rightCol, 100f, allowMulti = false) }
                    }
                    alternate.value -> t.forEach { emit(it, if (swap) WHITE else YELLOW, 100f, allowMulti = false) }
                    else -> t.forEach { emit(it, it.color, 100f, allowMulti = false) }
                }
                delay(half())
                nextRound()
            }
        }
    }
}
