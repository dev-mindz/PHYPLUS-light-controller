package com.h4control.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * One analysed moment of music. Levels are 0–1 after automatic gain (so they do not depend on
 * the volume). Hit counters only ever go up: compare with the last value you saw to catch every
 * beat, even when you look less often than beats arrive.
 */
data class MusicFrame(
    val timeMs: Long = 0,
    val bass: Float = 0f,
    val hats: Float = 0f,
    val level: Float = 0f,
    val bassHits: Long = 0,
    val hatHits: Long = 0,
)

/**
 * Small real-time analyser, no FFT needed:
 *  - bass  = 2× one-pole low-pass at 150 Hz → envelope (fast attack, ~90 ms release)
 *  - hats  = signal minus a 5 kHz low-pass (= high-pass) → envelope (~40 ms release)
 *  - level = broadband envelope
 * Each envelope is normalised by its own slowly decaying peak (auto gain).
 * A "hit" is a sharp rise above the band's recent average, with a refractory time.
 */
class AudioAnalyzer(private val sampleRate: Int) {

    /** 0 = only big beats … 1 = everything triggers. */
    @Volatile var sensitivity = 0.5f

    private fun lpCoef(hz: Double) = (1.0 - exp(-2.0 * PI * hz / sampleRate)).toFloat()
    private fun envCoef(ms: Double) = (1.0 - exp(-1.0 / (sampleRate * ms / 1000.0))).toFloat()

    private val aBass = lpCoef(150.0)
    private val aHatLp = lpCoef(5_000.0)
    private val bassAtk = envCoef(4.0)
    private val bassRel = envCoef(90.0)
    private val hatAtk = envCoef(1.0)
    private val hatRel = envCoef(40.0)
    private val lvlAtk = envCoef(10.0)
    private val lvlRel = envCoef(150.0)

    private var lp1 = 0f
    private var lp2 = 0f
    private var hatLp = 0f
    private var bassEnv = 0f
    private var hatEnv = 0f
    private var lvlEnv = 0f

    // auto gain
    private var bassPeak = 1e-4f
    private var hatPeak = 1e-4f
    private var lvlPeak = 1e-4f

    // onset detection (per block)
    private var bassAvg = 0f
    private var hatAvg = 0f
    private var prevBass = 0f
    private var prevHat = 0f
    private var samples = 0L
    private var lastBassHitAt = -1_000_000L
    private var lastHatHitAt = -1_000_000L
    private var bassHits = 0L
    private var hatHits = 0L

    private fun env(e: Float, x: Float, atk: Float, rel: Float) = e + (if (x > e) atk else rel) * (x - e)

    /** Feed mono samples in -1..1. Returns the frame at the end of this block. */
    fun process(buf: FloatArray, n: Int = buf.size, nowMs: Long = samples * 1000 / sampleRate): MusicFrame {
        for (i in 0 until n) {
            val x = buf[i]
            lp1 += aBass * (x - lp1)
            lp2 += aBass * (lp1 - lp2)
            hatLp += aHatLp * (x - hatLp)
            bassEnv = env(bassEnv, abs(lp2), bassAtk, bassRel)
            hatEnv = env(hatEnv, abs(x - hatLp), hatAtk, hatRel)
            lvlEnv = env(lvlEnv, abs(x), lvlAtk, lvlRel)
        }
        samples += n
        return detect(bassEnv, hatEnv, lvlEnv, n.toFloat() / sampleRate, nowMs)
    }

    // Envelopes for the band input (Visualizer FFT): time-based, not per sample.
    private var vBass = 0f
    private var vHat = 0f
    private var vLvl = 0f

    private fun envT(e: Float, x: Float, dtMs: Float, atkMs: Float, relMs: Float): Float {
        val k = 1f - exp(-dtMs / (if (x > e) atkMs else relMs))
        return e + k * (x - e)
    }

    /**
     * Band energies measured elsewhere (e.g. from the system Visualizer's FFT, a snapshot every
     * ~20 ms). Same auto gain and beat detection as [process].
     */
    fun processBands(bassRaw: Float, hatRaw: Float, lvlRaw: Float, dtMs: Float, nowMs: Long): MusicFrame {
        vBass = envT(vBass, bassRaw, dtMs, 5f, 90f)
        vHat = envT(vHat, hatRaw, dtMs, 2f, 40f)
        vLvl = envT(vLvl, lvlRaw, dtMs, 10f, 150f)
        samples += (dtMs * sampleRate / 1000f).toLong()
        return detect(vBass, vHat, vLvl, dtMs / 1000f, nowMs)
    }

    private fun detect(bassEnv: Float, hatEnv: Float, lvlEnv: Float, blockSec: Float, nowMs: Long): MusicFrame {

        // Peaks fall ~50 % per 4 s, so quiet songs are scaled up again after a loud one.
        val fall = exp(-blockSec * 0.17f)
        bassPeak = max(bassEnv, bassPeak * fall).coerceAtLeast(1e-4f)
        hatPeak = max(hatEnv, hatPeak * fall).coerceAtLeast(1e-4f)
        lvlPeak = max(lvlEnv, lvlPeak * fall).coerceAtLeast(1e-4f)
        val silence = lvlEnv < 0.003f // ≈ -50 dBFS: treat as no music
        // A band is only scaled up to full when it is a real part of the sound: its peak is
        // floored at 15 % of the overall peak (otherwise the tiny treble of a kick drum would
        // be auto-gained into "hi-hats").
        val bass = if (silence) 0f else min(1f, bassEnv / max(bassPeak, lvlPeak * 0.15f))
        val hats = if (silence) 0f else min(1f, hatEnv / max(hatPeak, lvlPeak * 0.15f))
        val level = if (silence) 0f else min(1f, lvlEnv / lvlPeak)

        // Onsets: rising, above the ~0.4 s average by a margin set by the sensitivity.
        val avgK = 1f - exp(-blockSec / 0.4f)
        val margin = 0.35f - 0.25f * sensitivity // 0.35 … 0.10
        val nowS = samples
        if (!silence && bass > bassAvg + margin && bass > prevBass && bass > 0.35f &&
            nowS - lastBassHitAt > sampleRate * 0.14
        ) {
            bassHits++
            lastBassHitAt = nowS
        }
        if (!silence && hats > hatAvg + margin && hats > prevHat && hats > 0.3f &&
            nowS - lastHatHitAt > sampleRate * 0.07
        ) {
            hatHits++
            lastHatHitAt = nowS
        }
        bassAvg += avgK * (bass - bassAvg)
        hatAvg += avgK * (hats - hatAvg)
        prevBass = bass
        prevHat = hats
        return MusicFrame(nowMs, bass, hats, level, bassHits, hatHits)
    }

    companion object {
        /** Interleaved 16-bit PCM → mono floats. */
        fun toMono(pcm: ShortArray, n: Int, channels: Int, out: FloatArray): Int {
            val frames = n / channels
            for (f in 0 until frames) {
                var sum = 0f
                for (c in 0 until channels) sum += pcm[f * channels + c]
                out[f] = sum / (channels * 32768f)
            }
            return frames
        }

        fun rms(buf: FloatArray, n: Int): Float {
            var s = 0.0
            for (i in 0 until n) s += buf[i] * buf[i]
            return sqrt(s / max(1, n)).toFloat()
        }
    }
}
