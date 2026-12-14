package com.h4control.effects

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/** Effects on bigger grids address every lamp on its own, and only the lamps they were given. */
class GridOrderTest {
    private data class Frame(val index: Int, val color: Float, val brightness: Float)

    private val grid2x2 = listOf(EffectTarget(0, 0, 0), EffectTarget(1, 0, 1), EffectTarget(2, 1, 0), EffectTarget(3, 1, 1))

    private fun engine(frames: MutableList<Frame>, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis) =
        EffectsEngine(scope, object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) { frames += Frame(index, color, brightness) }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = 100f
        }, clock)

    private fun record(effect: Effect, targets: List<EffectTarget>, rows: Int, cols: Int, ms: Long = 2_000): List<Frame> = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Frame>())
        // Virtual time: the frames do not depend on how busy the test machine is.
        val sched = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val e = engine(frames, scope) { sched.currentTime }
        e.speed.value = 0.9f
        e.start(effect, targets, rows, cols)
        sched.advanceTimeBy(ms)
        sched.runCurrent()
        scope.cancel()
        frames.toList()
    }

    @Test fun sweepPathSnakesThrough2x2() {
        val e = EffectsEngine(CoroutineScope(Dispatchers.Default), object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {}
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
            override fun colorOf(index: Int) = 0f
            override fun brightnessOf(index: Int) = 100f
        })
        // Down the left column, up the right one.
        assertEquals(listOf(0, 2, 3, 1), e.sweepPath(grid2x2, 2, 2).map { it.index })
        assertEquals(listOf(0, 1), e.sweepPath(grid2x2.take(2), 1, 2).map { it.index })
        // 2x2: sweep is its own pattern now (no longer the same as wig-wag); 1x2 it still is.
        assertNull(e.duplicateOf(Effect.GRID_SWEEP, 2, 2))
        assertEquals(Effect.WIG_WAG, e.duplicateOf(Effect.GRID_SWEEP, 1, 2))
    }

    @Test fun sweepLightsOneLampAtATimeOn2x2() {
        val frames = record(Effect.GRID_SWEEP, grid2x2, 2, 2)
        // Group the frames in steps of 4 (one frame per lamp per step).
        val steps = frames.chunked(4).filter { it.size == 4 }
        assertTrue(steps.size > 6)
        steps.forEach { s -> assertEquals("step $s", 1, s.count { it.brightness > 0f }) }
        val litOrder = steps.map { s -> s.first { it.brightness > 0f }.index }
        assertEquals(listOf(0, 2, 3, 1, 3, 2), litOrder.take(6))
    }

    @Test fun pulseFlowsOverFourLamps() {
        val frames = record(Effect.PULSE, grid2x2, 2, 2, 1_500).drop(4 * 20) // skip the glide-in
        fun lamp(i: Int) = frames.filter { it.index == i }.map { it.brightness }
        // Lamps in the same column used to breathe together (2 + 2); now each has its own phase.
        for ((x, y) in listOf(0 to 2, 1 to 3, 0 to 1)) {
            val diff = lamp(x).zip(lamp(y)).maxOf { (p, q) -> kotlin.math.abs(p - q) }
            assertTrue("lamps $x and $y move together (max diff $diff)", diff > 20f)
        }
    }

    @Test fun onlySelectedLampsGetFrames() {
        val frames = record(Effect.WIG_WAG, listOf(grid2x2[0]), 2, 2, 800)
        assertTrue(frames.isNotEmpty())
        assertTrue(frames.all { it.index == 0 })
    }

    @Test fun droppedLampsGoBackToTheirLight() = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Frame>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val e = engine(frames, scope)
        e.start(Effect.RAPID_STROBE, grid2x2, 2, 2)
        delay(400)
        frames.clear()
        e.start(Effect.RAPID_STROBE, listOf(grid2x2[0]), 2, 2)
        delay(400)
        scope.cancel()
        val others = frames.filter { it.index != 0 }
        // Exactly one solid-light frame for each lamp that left the effect, then nothing.
        assertEquals(setOf(1, 2, 3), others.map { it.index }.toSet())
        assertEquals(3, others.size)
        assertTrue(others.all { it.brightness == 100f })
        assertTrue(!e.owns(1) && e.owns(0))
    }

    @Test fun handOverLeavesDroppedLampsAlone() = runBlocking {
        val frames = Collections.synchronizedList(mutableListOf<Frame>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val lead = engine(frames, scope)
        lead.start(Effect.RAPID_STROBE, grid2x2, 2, 2)
        delay(300)
        // Lamp 1 leaves the selection: a second engine keeps the strobe going there.
        val kept = engine(frames, scope)
        kept.copySettingsFrom(lead)
        kept.start(Effect.RAPID_STROBE, listOf(grid2x2[1]), 2, 2)
        lead.retarget(grid2x2 - grid2x2[1], handOver = true)
        delay(100)
        frames.clear()
        delay(400)
        // Both engines run; lamp 1 is driven only by the kept engine and never gets a solid frame.
        assertTrue(lead.owns(0) && !lead.owns(1) && kept.owns(1))
        assertTrue(frames.any { it.index == 1 && it.brightness == 0f })
        // Lamp 1 joins the selection again: the kept engine stops without touching it.
        kept.stopHandOver()
        assertNull(kept.running.value)
        assertNull(kept.plan)
        scope.cancel()
    }
}
