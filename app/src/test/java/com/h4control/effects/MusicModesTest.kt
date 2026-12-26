package com.h4control.effects

import com.h4control.audio.MusicFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What each music effect does with kicks, hard kicks, hi-hats, breaks and drops, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class MusicModesTest {
    private val own = 40f

    private inner class Rig(mode: MusicMode, val lamps: Int = 2, setup: EffectsEngine.() -> Unit = {}) {
        private val sched = TestCoroutineScheduler()
        private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        var sound = MusicFrame()
        val level = FloatArray(lamps)
        val color = FloatArray(lamps)

        /** Lamp levels at every step of 25 ms. */
        val seen = ArrayList<List<Float>>()

        val engine = EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {
                level[index] = brightness
                this@Rig.color[index] = color
            }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = own
            override fun brightnessOf(index: Int) = 100f
        }) { sched.currentTime }

        init {
            engine.randomSeed = { 1 }
            engine.musicMode.value = mode
            engine.setup()
            engine.startMusic({ sound }, List(lamps) { EffectTarget(it, 0, it) }, 1, lamps)
            run(50)
            seen.clear()
        }

        fun run(ms: Long) = repeat((ms / 25).toInt()) {
            sched.advanceTimeBy(25)
            sched.runCurrent()
            seen += level.toList()
        }
        fun kick(ms: Long = 500, hard: Float? = null): List<Int> {
            sound = sound.copy(bassHits = sound.bassHits + 1, bass = 1f, kick = hard ?: 1f)
            run(25)
            if (hard != null) sound = sound.copy(hardHits = sound.hardHits + 1)
            run(50)
            val lit = level.indices.filter { level[it] > 40f }
            sound = sound.copy(bass = 0f)
            run(ms - 75)
            return lit
        }
        fun hat() { sound = sound.copy(hatHits = sound.hatHits + 1); run(50) }
        /** Times lamp 0 went from dark to lit. */
        fun flashes() = (listOf(0f) + seen.map { it[0] }).zipWithNext().count { (a, b) -> a < 10f && b > 50f }
        fun end() = scope.cancel()
    }

    @Test fun savedBounceBecomesBeatChase() {
        assertEquals(MusicMode.BEAT_CHASE, MusicMode.ofName("BOUNCE"))
        assertEquals(MusicMode.SPLIT, MusicMode.ofName("SPLIT"))
        assertNull(MusicMode.ofName("NO SUCH MODE"))
        assertNull(MusicMode.ofName(null))
    }

    @Test fun beatChaseGoesRoundOneLampPerKick() {
        for (n in listOf(1, 2, 4, 6)) {
            val r = Rig(MusicMode.BEAT_CHASE, n)
            assertEquals(List(9) { listOf(it % n) }, List(9) { r.kick() })
            r.end()
        }
    }

    @Test fun beatRouletteIsOneRandomLampAndAllOnAHardKick() {
        for (n in listOf(1, 2, 4, 8)) {
            val r = Rig(MusicMode.BEAT_ROULETTE, n)
            val spins = List(40) { r.kick() }
            assertTrue("$n lamps: $spins", spins.all { it.size == 1 })
            assertEquals("every lamp gets a turn", n, spins.toSet().size)
            val same = spins.zipWithNext().count { (a, b) -> a == b }
            if (n > 2) assertEquals("always another lamp", 0, same)
            if (n == 2) assertTrue("not just left, right", same in 5..34)
            assertEquals((0 until n).toList(), r.kick(hard = 1.4f))
            r.end()
        }
    }

    @Test fun doubleHitCountsTheFlashes() {
        for ((hard, flashes) in listOf(null to 1, 1.3f to 2, 1.7f to 3)) {
            val r = Rig(MusicMode.DOUBLE_HIT)
            r.kick(ms = 1_000, hard = hard)
            assertEquals("strength $hard", flashes, r.flashes())
            assertEquals(0f, r.level[0], 0f)
            r.end()
        }
    }

    @Test fun dropDimsInTheBreakAndStrobesWhenTheBassIsBack() {
        val r = Rig(MusicMode.DROP, 4)
        repeat(4) { r.kick() }
        val beat = r.level[0]
        assertTrue("lit between the kicks: $beat", beat in 45f..70f)
        val dimming = List(6) {
            r.sound = r.sound.copy(breakMs = 1_000L * (it + 1))
            r.run(1_000)
            r.level[0]
        }
        assertEquals("slowly darker", dimming.sortedDescending(), dimming)
        assertTrue("$dimming", dimming.first() > 25f && dimming.last() < 10f)
        r.seen.clear()
        r.sound = r.sound.copy(breakMs = 0, drops = 1, bassHits = r.sound.bassHits + 1)
        r.run(2_000)
        assertEquals(8, r.flashes())
        assertTrue("all lamps together", r.seen.all { it.toSet().size == 1 })
        assertEquals("back to the beat light", 50f, r.level[0], 3f)
        r.end()
    }

    @Test fun glowIsNeverDark() {
        for (inverted in listOf(false, true)) {
            val r = Rig(MusicMode.GLOW) { musicInvert.value = inverted }
            repeat(4) { r.kick() }
            r.run(2_000)
            assertTrue(r.seen.all { it[0] >= 29f })
            assertTrue("moves on the kick", r.seen.maxOf { it[0] } - r.seen.minOf { it[0] } > 50f)
            r.end()
        }
    }

    @Test fun hatSparkleTicksWhiteNextToTheBass() {
        for (n in listOf(1, 2, 4)) {
            val r = Rig(MusicMode.HAT_SPARKLE, n) { musicToggles.follow(MusicMode.HAT_SPARKLE.flags) }
            r.kick()
            val bassLamp = 0
            val hatLamp = n - 1
            assertEquals("$n lamps: bass is yellow", YELLOW, r.color[bassLamp], 0f)
            assertTrue("bass side stays on: ${r.level[bassLamp]}", r.level[bassLamp] > 20f)
            if (n > 1) assertEquals("hat side dark", 0f, r.level[hatLamp], 0f)
            r.hat()
            assertEquals("tick is white", WHITE, r.color[hatLamp], 0f)
            assertTrue("tick: ${r.level[hatLamp]}", r.level[hatLamp] > 40f)
            r.run(200)
            if (n > 1) assertEquals("tick is short", 0f, r.level[hatLamp], 0f)
            r.end()
        }
    }

    @Test fun colorFadeFollowsTheTreble() {
        fun trebleSong(setup: EffectsEngine.() -> Unit): Pair<List<Float>, List<Float>> {
            val r = Rig(MusicMode.COLOR_FADE, setup = setup)
            val colors = ArrayList<Float>()
            val levels = ArrayList<Float>()
            for (hats in listOf(0.1f, 0.6f, 0.1f)) {
                r.sound = r.sound.copy(hats = hats)
                r.run(3_000)
                colors += r.color[0]
                levels += r.level[0]
            }
            r.end()
            return colors to levels
        }
        val (color, level) = trebleSong { musicMulticolor.value = true }
        assertTrue("$color", color[0] < color[1] && color[1] > 90f && color[2] < 30f)
        assertEquals("always lit", listOf(100f, 100f, 100f), level)
        val (invColor, _) = trebleSong { musicMulticolor.value = true; musicInvert.value = true }
        assertTrue("$invColor", invColor[1] < 10f)
        val (ownColor, ownLevel) = trebleSong { }
        assertTrue("own colour: $ownColor", ownColor.all { it == own })
        assertTrue("$ownLevel", ownLevel[1] > 95f && ownLevel[2] in 39f..60f)
    }

    @Test fun autoMixPlaysEveryOtherEffectAndSaysWhich() {
        for (n in listOf(1, 2, 4)) {
            val r = Rig(MusicMode.AUTO_MIX, n)
            val all = mixModes(n)
            assertFalse(MusicMode.AUTO_MIX in all)
            val played = List(all.size * 2) {
                r.kick(200) // the first kick after a full turn brings the next effect
                val now = r.engine.musicPlaying.value!!
                assertEquals("AUTO MIX · ${now.title}", r.engine.runningTitle.value)
                repeat(MIX_KICKS - 1) {
                    r.kick(200)
                    assertEquals(now, r.engine.musicPlaying.value)
                }
                now
            }
            assertEquals("each effect once per round", all.toSet(), played.take(all.size).toSet())
            assertEquals(all.toSet(), played.drop(all.size).toSet())
            played.zipWithNext { a, b -> assertNotEquals(a, b) }
            // Another tile ends the mix.
            r.engine.musicMode.value = MusicMode.GLOW
            r.run(100)
            assertNull(r.engine.musicPlaying.value)
            assertEquals("MUSIC · GLOW", r.engine.runningTitle.value)
            r.end()
        }
    }

    /** Colour toggles off again: every mode shows the main colour within one step, no beat needed. */
    @Test fun togglesOffIsTheMainColourAtOnce() {
        for (mode in MusicMode.entries) for (alternate in listOf(false, true)) {
            val r = Rig(mode, 4) { (if (alternate) musicAlternate else musicMulticolor).value = true; musicInvert.value = true }
            r.sound = r.sound.copy(level = 0.7f, hats = 0.7f)
            repeat(3) { r.kick(200); r.hat() }
            r.engine.musicMulticolor.value = false
            r.engine.musicAlternate.value = false
            r.sound = r.sound.copy(level = 0.8f, hats = 0.8f, bass = 0.2f)
            r.run(50)
            for (i in 0 until 4) if (r.level[i] > 0f) assertEquals("$mode, alternate $alternate, lamp $i", own, r.color[i], 0.5f)
            r.end()
        }
    }

    /** Silence, or no lamps connected and no sound yet: nothing flickers. */
    @Test fun silenceIsCalm() {
        for (mode in MusicMode.entries) for (n in listOf(1, 2, 4)) {
            val r = Rig(mode, n)
            r.run(3_000)
            assertEquals("$mode", 1, r.seen.drop(4).toSet().size)
            r.end()
        }
    }
}
