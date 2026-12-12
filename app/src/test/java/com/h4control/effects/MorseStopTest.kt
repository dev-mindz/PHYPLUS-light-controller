package com.h4control.effects

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/**
 * Stopping Morse must not fade back up: a 0 -> 100 % ramp after the last letter looks like one
 * extra flash. The lamps go straight to their rest state (0 when the power is off).
 */
class MorseStopTest {
    private fun afterStop(rest: Float): List<Float> = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Pair<Int, Float>>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) { frames += index to brightness }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = rest
        })
        engine.morseRepeat.value = true
        engine.startMorse("E", listOf(EffectTarget(0, 0, 0)), 1, 1)
        delay(400)
        val before = frames.size
        engine.stop()
        val out = frames.drop(before).filter { it.first == 0 }.map { it.second }
        scope.cancel()
        out
    }

    @Test fun powerOnJumpsStraightToTheLight() {
        val b = afterStop(100f)
        assertTrue("no frame after stop", b.isNotEmpty())
        assertTrue("ramped instead of one switch: $b", b.all { it == 100f })
    }

    @Test fun powerOffStaysDark() {
        val b = afterStop(0f)
        assertEquals("lit up after stop: $b", emptyList<Float>(), b.filter { it > 0f })
    }
}
