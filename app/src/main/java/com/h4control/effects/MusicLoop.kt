package com.h4control.effects

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

internal suspend fun EffectsEngine.runMusic(t: List<EffectTarget>, rows: Int, cols: Int) {
    val feed = musicFeed ?: awaitCancellation()
    // Physical left / right, like custom effects.
    fun sideOf(x: EffectTarget): Int = physicalSide(x.row, x.col, rows, cols)
    val left = t.filter { sideOf(it) == 0 }
    val right = t.filter { sideOf(it) == 1 }.ifEmpty { left }
    val meterOrder = t.sortedWith(compareBy({ it.col }, { it.row }))

    val env = HashMap<Int, Float>()       // flash level 0…1 per lamp
    val tau = HashMap<Int, Float>()       // its decay time in ms
    val hitColor = HashMap<Int, Float>()  // colour of the current flash
    val sent = HashMap<Int, Pair<Float, Float>>()
    val flipM = HashMap<Int, Boolean>()
    var bounce = 0
    val first = feed()
    var lastBass = first.bassHits
    var lastHat = first.hatHits
    var mode = musicMode.value
    var prev = clock()

    fun colourFor(x: EffectTarget, fixed: Float? = null): Float = when {
        fixed != null -> fixed
        musicMulticolor.value -> {
            val f = !(flipM[x.index] ?: true); flipM[x.index] = f
            if (f) YELLOW else WHITE
        }
        musicAlternate.value -> if (round % 2 == 0) YELLOW else WHITE
        else -> x.color
    }
    fun hit(list: List<EffectTarget>, strength: Float, decayMs: Float, fixed: Float? = null) = list.forEach {
        env[it.index] = strength
        tau[it.index] = decayMs
        hitColor[it.index] = colourFor(it, fixed)
    }
    // Steady colour for the continuous modes: swaps on the kick with MULTICOLOR / ALTERNATE.
    val steady = HashMap<Int, Float>()
    fun put(x: EffectTarget, color: Float, level: Float) {
        val l = if (level < 3f) 0f else level.coerceAtMost(100f)
        val p = sent[x.index]
        if (p != null && abs(p.first - color) < 0.5f && abs(p.second - l) < 2f &&
            !(l == 0f && p.second != 0f)
        ) return
        sent[x.index] = color to l
        emit(x, color, l, allowMulti = false)
    }

    t.forEach { put(it, it.color, 0f) }
    while (true) {
        val f = feed()
        val now = clock()
        val dt = (now - prev).coerceIn(1, 200).toFloat()
        prev = now
        if (musicMode.value != mode) {
            mode = musicMode.value
            env.clear(); steady.clear()
            _runningTitle.value = musicTitle()
        }
        val bassHit = f.bassHits != lastBass
        val hatHit = f.hatHits != lastHat
        lastBass = f.bassHits
        lastHat = f.hatHits
        if (bassHit) nextRound()

        when (mode) {
            // Hit length slider: scales every bass flash (the defaults were 170 / 220 / 200 ms).
            MusicMode.BASS_FLASH -> if (bassHit) hit(t, 1f, musicHitMs.value * 0.95f)
            MusicMode.BOUNCE -> if (bassHit) {
                hit(if (bounce % 2 == 0) left else right, 1f, musicHitMs.value * 1.2f)
                bounce++
            }
            // Its Multicolor (on when the mode is picked) = kick yellow, hi-hat white; without it
            // both follow Alternate or the lamp's own colour.
            MusicMode.BASS_HATS -> {
                val two = musicMulticolor.value
                if (bassHit) hit(t, 1f, musicHitMs.value * 1.1f, if (two) YELLOW else null)
                else if (hatHit) t.filter { (env[it.index] ?: 0f) < 0.35f }.let { hit(it, 0.8f, 60f, if (two) WHITE else null) }
            }
            else -> if (bassHit && (musicMulticolor.value || musicAlternate.value)) t.forEach { steady[it.index] = colourFor(it) }
        }

        // Multicolor and Alternate both off: forget the last beat's colour, so every lamp shows its
        // own (main screen) colour at once, also when that changes while the music plays.
        if (!musicMulticolor.value && !musicAlternate.value) { hitColor.clear(); steady.clear() }

        // Decay the flashes.
        env.keys.toList().forEach { k ->
            env[k] = env.getValue(k) * exp(-dt / (tau[k] ?: 150f))
        }

        when (mode) {
            MusicMode.BASS_FLASH, MusicMode.BOUNCE, MusicMode.BASS_HATS -> t.forEach {
                put(it, hitColor[it.index] ?: it.color, (env[it.index] ?: 0f) * 100f)
            }
            MusicMode.BASS_PULSE -> {
                val lvl = (f.bass.coerceIn(0f, 1f)).pow(1.4f) * 100f
                t.forEach { put(it, steady[it.index] ?: it.color, lvl) }
            }
            MusicMode.SPLIT -> {
                val bl = f.bass.coerceIn(0f, 1f).pow(1.3f) * 100f
                val hl = f.hats.coerceIn(0f, 1f).pow(1.3f) * 100f
                val sameLamp = left == right
                t.forEach {
                    val isLeft = sideOf(it) == 0
                    val lvl = if (sameLamp) maxOf(bl, hl) else if (isLeft) bl else hl
                    val c = steady[it.index] ?: if (musicMulticolor.value) (if (isLeft) YELLOW else WHITE) else it.color
                    put(it, c, lvl)
                }
            }
            MusicMode.METER -> {
                val n = meterOrder.size
                val v = f.level.coerceIn(0f, 1f) * n
                meterOrder.forEachIndexed { i, x -> put(x, steady[x.index] ?: x.color, (v - i).coerceIn(0f, 1f) * 100f) }
            }
        }
        delay(25)
    }
}
