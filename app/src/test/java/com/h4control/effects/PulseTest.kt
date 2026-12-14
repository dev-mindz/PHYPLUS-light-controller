package com.h4control.effects

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/** Pulse must breathe smoothly on every lamp: no sudden jumps in the frames that are sent. */
class PulseTest {
    private data class Frame(val index: Int, val color: Float, val brightness: Float)

    private fun record(brightness: Float, mode: EffectMode): List<Frame> = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Frame>())
        // Virtual time: the frames do not depend on how busy the test machine is.
        val sched = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) { frames += Frame(index, color, brightness) }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = brightness
        }, clock = { sched.currentTime })
        engine.mode.value = mode
        engine.start(Effect.PULSE, listOf(EffectTarget(0, 0, 0), EffectTarget(1, 0, 1)), 1, 2)
        sched.advanceTimeBy(3_000)
        sched.runCurrent()
        scope.cancel()
        frames.toList()
    }

    private fun check(brightness: Float, mode: EffectMode) {
        val frames = record(brightness, mode)
        for (lamp in 0..1) {
            // Skip the 700 ms glide-in at the start.
            val b = frames.filter { it.index == lamp }.map { it.brightness }.drop(20)
            assertTrue("lamp $lamp got too few frames: ${b.size}", b.size > 30)
            val maxJump = b.zipWithNext { x, y -> kotlin.math.abs(y - x) }.maxOrNull() ?: 0f
            assertTrue(
                "lamp $lamp ($mode, $brightness %) jumps by $maxJump: ${b.take(80).joinToString { "%.1f".format(it) }}",
                maxJump <= brightness * 0.25f + 1f,
            )
            val colors = frames.filter { it.index == lamp }.map { it.color }.drop(20).distinct()
            assertTrue("lamp $lamp colour changes: $colors", colors.size == 1)
        }
    }

    @Test fun perLightFull() = check(100f, EffectMode.INDEPENDENT)
    @Test fun perLightLow() = check(25f, EffectMode.INDEPENDENT)
    @Test fun syncedFull() = check(100f, EffectMode.SYNCHRONIZED)
}
