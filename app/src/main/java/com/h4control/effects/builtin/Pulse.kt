package com.h4control.effects.builtin

import com.h4control.effects.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlinx.coroutines.delay

/** Breathing light, as a wave over the lamps. */
internal object Pulse : EffectSpec(
    title = "PULSE", subtitle = "Breathing", glyph = Glyph.WAVES, order = 300, demoMs = 7_000L, blendInMs = 700L,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) {
        with(r) {
            var phase = PI // start at full brightness (the light is on) and breathe down; darkest at 2πk
            val tick = 40L
            // 0 → lamp brightness → 0 (emit scales the level by the lamp's own brightness).
            fun level(ph: Double) = (100.0 * (0.5 - 0.5 * cos(ph))).toFloat()
            fun colorAt(x: EffectTarget, ph: Double): Float =
                if (!multicolor.value && !alternate.value) x.color
                else if (floor(ph / (2 * PI)).toLong() % 2 == 0L) WHITE else YELLOW // swaps while darkest
            // A wave that flows over every lamp in sweep order (2 lamps: counter-phase, as before).
            val offs = waveOffsets(t, rows, cols, sync)
            while (true) {
                val periodT = (periodMs() * 4).coerceAtLeast(600)
                t.forEach { val ph = phase + offs.getValue(it.index); emit(it, colorAt(it, ph), level(ph), allowMulti = false) }
                phase += 2 * PI * tick / periodT
                delay(tick)
            }
        }
    }
}
