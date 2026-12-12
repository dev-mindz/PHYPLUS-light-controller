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

/** Thomas' scenario: every lamp keeps its own effect until it is synced. */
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
        val l = frames.filter { it.index == 0 }.map { it.brightness > 0f }
        val r = frames.filter { it.index == 1 }.map { it.brightness > 0f }
        assertTrue("too few frames: ${l.size}", l.size > 4)
        // The window can cut a left/right pair in half: compare the frames in between.
        val n = minOf(l.size, r.size)
        assertTrue(kotlin.math.abs(l.size - r.size) <= 1)
        assertEquals(r.take(n).drop(1).dropLast(1), l.take(n).drop(1).dropLast(1))

        // Panic: everything stops, no lamp is driven any more.
        fx.stopDetached(fade = false)
        lead.stop(fade = false)
        assertFalse(fx.owns(0) || fx.owns(1))
        assertTrue(fx.runningAll.value.isEmpty() || run { delay(100); fx.runningAll.value.isEmpty() })
        scope.cancel()
    }
}
