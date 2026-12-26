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
    /** Kicks clearly harder than the ones before them (counted a moment after [bassHits]). */
    val hardHits: Long = 0,
    /** Strength of the last kick: 1 = like the ones before it. */
    val kick: Float = 1f,
    /** How long the song has been in a break (the beat ran, the bass is gone), 0 = no break. */
    val breakMs: Long = 0,
    /** Times the bass came back after a break. */
    val drops: Long = 0,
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
    private val kicks = KickTracker()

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
        val bassBefore = bassHits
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
        kicks.update(bassEnv, lvlEnv, bassHits != bassBefore, silence, sensitivity, blockSec * 1000f)
        return MusicFrame(
            nowMs, bass, hats, level, bassHits, hatHits, kicks.hardHits, kicks.strength, kicks.breakMs, kicks.drops,
        )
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

/**
 * Looks at the kicks one level up from [AudioAnalyzer]'s beat detection: how hard a kick is next to
 * the ones before it, and whether the song is in a break (bass gone) or drops back in.
 *
 * It works on the bass level before the auto gain, always compared with the last few kicks of the
 * same song, so the volume does not matter. Phone audio arrives already levelled out by Android
 * (Visualizer, SCALING_MODE_NORMALIZED): there a kick is "hard" when it has more bass in it than the
 * others, not when it is simply louder.
 */
internal class KickTracker {
    /** Extra hard kicks so far (each one is also a normal kick, up to [KICK_MS] earlier). */
    var hardHits = 0L
        private set

    /** Times the bass came back after a break. */
    var drops = 0L
        private set

    /** How long the current break lasts, 0 = no break. */
    var breakMs = 0L
        private set

    /** Strength of the last kick, 1 = like the ones before it. */
    var strength = 1f
        private set

    private var now = 0f

    // The kick going on now: its level is only known a moment after its start.
    private var kicking = false
    private var kickAge = 0f
    private var peak = 0f
    private var hardSeen = false

    private val peaks = ArrayDeque<Float>()       // levels of the last kicks
    private val kickTimes = ArrayDeque<Float>()   // when they came, for "is there a beat at all"
    private val soft = ArrayDeque<Pair<Float, Float>>() // much softer ones: a quiet part, or noise in a break

    private var quietMs = 0f
    private var bassBackMs = 0f
    private var pausedMs = 0f
    private var loudness = 0f

    /** A break only counts when a real beat ran before it (decided when the break starts). */
    private var armed = false

    /**
     * One analysed block of [dtMs]. [bass] and [level] = envelopes before auto gain, [hit] = a kick
     * starts in this block, [sensitivity] = the slider (0…1).
     */
    fun update(bass: Float, level: Float, hit: Boolean, silent: Boolean, sensitivity: Float, dtMs: Float) {
        now += dtMs
        // Paused or between two songs (a microphone still hears the room then): forget the song, so
        // the next one does not start with a drop. A short silence right before a drop is normal.
        pausedMs = if (silent || level < loudness * PAUSE_LEVEL) pausedMs + dtMs else 0f
        if (pausedMs > PAUSE_MS || quietMs > MAX_BREAK_MS) {
            forget()
            return
        }

        val typical = median(peaks)
        val known = peaks.size >= MIN_KICKS

        // ---- break and drop
        if (known) {
            val back = bass / typical
            bassBackMs = if (back >= QUIET_BASS) bassBackMs + dtMs else 0f
            when {
                back >= DROP_BASS -> {
                    if (armed && quietMs >= DROP_AFTER_MS) {
                        drops++
                        hardSeen = true // the drop is the big moment, not also a hard kick
                    }
                    endBreak()
                }
                // The bass came in slowly: the break is over without a drop.
                bassBackMs > 250f -> endBreak()
                else -> quietMs += dtMs
            }
            if (quietMs >= BREAK_AFTER_MS && quietMs - dtMs < BREAK_AFTER_MS) {
                armed = kickTimes.count { now - it < BEAT_WINDOW_MS } >= BEAT_KICKS
            }
        }

        // ---- kick strength
        if (hit) {
            if (kicking) record(typical, known)
            kicking = true
            kickAge = 0f
            peak = 0f
            if (quietMs > 0f) hardSeen = false
            strength = 1f
        }
        if (kicking) {
            peak = max(peak, bass)
            if (known) {
                strength = peak / typical
                if (!hardSeen && strength >= hardLimit(typical, sensitivity)) {
                    hardHits++
                    hardSeen = true
                }
            }
            loudness = if (loudness == 0f) level else loudness + 0.02f * (level - loudness)
            kickAge += dtMs
            if (kickAge >= KICK_MS) record(typical, known)
        }
        breakMs = if (armed && quietMs >= BREAK_AFTER_MS) quietMs.toLong() else 0L
    }

    /** From this many times the usual level a kick is hard; uneven kicks need more. */
    private fun hardLimit(typical: Float, sensitivity: Float): Float {
        val spread = median(peaks.map { abs(it - typical) }) / typical
        return 1f + max(0.35f - 0.3f * sensitivity, 3f * spread)
    }

    /** The kick is over: remember its level. */
    private fun record(typical: Float, known: Boolean) {
        kicking = false
        hardSeen = false
        if (known && peak < typical * SOFT_KICK) {
            soft.addLast(now to peak)
            while (now - soft.first().first > SOFT_WINDOW_MS) soft.removeFirst()
            if (soft.size < BEAT_KICKS) return
            // A whole row of soft kicks: a quiet part of the song, so this is the normal level now.
            peaks.clear()
            soft.forEach { peaks.addLast(it.second) }
            soft.clear()
            endBreak()
        } else {
            peaks.addLast(peak)
            if (peaks.size > BEAT_KICKS) peaks.removeFirst()
        }
        kickTimes.addLast(now)
        if (kickTimes.size > BEAT_KICKS * 2) kickTimes.removeFirst()
    }

    private fun endBreak() {
        quietMs = 0f
        bassBackMs = 0f
        armed = false
    }

    private fun forget() {
        endBreak()
        breakMs = 0L
        peaks.clear()
        kickTimes.clear()
        soft.clear()
        kicking = false
        hardSeen = false
        loudness = 0f
        strength = 1f
    }

    /** The lower one of the middle two: with as many hard as soft kicks, the soft ones are "usual". */
    private fun median(v: Collection<Float>): Float = if (v.isEmpty()) 0f else v.sorted()[(v.size - 1) / 2]

    private companion object {
        /** A kick reaches its full level within this time. */
        const val KICK_MS = 70f

        /** Kicks needed before anything can be compared. */
        const val MIN_KICKS = 4

        /** "A beat runs": this many kicks within [BEAT_WINDOW_MS]. */
        const val BEAT_KICKS = 8
        const val BEAT_WINDOW_MS = 10_000f

        /** Part of the usual kick level: below it the bass is gone, from DROP_BASS on it is back. */
        const val QUIET_BASS = 0.4f
        const val DROP_BASS = 0.6f
        const val SOFT_KICK = 0.5f
        const val SOFT_WINDOW_MS = 6_000f

        /** Longer than the gap between two kicks of a slow song. */
        const val BREAK_AFTER_MS = 1_000f
        const val DROP_AFTER_MS = 2_000f
        const val MAX_BREAK_MS = 90_000f

        /** Below this part of the usual loudness for this long = paused. */
        const val PAUSE_LEVEL = 0.06f
        const val PAUSE_MS = 1_500f
    }
}
