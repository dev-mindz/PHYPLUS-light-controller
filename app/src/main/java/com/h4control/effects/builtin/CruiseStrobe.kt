package com.h4control.effects.builtin

import com.h4control.effects.ColorFlags
import com.h4control.effects.EffectRun
import com.h4control.effects.EffectSpec
import com.h4control.effects.EffectTarget
import com.h4control.effects.EffectsEngine
import com.h4control.effects.Glyph
import com.h4control.effects.WHITE
import com.h4control.effects.YELLOW
import kotlinx.coroutines.delay

/**
 * A 20 % marker glow in the lamp's own colour, with N full flashes running over the lamps. Built
 * around Multicolor (switched on when it is picked): the flash takes the other colour than the
 * glow (yellow ⇄ white). Without it the flash is the lamp's own colour, with Alternate the
 * round's colour.
 */
internal object CruiseStrobe : EffectSpec(
    title = "CRUISE STROBE", subtitle = "Marker glow + #x flash", glyph = Glyph.FLARE, order = 140,
    flags = ColorFlags(multicolor = true), usesFlashCount = true,
) {
    private const val GLOW = 20f

    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val path = if (sync) listOf(t) else sweepPath(t, rows, cols).map { listOf(it) }
            fun flashColor(lamp: EffectTarget): Float = when {
                multicolor.value -> if (lamp.color < 50f) WHITE else YELLOW
                alternate.value -> if (round % 2 == 0) YELLOW else WHITE
                else -> lamp.color
            }
            // The effect picks its colours itself: emit's own Multicolor swap would also recolour the glow.
            fun glow(lamp: EffectTarget) = emit(lamp, lamp.color, GLOW, allowMulti = false)
            while (true) {
                for (activeGroup in path) {
                    val flashDur = (periodMs() / 5).coerceIn(35, 110)
                    val flashes = flashCount.value
                    repeat(flashes) { n ->
                        path.forEach { g ->
                            if (g == activeGroup) g.forEach { emit(it, flashColor(it), 100f, allowMulti = false) }
                            else g.forEach(::glow)
                        }
                        delay(flashDur)
                        t.forEach(::glow)
                        if (n < flashes - 1) delay(flashDur)
                    }
                    delay((periodMs() / 3).coerceAtLeast(40))
                }
                nextRound()
            }
        }
    }
}
