package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlin.math.exp
import kotlinx.coroutines.delay

/** Halogen-like: full on, then a warm exponential fade-out, side by side. */
internal object HalogenGlow : EffectSpec(
    title = "HALOGEN GLOW", subtitle = "Warm filament fade", glyph = Glyph.WB_INCANDESCENT, order = 150, blendInMs = 700L,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            val groups = if (sync || b.isEmpty()) listOf(t) else listOf(a, b)
            val tick = 30L
            val level = HashMap<Int, Float>()
            var activeIdx = 0
            while (true) {
                val g = groups[activeIdx % groups.size]
                g.forEach { level[it.index] = 100f }
                val stepDuration = (periodMs() * 1.4).toLong().coerceAtLeast(220)
                val tau = (stepDuration * 0.42f).coerceAtLeast(80f)
                val steps = (stepDuration / tick).toInt().coerceAtLeast(1)
                repeat(steps) {
                    t.forEach { lamp ->
                        val cur = level[lamp.index] ?: 0f
                        val next = if (cur < 2f) 0f else cur * exp(-tick / tau)
                        level[lamp.index] = next
                        val filamentColor = if (multicolor.value || alternate.value) lamp.color else next.coerceIn(0f, 100f)
                        emit(lamp, filamentColor, next)
                    }
                    delay(tick)
                }
                activeIdx++
                if (activeIdx % groups.size == 0) nextRound()
            }
        }
    }
}
