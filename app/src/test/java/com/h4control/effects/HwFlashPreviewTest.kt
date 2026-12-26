package com.h4control.effects

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** HW FLASH: the lamps blink by themselves, so only the preview gets a blink from the app. */
@OptIn(ExperimentalCoroutinesApi::class)
class HwFlashPreviewTest {
    private val sched = TestCoroutineScheduler()
    private val sent = mutableListOf<Float>()
    private val switched = mutableListOf<Boolean>()
    private val output = object : EffectOutput {
        override fun frame(index: Int, color: Float, brightness: Float) { sent += brightness }
        override suspend fun hwFlash(indices: List<Int>, on: Boolean) { switched += on }
        override fun colorOf(index: Int) = 100f
        override fun brightnessOf(index: Int) = 80f
    }

    private fun run(ms: Long) {
        sched.advanceTimeBy(ms)
        sched.runCurrent()
    }

    @Test fun previewBlinksSevenTimesPerSecondAndTheLampsGetNothingExtra() {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val e = EffectsEngine(scope, output) { sched.currentTime }
        e.start(Effect.HW_FLASH, listOf(EffectTarget(0, 0, 0), EffectTarget(1, 0, 1)), 1, 2)
        run(1)
        var last = 0f
        var flashes = 0
        repeat(1_000) {
            val now = e.preview.value.getValue(0).brightness
            assertEquals("both lamps blink together", now, e.preview.value.getValue(1).brightness)
            if (now > 0f && last == 0f) flashes++
            last = now
            run(1)
        }
        assertTrue("$flashes flashes in a second", flashes in 7..8)
        assertEquals("one solid frame per lamp, then the firmware does it", listOf(80f, 80f), sent)
        assertEquals(listOf(true), switched)

        // Stop in the dark half: the lamps must not fade up from black.
        while (e.preview.value.getValue(0).brightness > 0f) run(1)
        sent.clear()
        scope.launch { e.stop() }
        run(2_000)
        assertEquals(listOf(true, false), switched)
        assertTrue("fade after stop: $sent", sent.isNotEmpty() && sent.all { it == 80f })
        scope.cancel()
    }
}
