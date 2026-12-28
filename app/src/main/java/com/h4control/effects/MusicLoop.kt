package com.h4control.effects

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.random.Random
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/** One flash of a burst (Double hit, the strobe of Drop): on for [BURST_ON_MS], then dark. */
private const val BURST_MS = 100L
private const val BURST_ON_MS = 50L

/** Drop: flashes when the bass comes back (0.8 s), light level while the beat runs / deep in a break. */
private const val DROP_FLASHES = 8
private const val DROP_REST = 0.5f
private const val DROP_BREAK = 0.06f
private const val DROP_DIM_MS = 5_000f

/** Double hit: from this kick strength on it is three flashes instead of two. */
private const val TRIPLE_KICK = 1.5f

private const val GLOW_REST = 0.3f

/** Auto mix: another effect after this many kicks (8 bars of four). */
internal const val MIX_KICKS = 32

/** What Auto mix can choose from; on one lamp the ones that need more lamps are all the same flash. */
internal fun mixModes(lamps: Int): List<MusicMode> = MusicMode.entries - MusicMode.AUTO_MIX -
    if (lamps > 1) emptySet() else setOf(MusicMode.BEAT_CHASE, MusicMode.BEAT_ROULETTE, MusicMode.SPLIT)

internal suspend fun EffectsEngine.runMusic(t: List<EffectTarget>, rows: Int, cols: Int) {
    val feed = musicFeed ?: awaitCancellation()
    val random = Random(randomSeed())
    // Physical left / right, like custom effects.
    fun sideOf(x: EffectTarget): Int = physicalSide(x.row, x.col, rows, cols)
    val left = t.filter { sideOf(it) == 0 }
    val right = t.filter { sideOf(it) == 1 }.ifEmpty { left }
    val meterOrder = t.sortedWith(compareBy({ it.col }, { it.row }))
    val path = sweepOrder(t, rows, cols)
    // Hat sparkle: when only one side of the car is selected, its lamps share the two parts.
    val bassSide = (if (left.isEmpty() || left == right) path.take((path.size + 1) / 2) else left).map { it.index }.toSet()

    val env = HashMap<Int, Float>()       // flash level 0…1 per lamp
    val tau = HashMap<Int, Float>()       // its decay time in ms
    val hitColor = HashMap<Int, Float>()  // colour of the current flash
    val sent = HashMap<Int, Pair<Float, Float>>()
    val flipM = HashMap<Int, Boolean>()
    val first = feed()
    var lastBass = first.bassHits
    var lastHat = first.hatHits
    var lastHard = first.hardHits
    var lastDrop = first.drops
    var chosen = musicMode.value
    var mode = chosen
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
    fun put(x: EffectTarget, color: Float, level: Float, invertible: Boolean = true) {
        val l = if (level < DARK_LEVEL) 0f else level.coerceAtMost(100f)
        val p = sent[x.index]
        if (p != null && abs(p.first - color) < 0.5f && abs(p.second - l) < 2f &&
            !(l == 0f && p.second != 0f)
        ) return
        sent[x.index] = color to l
        emit(x, color, l, allowMulti = false, invertible = invertible)
    }

    // ---- state of single modes
    var step = 0                    // Beat chase: the lamp whose turn it is
    var ball: EffectTarget? = null  // Beat roulette: the lamp of the last kick
    var burstAt = -1L               // Double hit, Drop: start of a row of fast flashes, -1 = none
    var burstSize = 0
    var burstFlash = 0
    var dim = 0f                    // Drop: 0 = the beat runs … 1 = deep in a break
    var bassHold = 0f               // Hat sparkle: bass that stays on between two kicks
    var treble = 0f                 // Color fade: smoothed hi-hat level and its recent range
    var trebleLow = 0f
    var trebleHigh = 0f
    var fade = 0f                   // … and where that puts the light, 0 … 1

    // ---- Auto mix: every effect once in a random order, then again in another order
    var kicks = 0
    val bag = ArrayDeque<MusicMode>()
    fun nextOfMix() {
        if (bag.isEmpty()) {
            bag += mixModes(t.size).shuffled(random)
            if (bag.first() == mode) bag += bag.removeFirst()
        }
        mode = bag.removeFirst()
        kicks = 0
        showMusicMode(mode, auto = true)
    }
    fun forget() {
        forgetDark()
        env.clear(); steady.clear()
        burstAt = -1L
        dim = 0f
        bassHold = 0f
    }

    if (chosen == MusicMode.AUTO_MIX) nextOfMix()
    // The modes that are always lit must not start with a dark blink.
    if (mode != MusicMode.GLOW && mode != MusicMode.DROP && mode != MusicMode.COLOR_FADE) t.forEach { put(it, it.color, 0f) }
    var glow = musicBackground.value to musicBackgroundLevel.value
    while (true) {
        val f = feed()
        val now = clock()
        val dt = (now - prev).coerceIn(1, 200).toFloat()
        prev = now
        val bassHit = f.bassHits != lastBass
        val hatHit = f.hatHits != lastHat
        val hardHit = f.hardHits != lastHard
        val drop = f.drops != lastDrop
        lastBass = f.bassHits
        lastHat = f.hatHits
        lastHard = f.hardHits
        lastDrop = f.drops
        if (musicMode.value != chosen) {
            chosen = musicMode.value
            forget()
            if (chosen == MusicMode.AUTO_MIX) nextOfMix() else {
                mode = chosen
                showMusicMode(mode, auto = false)
            }
        } else if (chosen == MusicMode.AUTO_MIX && bassHit && ++kicks > MIX_KICKS) {
            forget()
            nextOfMix()
            kicks = 1 // this kick is the first one of the new effect
        }
        // Background switched or its slider moved: send lamps that stay dark again too.
        val glowNow = musicBackground.value to musicBackgroundLevel.value
        if (glowNow != glow) { glow = glowNow; sent.clear() }
        if (bassHit) nextRound()
        val hitMs = musicHitMs.value
        val two = musicMulticolor.value

        fun burst(flashes: Int, firstIsOn: Boolean) {
            burstAt = now
            burstSize = flashes
            burstFlash = if (firstIsOn) 0 else -1
        }

        when (mode) {
            // Hit length slider: scales every bass flash (the defaults were 170 / 220 / 200 ms).
            MusicMode.BASS_FLASH -> if (bassHit) hit(t, 1f, hitMs * 0.95f)
            MusicMode.GLOW -> if (bassHit) hit(t, 1f, hitMs * 1.4f)
            // On two lamps left, right, left …
            MusicMode.BEAT_CHASE -> if (bassHit) {
                hit(listOf(path[step % path.size]), 1f, hitMs * 1.2f)
                step++
            }
            MusicMode.BEAT_ROULETTE -> {
                if (bassHit) {
                    // Two lamps may repeat (else it is just left, right); with more it always moves.
                    val lamp = (if (t.size > 2) t.filter { it != ball } else t).random(random)
                    ball = lamp
                    hit(listOf(lamp), 1f, hitMs * 1.2f)
                }
                // Known a moment after the kick itself: the other lamps join in.
                if (hardHit) {
                    ball?.let { env[it.index] = 1f }
                    hit(t.filter { it != ball }, 1f, hitMs * 1.2f)
                }
            }
            MusicMode.DOUBLE_HIT -> {
                if (bassHit) {
                    burstAt = -1L
                    hit(t, 1f, hitMs * 0.95f)
                }
                if (hardHit) burst(2, firstIsOn = true)
                // Its full strength is only known while the first flash is on.
                if (burstAt >= 0 && burstFlash == 0 && f.kick >= TRIPLE_KICK) burstSize = 3
            }
            MusicMode.DROP -> {
                if (drop) burst(DROP_FLASHES, firstIsOn = false)
                else if (bassHit && burstAt < 0 && f.breakMs == 0L) hit(t, 1f, hitMs)
            }
            // Its Multicolor (on when the mode is picked) = kick yellow, hi-hat white; without it
            // both follow Alternate or the lamp's own colour.
            MusicMode.BASS_HATS -> {
                if (bassHit) hit(t, 1f, hitMs * 1.1f, if (two) YELLOW else null)
                else if (hatHit) t.filter { (env[it.index] ?: 0f) < 0.35f }.let { hit(it, 0.8f, 60f, if (two) WHITE else null) }
            }
            MusicMode.HAT_SPARKLE -> {
                if (bassHit) {
                    bassHold = 1f
                    if (musicAlternate.value) t.forEach { steady[it.index] = colourFor(it) }
                }
                if (hatHit) t.filter { it.index !in bassSide || t.size == 1 }.forEach {
                    env[it.index] = 1.6f // full on for one step, gone within 0.2 s
                    tau[it.index] = 50f
                }
            }
            MusicMode.COLOR_FADE -> if (bassHit && musicAlternate.value) t.forEach { steady[it.index] = colourFor(it) }
            else -> if (bassHit && (two || musicAlternate.value)) t.forEach { steady[it.index] = colourFor(it) }
        }

        // Multicolor and Alternate both off: forget the last beat's colour, so every lamp shows its
        // own (main screen) colour at once, also when that changes while the music plays.
        if (!musicMulticolor.value && !musicAlternate.value) { hitColor.clear(); steady.clear() }

        // Decay the flashes.
        env.keys.toList().forEach { k ->
            env[k] = env.getValue(k) * exp(-dt / (tau[k] ?: 150f))
        }

        // A burst takes over all lamps: hard on / off, and its last flash dies away like any other.
        var gate: Float? = null
        if (burstAt >= 0) {
            val n = ((now - burstAt) / BURST_MS).toInt().coerceAtMost(burstSize - 1)
            if (n != burstFlash) {
                burstFlash = n
                hit(t, 1f, hitMs)
            }
            if (n == burstSize - 1) burstAt = -1L
            else gate = if ((now - burstAt) % BURST_MS < BURST_ON_MS) 1f else 0f
        }
        fun flash(x: EffectTarget) = gate ?: env[x.index] ?: 0f
        fun flashColor(x: EffectTarget) = hitColor[x.index] ?: x.color

        when (mode) {
            MusicMode.BASS_FLASH, MusicMode.BEAT_CHASE, MusicMode.BEAT_ROULETTE, MusicMode.BASS_HATS,
            MusicMode.DOUBLE_HIT -> t.forEach { put(it, flashColor(it), flash(it) * 100f) }
            // Never dark. Invert: bright, and every kick pulls it down to the soft light.
            MusicMode.GLOW -> t.forEach {
                val up = if (musicInvert.value) 1f - flash(it) else flash(it)
                put(it, flashColor(it), (GLOW_REST + (1f - GLOW_REST) * up) * 100f, invertible = false)
            }
            MusicMode.DROP -> {
                val target = (f.breakMs / DROP_DIM_MS).coerceIn(0f, 1f)
                dim += (target - dim) * (1f - exp(-dt / 400f))
                if (burstAt >= 0) dim = 0f
                val rest = DROP_REST + (DROP_BREAK - DROP_REST) * dim
                t.forEach { put(it, flashColor(it), (gate ?: (rest + (1f - rest) * flash(it))) * 100f) }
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
            MusicMode.HAT_SPARKLE -> {
                bassHold = maxOf(bassHold * exp(-dt / (hitMs * 4f)), f.bass.coerceIn(0f, 1f))
                t.forEach {
                    val bass = bassHold * if (t.size == 1) 0.5f else 1f // one lamp: the ticks stand out on top
                    val tick = env[it.index] ?: 0f
                    val onBass = it.index in bassSide && tick <= bass
                    val c = if (two) (if (onBass) YELLOW else WHITE) else steady[it.index] ?: it.color
                    put(it, c, (if (onBass) bass else tick) * 100f)
                }
            }
            MusicMode.METER -> {
                val n = meterOrder.size
                val v = f.level.coerceIn(0f, 1f) * n
                meterOrder.forEachIndexed { i, x -> put(x, steady[x.index] ?: x.color, (v - i).coerceIn(0f, 1f) * 100f) }
            }
            // Calm: always lit. Its Multicolor slides from yellow to white with the treble; without it
            // the lamp keeps its colour and gets brighter instead. Invert turns the direction round.
            MusicMode.COLOR_FADE -> {
                val hats = f.hats.coerceIn(0f, 1f)
                treble += (hats - treble) * (1f - exp(-dt / 350f))
                // Every song has its own amount of treble: use the range of the last ~10 s.
                val drift = 1f - exp(-dt / 10_000f)
                trebleLow = minOf(treble, trebleLow + (treble - trebleLow) * drift)
                trebleHigh = maxOf(treble, trebleHigh + (treble - trebleHigh) * drift)
                val range = maxOf(trebleHigh - trebleLow, 0.12f)
                fade += (((treble - trebleLow) / range).coerceIn(0f, 1f) - fade) * (1f - exp(-dt / 250f))
                val x = if (musicInvert.value) 1f - fade else fade
                t.forEach {
                    if (two) put(it, YELLOW + (WHITE - YELLOW) * x, 100f, invertible = false)
                    else put(it, steady[it.index] ?: it.color, 40f + 60f * x, invertible = false)
                }
            }
            MusicMode.AUTO_MIX -> Unit // never played itself: [mode] is the effect it picked
        }
        delay(25)
    }
}
