package com.h4control.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class AudioAnalyzerTest {
    private val sr = 44_100
    private val block = 512

    /** Synthetic track: kick drum (decaying 55 Hz sine) at [bpm], optional hi-hat noise bursts on the off-beats. */
    private fun track(seconds: Double, bpm: Int, hats: Boolean, kickGain: Float = 0.8f): FloatArray {
        val n = (seconds * sr).toInt()
        val out = FloatArray(n)
        val beat = sr * 60.0 / bpm
        val rnd = Random(1)
        for (i in 0 until n) {
            val tb = (i % beat) / sr // seconds since last beat
            val kick = kickGain * sin(2 * PI * 55 * tb) * kotlin.math.exp(-tb * 18)
            var x = kick
            if (hats) {
                val th = ((i + beat / 2) % beat) / sr
                // white noise high-passed by differencing, short decay
                x += 0.25 * (rnd.nextDouble(-1.0, 1.0)) * kotlin.math.exp(-th * 60)
            }
            out[i] = x.toFloat()
        }
        return out
    }

    private fun run(a: AudioAnalyzer, sig: FloatArray): MusicFrame {
        var f = MusicFrame()
        var i = 0
        while (i + block <= sig.size) {
            f = a.process(sig.copyOfRange(i, i + block))
            i += block
        }
        return f
    }

    @Test fun countsKicksAt120Bpm() {
        val a = AudioAnalyzer(sr)
        val f = run(a, track(10.0, 120, hats = false))
        // 20 beats in 10 s; allow the first one or two to be used for auto gain.
        assertTrue("bass hits ${f.bassHits}", f.bassHits in 17..21)
        assertTrue("hat hits ${f.hatHits} should be few without hats", f.hatHits < 8)
    }

    @Test fun separatesHatsFromKicks() {
        val a = AudioAnalyzer(sr)
        val f = run(a, track(10.0, 120, hats = true))
        assertTrue("bass hits ${f.bassHits}", f.bassHits in 17..22)
        assertTrue("hat hits ${f.hatHits}", f.hatHits in 15..22)
    }

    @Test fun volumeIndependent() {
        val loud = run(AudioAnalyzer(sr), track(8.0, 128, hats = false, kickGain = 0.9f)).bassHits
        val quiet = run(AudioAnalyzer(sr), track(8.0, 128, hats = false, kickGain = 0.05f)).bassHits
        assertTrue("loud $loud vs quiet $quiet", kotlin.math.abs(loud - quiet) <= 2)
    }

    @Test fun silenceDoesNothing() {
        val f = run(AudioAnalyzer(sr), FloatArray(sr * 3))
        assertEquals(0L, f.bassHits)
        assertEquals(0f, f.level)
    }

    /** Band input as the Visualizer gives it: a snapshot every ~23 ms, 8-bit-ish coarse values. */
    @Test fun bandInputCountsKicks() {
        val a = AudioAnalyzer(sr)
        var f = MusicFrame()
        val dt = 23f
        var t = 0f
        val rnd = Random(3)
        while (t < 10_000f) {
            val sinceBeat = t % 500f // 120 bpm
            val bass = (0.9f * kotlin.math.exp(-sinceBeat / 60f) + 0.05f * rnd.nextFloat())
            val sinceHat = (t + 250f) % 500f
            val hats = 0.3f * kotlin.math.exp(-sinceHat / 20f) + 0.02f * rnd.nextFloat()
            val q = { x: Float -> (x * 128).toInt() / 128f } // 8-bit steps
            f = a.processBands(q(bass), q(hats), q(bass + hats + 0.05f), dt, t.toLong())
            t += dt
        }
        assertTrue("bass hits ${f.bassHits}", f.bassHits in 17..21)
        assertTrue("hat hits ${f.hatHits}", f.hatHits in 14..21)
    }
}
