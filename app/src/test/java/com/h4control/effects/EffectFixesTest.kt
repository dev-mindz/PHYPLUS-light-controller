package com.h4control.effects

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

/** One test per bug fixed for 0.22 (engine side). */
@OptIn(ExperimentalCoroutinesApi::class)
class EffectFixesTest {
    private data class Frame(val at: Long, val index: Int, val color: Float, val brightness: Float)

    private class Out(val clock: () -> Long) : EffectOutput {
        val frames = mutableListOf<Frame>()
        override fun frame(index: Int, color: Float, brightness: Float) { frames += Frame(clock(), index, color, brightness) }
        override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
        override fun colorOf(index: Int) = 100f
        override fun brightnessOf(index: Int) = 100f
    }

    private fun grid(rows: Int, cols: Int) = (0 until rows * cols).map { EffectTarget(it, it / cols, it % cols) }

    /** Frames of [ms] virtual time. */
    private fun record(ms: Long = 3_000, block: EffectsEngine.() -> Unit): List<Frame> {
        val sched = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val out = Out { sched.currentTime }
        EffectsEngine(scope, out) { sched.currentTime }.block()
        sched.advanceTimeBy(ms)
        sched.runCurrent()
        scope.cancel()
        return out.frames
    }

    @Test fun morseIgnoresTheEffectsInvert() {
        val plain = record { startMorse("SOS", grid(1, 2), 1, 2) }
        val inverted = record { invert.value = true; startMorse("SOS", grid(1, 2), 1, 2) }
        assertTrue(plain.any { it.brightness > 0f })
        assertEquals(plain, inverted)
    }

    /** Issue #11: Synced = every lamp does the same at the same time, in every effect on every grid. */
    @Test fun syncedMovesEveryLampTogether() {
        for (e in Effect.entries.filter { it.builtIn && it != Effect.DEMO }) for ((r, c) in listOf(1 to 2, 2 to 2, 3 to 3)) {
            val frames = record { mode.value = EffectMode.SYNCHRONIZED; start(e, grid(r, c), r, c) }
            val level = HashMap<Int, Float>()
            frames.groupBy { it.at }.forEach { (at, now) ->
                now.forEach { level[it.index] = it.brightness }
                assertEquals("$e ${r}x$c at $at ms: $level", 1, level.values.toSet().size)
            }
            if (e == Effect.GRID_SWEEP) assertTrue("sweep blinks", frames.map { it.brightness }.toSet() == setOf(0f, 100f))
        }
    }

    /** Issue #12: every lamp flashes as often as "Flashes per burst" says before the run moves on. */
    @Test fun cruiseStrobeFlashesTheSetNumberOfTimes() {
        for (n in listOf(1, 3, 5)) {
            val full = record(8_000) { flashCount.value = n; start(Effect.CRUISE_STROBE, grid(1, 2), 1, 2) }
                .filter { it.brightness == 100f }.map { it.index }
            assertTrue("too few flashes: ${full.size}", full.size > 2 * n)
            assertEquals(List(n) { 0 } + List(n) { 1 }, full.take(2 * n))
        }
        assertTrue(Effect.CRUISE_STROBE.spec.usesFlashCount)
    }

    /** Runs the newest task first: the worst case of a thread pool that swaps two starts. */
    private class NewestFirst : CoroutineDispatcher() {
        private val tasks = ArrayDeque<Runnable>()
        @Synchronized override fun dispatch(context: CoroutineContext, block: Runnable) { tasks.addLast(block) }
        @Synchronized private fun next() = tasks.removeLastOrNull()
        fun drain() { while (true) (next() ?: return).run() }
    }

    @Test fun theLastOfTwoQuickStartsWins() {
        val d = NewestFirst()
        val scope = CoroutineScope(SupervisorJob() + d)
        val e = EffectsEngine(scope, Out { 0L })
        e.start(Effect.WIG_WAG, grid(1, 2), 1, 2)
        e.start(Effect.RAPID_STROBE, grid(1, 2), 1, 2)
        d.drain()
        assertEquals(Effect.RAPID_STROBE, e.running.value)
        assertEquals(Effect.RAPID_STROBE, e.plan?.effect)
        scope.cancel()
    }

    @Test fun startAfterAWaitingStopKeepsItsPlan() {
        val sched = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val e = EffectsEngine(scope, Out { sched.currentTime }) { sched.currentTime }
        e.start(Effect.WIG_WAG, grid(1, 2), 1, 2)
        scope.launch { e.stop(fade = false) }
        scope.launch { e.start(Effect.RAPID_STROBE, grid(1, 2), 1, 2) }
        sched.advanceTimeBy(500)
        assertEquals(Effect.RAPID_STROBE, e.running.value)
        assertEquals(Effect.RAPID_STROBE, e.plan?.effect)
        scope.cancel()
    }

    @Test fun customEffectsWithTheSameNameAreToldApart() {
        val sched = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val e = EffectsEngine(scope, Out { sched.currentTime }) { sched.currentTime }
        fun custom(id: String) = CustomEffect(id, "Same name", listOf(Step(StepType.FLASH)))
        for (id in listOf("a", "b")) {
            e.startCustom(custom(id), grid(1, 2), 1, 2)
            sched.advanceTimeBy(300)
            assertEquals("Same name", e.runningTitle.value)
            assertEquals(id, e.runningCustomId.value)
        }
        e.start(Effect.WIG_WAG, grid(1, 2), 1, 2)
        sched.advanceTimeBy(300)
        assertNull(e.runningCustomId.value)
        scope.cancel()
    }
}
