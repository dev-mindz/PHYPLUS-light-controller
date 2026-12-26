package com.h4control.effects

import com.h4control.audio.MusicFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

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

    /** Off and on again within the fade: no waiting, also with a second stop in between. */
    @Test fun startDuringTheFadeTakesOver() = runBlocking {
        val last = ConcurrentHashMap<Int, Float>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) { last[index] = brightness }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = 80f
        })
        val (a, b) = listOf(EffectTarget(0, 0, 0), EffectTarget(1, 0, 1))
        engine.startMusic({ MusicFrame() }, listOf(a, b), 1, 2) // silence: both dark
        delay(200)
        repeat(2) { scope.launch(start = CoroutineStart.UNDISPATCHED) { engine.stop() } }
        delay(150)
        engine.startMusic({ MusicFrame() }, listOf(a), 1, 2)
        assertEquals(1, engine.startsWaiting.value)
        delay(200)
        assertEquals(Effect.MUSIC, engine.running.value)
        assertEquals(0, engine.startsWaiting.value)
        assertEquals("the lamp the new effect does not use shows its own light", 80f, last[1]!!, 0.01f)
        scope.cancel()
    }
}
