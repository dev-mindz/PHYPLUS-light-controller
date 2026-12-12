package com.h4control.effects

import com.h4control.audio.MusicFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections

/**
 * Music mode has its own Multicolor / Alternate / Invert: the effects tab's Invert must not
 * invert music mode, and music's Invert must not invert the effects.
 */
class MusicTogglesTest {
    /** Brightness of the lamp after a moment of silent music (BASS PULSE: silence = dark). */
    private fun silentMusic(setup: EffectsEngine.() -> Unit): Float = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Float>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) { frames += brightness }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = 100f
        })
        engine.setup()
        engine.musicMode.value = MusicMode.BASS_PULSE
        engine.startMusic({ MusicFrame() }, listOf(EffectTarget(0, 0, 0)), 1, 1)
        delay(300)
        val last = frames.last()
        scope.cancel()
        last
    }

    @Test fun effectsInvertDoesNotTouchMusic() {
        assertEquals(0f, silentMusic { invert.value = true }, 0.01f)
    }

    @Test fun musicInvertInvertsMusic() {
        assertEquals(100f, silentMusic { musicInvert.value = true }, 0.01f)
    }

    @Test fun togglesAreSeparateStates() {
        val e = EffectsEngine(CoroutineScope(Dispatchers.Unconfined), object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {}
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = 100f
        })
        e.invert.value = true
        e.multicolor.value = true
        assertEquals(false, e.musicInvert.value)
        assertEquals(false, e.musicMulticolor.value)
        e.musicAlternate.value = true
        assertEquals(false, e.alternate.value)
    }
}
