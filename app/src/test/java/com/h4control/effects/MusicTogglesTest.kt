package com.h4control.effects

import com.h4control.audio.MusicFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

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

    /**
     * Music that is loud all the time, with lamps set to yellow: a beat with Multicolor (or
     * [toggle]) on makes them white. [change] runs after that, without another beat.
     * @return true when every lamp then goes to [expected].
     */
    private fun turns(
        expected: Float,
        mode: MusicMode,
        toggle: EffectsEngine.() -> MutableStateFlow<Boolean> = { musicMulticolor },
        change: EffectsEngine.(own: MutableStateFlow<Float>) -> Unit,
    ): Boolean = runBlocking {
        val shown = ConcurrentHashMap<Int, Float>()
        val own = MutableStateFlow(YELLOW)
        val bass = AtomicLong(0)
        val level = AtomicInteger(0)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) { shown[index] = color }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = own.value
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = 100f
        })
        engine.toggle().value = true
        // Resting lamps are lit with Invert, so the flash modes show their colour between beats too.
        engine.musicInvert.value = true
        engine.musicMode.value = mode
        val feed = {
            // The level moves a little, as in real music.
            val l = if (level.incrementAndGet() % 2 == 0) 0.7f else 0.8f
            MusicFrame(level = l, bass = l, hats = l, bassHits = bass.get())
        }
        val lamps = listOf(EffectTarget(0, 0, 0), EffectTarget(1, 0, 1))
        try {
            engine.startMusic(feed, lamps, 1, 2)
            delay(200)
            // Beat until a lamp is white (Multicolor and Alternate swap the colour on every beat).
            withTimeout(5_000) {
                do { bass.incrementAndGet(); delay(100) } while (WHITE !in shown.values)
            }
            engine.change(own)
            withTimeoutOrNull(1_000) { while (shown.values.any { it != expected }) delay(20) } != null
        } finally {
            scope.cancel()
        }
    }

    /** Names the music modes that stay on the old colour. */
    private fun assertAll(modes: List<MusicMode>, turns: (MusicMode) -> Boolean) =
        assertEquals(emptyList<MusicMode>(), modes.filterNot(turns))

    // Bass + hats has fixed colours (kick yellow, hi-hat white), so a kick never makes it white.
    // Color fade only gets fully white on the loudest treble, and Auto mix is one of the others: both
    // are in MusicModesTest.
    private val multicolorModes = MusicMode.entries - MusicMode.BASS_HATS - MusicMode.COLOR_FADE - MusicMode.AUTO_MIX

    @Test fun multicolorOffGoesBackToTheMainColour() =
        assertAll(multicolorModes) { turns(YELLOW, it) { musicMulticolor.value = false } }

    @Test fun alternateOffGoesBackToTheMainColour() =
        assertAll(MusicMode.entries - MusicMode.AUTO_MIX) { turns(YELLOW, it, { musicAlternate }) { musicAlternate.value = false } }

    @Test fun mainColourReachesTheLampsAfterMulticolor() = assertAll(multicolorModes) {
        turns(40f, it) { own ->
            musicMulticolor.value = false
            own.value = 40f
        }
    }
}
