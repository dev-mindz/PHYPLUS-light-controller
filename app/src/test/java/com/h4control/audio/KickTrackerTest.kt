package com.h4control.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Hard kicks, breaks and drops, on made-up songs through the real [AudioAnalyzer]. */
class KickTrackerTest {
    private val sr = 44_100
    private val block = 512

    /** A piece of a song: [kick] = level of kick number n in this piece (0 = none), a melody and hi-hats on top. */
    private class Part(
        val seconds: Double, val melody: Double = 0.1, val hats: Double = 0.1, val noise: Double = 0.0, val kick: (Int) -> Double,
    )

    private fun song(bpm: Int, vararg parts: Part, gain: Double = 1.0): FloatArray {
        val rnd = Random(1)
        val beat = 60.0 / bpm
        return parts.flatMap { p ->
            List((p.seconds * sr).toInt()) { i ->
                val s = i.toDouble() / sr
                val n = (s / beat).toInt()
                val tb = s - n * beat
                val th = (s + beat / 2) % beat
                val x = p.kick(n) * sin(2 * PI * 55 * tb) * exp(-tb * 18) +
                    p.melody * (sin(2 * PI * 440 * s) + 0.5 * sin(2 * PI * 660 * s)) * (0.7 + 0.3 * sin(2 * PI * 0.4 * s)) +
                    p.hats * rnd.nextDouble(-1.0, 1.0) * exp(-th * 60) + p.noise * rnd.nextDouble(-1.0, 1.0)
                (gain * x).toFloat()
            }
        }.toFloatArray()
    }

    private fun play(sig: FloatArray, sensitivity: Float = 0.5f): List<MusicFrame> {
        val a = AudioAnalyzer(sr).also { it.sensitivity = sensitivity }
        return (0 until sig.size / block).map { a.process(sig.copyOfRange(it * block, (it + 1) * block)) }
    }

    private val same: (Int) -> Double = { 0.6 }
    private val none: (Int) -> Double = { 0.0 }
    private fun beat(seconds: Double) = Part(seconds, kick = same)
    private fun breakPart(seconds: Double) = Part(seconds, melody = 0.15, kick = none)
    private fun silence(seconds: Double, noise: Double = 0.0) = Part(seconds, 0.0, 0.0, noise, none)

    @Test fun normalBeatHasNoHardKicksAndNoDrops() {
        for (bpm in listOf(75, 100, 128, 150, 174)) for (sens in listOf(0f, 0.5f, 1f)) {
            val f = play(song(bpm, beat(20.0)), sens)
            assertTrue("$bpm bpm: kicks ${f.last().bassHits}", f.last().bassHits >= 20 * bpm / 60 - 4)
            assertEquals("$bpm bpm, sensitivity $sens: hard", 0L, f.last().hardHits)
            assertEquals("$bpm bpm: drops", 0L, f.last().drops)
            assertTrue("$bpm bpm: a break", f.all { it.breakMs == 0L })
        }
    }

    @Test fun everyFourthKickIsHard() {
        val f = play(song(128, Part(20.0) { if (it % 4 == 3) 0.9 else 0.6 }))
        // 42 kicks, 10 of them hard; the first few only set the usual level.
        assertTrue("hard ${f.last().hardHits}", f.last().hardHits in 8..10)
        assertEquals(0L, f.last().drops)
    }

    @Test fun hardKickIsKnownWithinTheFirstFlash() {
        val f = play(song(120, Part(12.0) { if (it == 20) 1.0 else 0.6 }))
        assertEquals(1L, f.last().hardHits)
        val at = f.indexOfFirst { it.hardHits == 1L }
        val kick = f.indexOfFirst { it.bassHits == f[at].bassHits }
        assertTrue("${(at - kick) * block * 1000 / sr} ms after the kick", (at - kick) * block * 1000 / sr <= 50)
    }

    @Test fun volumeDoesNotMatter() {
        val drop = arrayOf(beat(10.0), breakPart(8.0), beat(5.0))
        for (gain in listOf(1.0, 0.1)) {
            val f = play(song(128, *drop, gain = gain))
            assertEquals("gain $gain", 1L, f.last().drops)
        }
    }

    @Test fun bassBackAfterABreakIsOneDrop() {
        for (seconds in listOf(3.0, 8.0, 30.0)) {
            val f = play(song(150, beat(12.0), breakPart(seconds), beat(8.0)))
            assertEquals("break of $seconds s", 1L, f.last().drops)
            val at = f.indexOfFirst { it.drops == 1L } * block / sr.toDouble()
            assertEquals("time of the drop", 12.0 + seconds, at, 0.1)
            // Counted from the last kick, so up to one beat more than the part without kicks.
            val longest = f.maxOf { it.breakMs }
            assertTrue("break lasted $longest ms", longest in ((seconds - 0.7) * 1000).toLong()..((seconds + 0.45) * 1000).toLong())
            assertEquals("the break is over", 0L, f.last().breakMs)
        }
    }

    @Test fun shortSilenceRightBeforeTheDropIsPartOfTheBreak() {
        val f = play(song(150, beat(12.0), breakPart(6.0), silence(0.8), beat(5.0)))
        assertEquals(1L, f.last().drops)
    }

    @Test fun oneMissingKickIsNoBreak() {
        val f = play(song(120, Part(20.0) { if (it % 8 == 7) 0.0 else 0.6 }))
        assertEquals(0L, f.last().drops)
    }

    @Test fun pauseOrTheNextSongIsNoDrop() {
        for (noise in listOf(0.0, 0.002)) { // digital silence, and a microphone in a quiet room
            for (gap in listOf(0.5, 1.0, 2.0, 5.0, 20.0)) {
                val f = play(song(128, beat(12.0), silence(gap, noise), beat(10.0)))
                assertEquals("pause of $gap s, noise $noise", 0L, f.last().drops)
            }
            // The song ends with a quiet outro, then the next one starts.
            val f = play(song(128, beat(12.0), breakPart(6.0), silence(2.5, noise), beat(10.0)))
            assertEquals("outro, noise $noise", 0L, f.last().drops)
        }
    }

    @Test fun silenceEndsTheBreak() {
        val f = play(song(128, beat(12.0), breakPart(6.0), silence(5.0)))
        assertEquals(0L, f.last().breakMs)
    }

    @Test fun quietPartWithSoftKicksIsNoDrop() {
        val f = play(song(128, beat(12.0), Part(12.0, melody = 0.05) { 0.2 }, beat(10.0)))
        assertEquals(0L, f.last().drops)
    }

    @Test fun slowSongWithFewKicksHasNoDrops() {
        val f = play(song(60, Part(40.0) { if (it % 3 == 0) 0.6 else 0.0 }))
        assertEquals(0L, f.last().drops)
    }

    @Test fun songWithoutAnyBeatHasNoDrops() {
        val f = play(song(120, breakPart(20.0), beat(10.0)))
        assertEquals(0L, f.last().drops)
    }

    /** Phone audio: a snapshot every ~23 ms in coarse steps, each one levelled out by the Visualizer. */
    @Test fun phoneAudio() {
        fun run(kick: (Int) -> Float, quiet: (Float) -> Boolean): MusicFrame {
            val a = AudioAnalyzer(sr)
            val rnd = Random(3)
            var f = MusicFrame()
            var t = 0f
            while (t < 30_000f) {
                val bass = if (quiet(t)) 0f else kick((t / 500f).toInt()) * exp(-(t % 500f) / 60f)
                val rest = 0.25f + 0.05f * rnd.nextFloat()
                val norm = 0.9f / maxOf(bass + rest, 0.05f)
                val q = { x: Float -> (x * norm * 128).toInt() / 128f }
                f = a.processBands(q(bass), q(0.05f), q(bass + rest), 23f, t.toLong())
                t += 23f
            }
            return f
        }
        val steady = run({ 0.8f }, { false })
        assertTrue("kicks ${steady.bassHits}", steady.bassHits in 55..61)
        assertTrue("hard ${steady.hardHits}", steady.hardHits <= 1)
        assertEquals(0L, steady.drops)
        assertEquals(1L, run({ 0.8f }, { it in 12_000f..20_000f }).drops)
        val hard = run({ if (it % 4 == 3) 1.6f else 0.5f }, { false })
        assertTrue("hard ${hard.hardHits}", hard.hardHits in 10..15)
    }
}
