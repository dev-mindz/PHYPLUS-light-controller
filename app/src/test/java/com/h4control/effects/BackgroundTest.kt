package com.h4control.effects

import com.h4control.audio.MusicFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Background: between flashes a lamp glows in the opposite colour instead of going dark (issue 13). */
@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundTest {
    private class Frame(val time: Long, val lamp: Int, val color: Float, val brightness: Float)

    private class Rig(own: Float = WHITE, val lamps: Int = 2, bright: Float = 100f, setup: EffectsEngine.() -> Unit = {}) {
        val sched = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val frames = ArrayList<Frame>()
        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {
                frames += Frame(sched.currentTime, index, color, brightness)
            }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) = Unit
            override fun colorOf(index: Int) = own
            override fun brightnessOf(index: Int) = bright
        }) { sched.currentTime }.apply { randomSeed = { 1 }; setup() }
        val targets = (0 until lamps).map { EffectTarget(it, 0, it) }

        fun run(ms: Long) { sched.advanceTimeBy(ms); sched.runCurrent() }
        fun play(e: Effect, ms: Long = 5_000): List<Frame> {
            engine.start(e, targets, 1, lamps)
            run(ms)
            return frames.toList().also { scope.cancel() }
        }
        fun last(lamp: Int = 0) = frames.last { it.lamp == lamp }
    }

    @Test fun glowIsAPartOfTheCurrentBrightnessInTheOppositeColour() {
        val f = Rig(own = 20f, bright = 25f) { background.value = true }.play(Effect.WIG_WAG)
        assertEquals(setOf(20f to 25f, 80f to 2.5f), f.map { it.color to it.brightness }.toSet())
    }

    @Test fun offChangesNothing() {
        for (e in Effect.entries.filter { it.builtIn }) {
            val plain = Rig().play(e).map { listOf(it.time, it.lamp, it.color, it.brightness) }
            val set = Rig { backgroundLevel.value = 40; musicBackground.value = true }.play(e)
                .map { listOf(it.time, it.lamp, it.color, it.brightness) }
            assertEquals(e.name, plain, set)
        }
    }

    @Test fun effectsThatNeverGoDarkStayAsTheyAre() {
        for (e in Effect.entries.filter { it.builtIn && it != Effect.DEMO }) {
            val plain = Rig().play(e)
            val lit = Rig { background.value = true; backgroundLevel.value = 50 }.play(e)
            assertEquals("${e.name}: other timing", plain.map { it.time to it.lamp }, lit.map { it.time to it.lamp })
            for (lamp in 0..1) {
                val dark = plain.filter { it.lamp == lamp }.indexOfFirst { it.brightness < DARK_LEVEL }
                fun look(l: List<Frame>) = l.filter { it.lamp == lamp }.map { it.color to it.brightness }
                if (dark < 0) assertEquals("${e.name} lamp $lamp", look(plain), look(lit))
                else assertTrue("${e.name}: still dark", lit.filter { it.lamp == lamp }.drop(dark).all { it.brightness >= 49.99f })
            }
        }
    }

    @Test fun multicolorGlowsOppositeToTheLastFlash() {
        val f = Rig(own = 50f, lamps = 1) { background.value = true; multicolor.value = true }.play(Effect.RAPID_STROBE)
        val looks = f.map { it.color to it.brightness }.distinctUntilChanged()
        val from = looks.indexOf(WHITE to 100f)
        assertEquals(
            listOf(WHITE to 100f, YELLOW to 10f, YELLOW to 100f, WHITE to 10f, WHITE to 100f),
            looks.drop(from).take(5),
        )
    }

    private fun <T> List<T>.distinctUntilChanged() = filterIndexed { i, x -> i == 0 || this[i - 1] != x }

    @Test fun fadesRunOverIntoTheGlowWithoutAJump() {
        val r = Rig(own = WHITE, lamps = 1) { background.value = true }
        r.engine.start(Effect.MORSE, r.targets, 1, 1) // any running effect; the frames come from here
        r.run(10)
        r.engine.start(Effect.WIG_WAG, r.targets, 1, 1)
        r.run(10)
        fun at(level: Float) = with(r.engine) { emit(r.targets[0], WHITE, level); r.last() }
        at(100f); at(0f); at(100f)
        val fall = listOf(12f, 10f, 5f, 0f).map { at(it) }
        assertEquals(listOf(12f, 10f, 10f, 10f), fall.map { it.brightness })
        assertEquals(listOf(100f, 100f, 50f, 0f), fall.map { it.color })
        r.scope.cancel()
    }

    @Test fun theSliderWorksWhileALampIsDark() {
        val r = Rig(lamps = 1) { background.value = true; speed.value = 0f }
        r.engine.start(Effect.RAPID_STROBE, r.targets, 1, 1)
        while (r.frames.isEmpty() || r.last().brightness > 10f) r.run(10)
        r.engine.backgroundLevel.value = 30
        r.engine.refreshBackground()
        assertEquals(YELLOW to 30f, r.last().let { it.color to it.brightness })
        r.engine.background.value = false
        r.engine.refreshBackground()
        assertEquals(0f, r.last().brightness)
        // Stopped: no late frames over the normal light.
        r.scope.launch { r.engine.stop(fade = false) }
        r.run(500)
        val n = r.frames.size
        r.engine.refreshBackground()
        assertEquals(n, r.frames.size)
        r.scope.cancel()
    }

    @Test fun musicHasItsOwnAndFollowsItLive() {
        val r = Rig(own = YELLOW) { background.value = true; musicMode.value = MusicMode.BASS_FLASH }
        r.engine.startMusic({ MusicFrame() }, r.targets, 1, 2)
        r.run(200)
        assertEquals("the Effects toggle does not touch music", 0f, r.last().brightness)
        r.engine.musicBackground.value = true
        r.run(50)
        assertEquals(WHITE to 10f, r.last().let { it.color to it.brightness })
        r.engine.musicBackgroundLevel.value = 25
        r.run(50)
        assertEquals(25f, r.last().brightness)
        r.engine.musicMode.value = MusicMode.GLOW // never dark: its own light again
        r.run(50)
        assertEquals(YELLOW, r.last().color)
        r.scope.cancel()
    }

    @Test fun morseAndPadsStayDark() {
        val morse = Rig(lamps = 1) { background.value = true }
        morse.engine.startMorse("E", morse.targets, 1, 1)
        morse.run(100)
        assertEquals(0f, morse.last().brightness)
        morse.scope.cancel()
        val pads = Rig(lamps = 1) { background.value = true; padsInvert.value = true }
        pads.scope.launch { pads.engine.startPads(pads.targets) }
        pads.run(100)
        assertEquals(0f, pads.last().brightness)
        pads.scope.cancel()
    }

    @Test fun toggleFollowsTheEffectUnlessLocked() {
        val r = Rig()
        val bar = r.engine.effectToggles
        assertFalse(bar.background.value)
        bar.set(ColorToggle.BACKGROUND, true)
        bar.follow(ColorFlags())
        assertFalse(bar.background.value)
        bar.set(ColorToggle.BACKGROUND, true)
        bar.toggleLock(ColorToggle.BACKGROUND)
        bar.follow(ColorFlags())
        assertTrue(bar.background.value)
        assertFalse(r.engine.musicToggles.background.value)
        r.scope.cancel()
    }
}
