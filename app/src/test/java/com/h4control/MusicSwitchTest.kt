package com.h4control

import android.Manifest
import android.media.audiofx.Visualizer
import androidx.test.core.app.ApplicationProvider
import com.h4control.audio.MusicFrame
import com.h4control.audio.MusicInput.Source
import com.h4control.effects.Effect
import com.h4control.effects.MusicMode
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioRecord
import org.robolectric.shadows.ShadowVisualizer

/**
 * Music mode switched on and off faster than the lamps fade: the last tap wins. The real controller
 * with a fake Visualizer / microphone (Robolectric, so it runs with the screenshots: -Pscreenshots).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [MusicSwitchTest.Phone::class])
class MusicSwitchTest {
    /** Phone audio that always plays; [broken] = Android refuses the Visualizer. */
    @Implements(Visualizer::class)
    class Phone : ShadowVisualizer() {
        @Implementation
        override fun native_getFft(fft: ByteArray): Int {
            fft.fill(if (beat()) 100 else 5)
            return Visualizer.SUCCESS
        }

        @Implementation
        override fun native_setCaptureSize(size: Int): Int {
            if (broken) error("refused")
            return super.native_setCaptureSize(size)
        }

        companion object {
            @JvmStatic
            @Implementation
            fun getCaptureSizeRange() = intArrayOf(128, 1024)
        }
    }

    private val c get() = ApplicationProvider.getApplicationContext<H4App>().controller

    @Before fun setUp() {
        broken = false
        shadowOf(ApplicationProvider.getApplicationContext<H4App>()).grantPermissions(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.BLUETOOTH_CONNECT,
        )
        ShadowAudioRecord.setSourceProvider {
            object : ShadowAudioRecord.AudioRecordSource {
                override fun readInShortArray(audioData: ShortArray, offset: Int, size: Int, isBlocking: Boolean): Int {
                    Thread.sleep(10)
                    val loud: Short = if (beat()) 20_000 else 1_000
                    for (i in offset until offset + size) audioData[i] = if (i / 200 % 2 == 0) loud else (-loud).toShort()
                    return size
                }
            }
        }
        c.bus.demo = true
        c.setMusicMode(MusicMode.BASS_PULSE) // the lamps follow the bass, beat or not
        runBlocking { withTimeout(10_000) { c.config.first { it.loaded } } }
    }

    @After fun tearDown() {
        c.music.stop()
        // The settings store outlives the test: Bass pulse must not leak into ScreenshotTest.
        runBlocking { c.prefs.clear() }
        c.scope.cancel()
        ShadowAudioRecord.clearSource()
    }

    private fun on(source: Source) = if (source == Source.PHONE) c.startMusicPhone() else c.startMusicMic()

    private fun start(source: Source) = assertTrue("${c.music.status.value}", on(source))

    private fun captureThreads() = Thread.getAllStackTraces().keys.count { it.name == "h4-music" }

    /** On means on: the sound is analysed (meters) and the lamps in the preview move. */
    private suspend fun assertPlays(source: Source, what: String) {
        assertEquals(what, Effect.MUSIC, c.fx.running.value)
        assertEquals(what, source, c.music.source.value)
        assertEquals("$what: capture threads", 1, captureThreads())
        val frame = c.music.frame.value
        val lamps = HashSet<Any>()
        repeat(40) { lamps += c.preview.value; delay(25) }
        assertNotEquals("$what: the meters stand still", frame, c.music.frame.value)
        assertFalse("$what: the preview stands still", lamps.size < 3)
    }

    private fun assertOff(what: String) {
        assertNull(what, c.fx.running.value)
        assertNull("$what: still listening", c.music.source.value)
        assertEquals("$what: capture threads", 0, captureThreads())
        assertEquals(what, MusicFrame(), c.music.frame.value)
    }

    @Test fun lastTapOnPlays() = runBlocking {
        for (source in Source.entries) for (gap in listOf(0L, 60L, 150L, 290L, 500L)) {
            start(source)
            repeat(3) {
                delay(gap); c.stopEffect()
                delay(gap); start(source)
            }
            delay(1_500)
            assertPlays(source, "$source, a tap every $gap ms")
        }
    }

    @Test fun lastTapOffStops() = runBlocking {
        for (source in Source.entries) for (gap in listOf(0L, 60L, 150L)) {
            repeat(3) {
                start(source); delay(gap)
                c.stopEffect(); delay(gap)
            }
            delay(1_500)
            assertOff("$source, a tap every $gap ms")
        }
    }

    @Test fun startDoesNotWaitForTheFade() = runBlocking {
        start(Source.PHONE); delay(300)
        c.stopEffect(); delay(100)
        start(Source.PHONE)
        withTimeout(300) { c.fx.running.first { it == Effect.MUSIC } }
        Unit
    }

    @Test fun lastSourceWins() = runBlocking {
        repeat(4) { for (s in Source.entries) { start(s); delay(40) } }
        delay(1_000)
        assertPlays(Source.MIC, "switching source")
    }

    @Test fun anotherEffectEndsTheCapture() = runBlocking {
        start(Source.PHONE); delay(50)
        c.stopEffect(); delay(50)
        start(Source.PHONE)
        c.startEffect(Effect.WIG_WAG)
        delay(1_500)
        assertEquals(Effect.WIG_WAG, c.fx.running.value)
        assertNull(c.music.source.value)
        assertEquals(0, captureThreads())
    }

    @Test fun failedStartSwitchesOff() = runBlocking {
        start(Source.MIC); delay(300)
        broken = true
        assertFalse(on(Source.PHONE))
        delay(1_500)
        assertOff("switched to phone audio that does not start")
    }

    companion object {
        @Volatile private var broken = false

        /** The fake music: a loud beat every 400 ms. */
        private fun beat() = System.currentTimeMillis() % 400 < 120
    }
}
