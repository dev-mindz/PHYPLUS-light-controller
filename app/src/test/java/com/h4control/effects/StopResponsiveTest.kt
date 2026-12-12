package com.h4control.effects

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/**
 * Stop: the lamps fade softly back to their light (~0.7 s), but the screen (buttons, preset
 * tiles, title) must show "stopped" at once instead of waiting for the fade.
 */
class StopResponsiveTest {
    @Test fun runningClearsBeforeTheFadeEnds() = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Long>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) { frames += System.currentTimeMillis() }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = 100f
        })
        engine.start(Effect.WIG_WAG, listOf(EffectTarget(0, 0, 0), EffectTarget(1, 0, 1)), 1, 2)
        delay(400)
        val stopping = scope.launch { engine.stop() }
        delay(100)
        assertNull("running still set during the fade", engine.running.value)
        assertNull(engine.runningTitle.value)
        assertTrue("fade already over: test proves nothing", stopping.isActive)
        stopping.join()
        scope.cancel()
    }
}
