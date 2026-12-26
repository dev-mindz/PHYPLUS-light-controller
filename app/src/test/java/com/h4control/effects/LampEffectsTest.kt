package com.h4control.effects

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/** Owner's scenario: every lamp keeps its own effect until it is synced. */
class LampEffectsTest {
    private data class Frame(val index: Int, val brightness: Float, val at: Long)

    private val left = EffectTarget(0, 0, 0)
    private val right = EffectTarget(1, 0, 1)

    @Test fun deselectedLampKeepsItsEffectUntilSync() = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Frame>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val fx = LampEffects(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {
                frames += Frame(index, brightness, System.currentTimeMillis())
            }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = if (index == 0) 100f else 0f
            override fun brightnessOf(index: Int) = 100f
        })
        val lead = fx.lead
        lead.morseWpm.value = 25

        // 1. Select all, Rapid strobe (white).
        val both = listOf(left, right)
        lead.start(Effect.RAPID_STROBE, both, 1, 2, handOver = fx.prepareLead(both))
        delay(300)
        assertEquals(Effect.RAPID_STROBE, fx.effectOf(0))
        assertEquals(Effect.RAPID_STROBE, fx.effectOf(1))

        // 2. Deselect left: it keeps strobing on its own.
        fx.deselect(setOf(1))
        delay(300)
        assertEquals(Effect.RAPID_STROBE, fx.effectOf(0))
        assertNotEquals(fx.groupOf(0), fx.groupOf(1))

        // 3. Morse on the right (the only selected lamp).
        lead.startMorse("SOS", listOf(right), 1, 2, handOver = fx.prepareLead(listOf(right)))
        delay(300)
        assertEquals(Effect.RAPID_STROBE, fx.effectOf(0))
        assertEquals(Effect.MORSE, fx.effectOf(1))
        assertEquals(setOf(Effect.RAPID_STROBE, Effect.MORSE), fx.runningAll.value)

        // 4. Select left again: nothing is sent to it, it keeps strobing.
        delay(300)
        assertEquals(Effect.RAPID_STROBE, fx.effectOf(0))

        // 5. Sync: left (selected later) follows right (selected first) into Morse.
        val p = fx.syncTo(ref = 1, others = listOf(left))
        assertEquals(Effect.MORSE, p?.effect)
        delay(500)
        assertEquals(Effect.MORSE, fx.effectOf(0))
        assertEquals(Effect.MORSE, fx.effectOf(1))
        assertEquals(fx.groupOf(0), fx.groupOf(1))
        assertEquals(setOf(Effect.MORSE), fx.runningAll.value)

        // Both lamps now flash the same Morse: same on/off sequence, and no strobe left on the left.
        frames.clear()
        delay(1_500)
        // Morse sends left then right for every on/off step: each such pair must agree.
        val seq = frames.toList()
        val pairs = seq.zipWithNext().filter { (a, b) -> a.index == 0 && b.index == 1 }
        assertTrue("too few pairs: ${pairs.size}", pairs.size > 4)
        pairs.forEach { (a, b) -> assertEquals("left $a vs right $b", b.brightness > 0f, a.brightness > 0f) }
        // And no strobe on the left any more: it never changes on its own between two pairs.
        assertTrue(seq.zipWithNext().none { (a, b) -> a.index == 0 && b.index == 0 })

        // Panic: everything stops, no lamp is driven any more.
        fx.stopDetached(fade = false)
        lead.stop(fade = false)
        assertFalse(fx.owns(0) || fx.owns(1))
        assertTrue(fx.runningAll.value.isEmpty() || run { delay(100); fx.runningAll.value.isEmpty() })
        scope.cancel()
    }

    /** Every lamp deselected and selected again: the effects go on, so the app must still name one as running. */
    @Test fun runningStateSurvivesReselecting() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val fx = LampEffects(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {}
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 100f
            override fun brightnessOf(index: Int) = 100f
        })
        val both = listOf(left, right)
        fx.lead.start(Effect.RAPID_STROBE, both, 1, 2, handOver = fx.prepareLead(both))
        delay(200)
        fx.deselect(setOf(0)) // right off the selection
        delay(200)
        fx.deselect(setOf(1)) // only right selected: left keeps the effect too, the selection's engine is idle
        delay(200)
        assertEquals(null, fx.lead.running.value)
        assertEquals(Effect.RAPID_STROBE, fx.running.value)
        assertEquals(fx.shown.value?.title, fx.runningTitle.value)
        fx.stopDetached(fade = false)
        delay(100)
        assertEquals(null, fx.running.value)
        scope.cancel()
    }

    /** Power off for one lamp: it leaves the effect, the other lamp keeps running it. */
    @Test fun releasedLampLeavesTheEffect() = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Frame>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val fx = LampEffects(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {
                frames += Frame(index, brightness, System.currentTimeMillis())
            }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 100f
            override fun brightnessOf(index: Int) = 100f
        })
        val both = listOf(left, right)
        fx.lead.start(Effect.RAPID_STROBE, both, 1, 2, handOver = fx.prepareLead(both))
        delay(300)
        fx.release(setOf(0))
        delay(200)
        assertEquals(null, fx.effectOf(0))
        assertFalse(fx.owns(0))
        assertEquals(Effect.RAPID_STROBE, fx.effectOf(1))
        frames.clear()
        delay(500)
        assertTrue("left still gets frames", frames.none { it.index == 0 })
        assertTrue("right stopped", frames.any { it.index == 1 })
        scope.cancel()
    }

    /** Lamps that kept an effect and are stopped again must leave nothing behind (memory leak check). */
    @Test fun stoppedOwnEffectsLeaveNoCoroutines() = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Default)
        val fx = LampEffects(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {}
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 100f
            override fun brightnessOf(index: Int) = 100f
        })
        delay(100)
        val before = job.children.count()
        repeat(200) {
            fx.startOwn { e -> e.start(Effect.RAPID_STROBE, listOf(left), 1, 2) }
            fx.stopDetached(fade = false)
        }
        delay(300)
        assertEquals(before, job.children.count())
        scope.cancel()
    }
}
