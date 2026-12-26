package com.h4control.effects

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import kotlin.random.Random
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/** The last drop-in effect that threw (title, error): the conformance test reads it. */
internal var lastEffectFailure: Pair<String, Throwable>? = null

/** One lamp of the grid: [index] = row * cols + col. */
typealias Lamp = EffectTarget

/**
 * The drop-in effect API (docs/effects/EFFECT_AUTHORING.md). An effect is one file in
 * effects/builtin/ with `internal object MyEffect : LightEffect(...)` and a [play] that only uses
 * [Lights]: no engine, no lamp protocol. The build finds the file by itself (generated [Effect]);
 * tiles, DEMO, colour toggles + locks, speed, flash count, grids and the duplicate check all work
 * without touching any other code.
 *
 * The look-alike check ([pattern]) is worked out by playing the effect on a simulated grid, so an
 * effect never has to describe itself twice.
 *
 * Pure Kotlin (no java.*, no Android), so it also compiles for the web effect tester.
 */
abstract class LightEffect(
    title: String,
    subtitle: String,
    glyph: Glyph,
    flags: ColorFlags = ColorFlags(),
    order: Int = DEFAULT_ORDER,
    demoMs: Long? = 5_000L,
    blendInMs: Long = 0L,
    usesFlashCount: Boolean = false,
    /** false: Invert leaves this effect alone (for effects that keep every lamp lit). */
    val invertible: Boolean = true,
) : EffectSpec(
    title = title, subtitle = subtitle, glyph = glyph, flags = flags, tile = true, demoMs = demoMs,
    blendInMs = blendInMs, usesFlashCount = usesFlashCount, firmware = false, order = order,
) {
    /** The animation. Loop forever (see [Lights.forever]); it is cancelled when the effect stops. */
    abstract suspend fun Lights.play()

    final override suspend fun EffectsEngine.play(r: EffectRun) {
        val lights = EngineLights(this, r, this@LightEffect)
        try {
            lights.play()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // A broken effect must never take the app down: show the lamps' own light and hold.
            lastEffectFailure = title to e
            r.t.forEach { emit(it, it.color, 100f, allowMulti = false, invertible = false) }
            println("BeamCtl effect $title failed: $e")
        }
        awaitCancellation() // play() returned: the lamps keep their last light until stopped
    }

    private val patterns = HashMap<Triple<Int, Int, Boolean>, List<Set<Int>>?>()

    /** Played on a simulated grid at a fixed speed: see [samplePattern]. */
    override fun pattern(g: GridCells): List<Set<Int>>? =
        patterns.getOrPut(Triple(g.rows, g.cols, g.sync)) { samplePattern(this, g) }
}

/**
 * What an effect sees: its lamps, the grid, the timing and the user's options, and the calls that
 * light the lamps. Every level is 0–100 % of the lamp's own brightness; every colour 0 (yellow,
 * 3000 K) … 100 (white, 6000 K).
 */
abstract class Lights internal constructor(
    /** The real lamps (the user's selection) and grid. */
    internal val realLamps: List<Lamp>,
    realRows: Int,
    realCols: Int,
    /**
     * Synchronized mode: every lamp must do exactly the same. The effect then sees ONE lamp on a
     * 1x1 grid, and everything it does to that lamp is copied to every real lamp (each in its own
     * colour). So every effect is in sync without doing anything for it.
     */
    val synced: Boolean,
    seed: Int = FIXED_SEED,
) {
    /** The lamps this effect drives (the user's selection: maybe not the whole grid; one lamp when [synced]). */
    val lamps: List<Lamp> = if (synced) listOf(Lamp(realLamps.first().index, 0, 0)) else realLamps

    /** Grid size (lamps may leave gaps in it); 1x1 when [synced]. */
    val rows: Int = if (synced) 1 else realRows
    val cols: Int = if (synced) 1 else realCols

    /** The real lamps that [lamp] stands for (all of them when [synced]). */
    internal fun real(lamp: Lamp): List<Lamp> = if (synced) realLamps else listOf(lamp)

    /** Left half (by column; a 1-column grid splits top / bottom; a single lamp is left). */
    val left: List<Lamp> = lamps.filter { side(it) == 0 }

    /** Right half (empty with a single lamp). */
    val right: List<Lamp> = lamps.filter { side(it) == 1 }

    /** 0 = left, 1 = right. */
    fun side(lamp: Lamp): Int = physicalSide(lamp.row, lamp.col, rows, cols)

    /** The lamps of row [r] / column [c] (may be empty). */
    fun row(r: Int): List<Lamp> = lamps.filter { it.row == r }
    fun column(c: Int): List<Lamp> = lamps.filter { it.col == c }

    /** Every lamp once in a snake path from left to right (down the 1st column, up the 2nd …). */
    val path: List<Lamp> = sweepOrder(lamps, rows, cols)

    /** Lamps grouped by distance from the vertical centre line, innermost first. */
    val rings: List<List<Lamp>> = centerOutRings(lamps, cols, false)

    /** Phase offset 0 … 2π of [lamp] along [path], for waves. */
    fun waveOffset(lamp: Lamp): Double = offsets[lamp.index] ?: 0.0
    private val offsets = waveOffsetsOf(lamps, rows, cols, false)

    // ------------------------------------------------------------ timing and options (read live)

    /** Half an on/off cycle at the current speed, in ms (≈ 750 slow … 40 fast). The basic beat. */
    abstract val half: Long

    /** One strobe flash (on time) at the current speed, in ms (30 … 400). */
    abstract val flash: Long

    /** "Flashes per burst" from the Effects tab (1 … 8); only for effects with usesFlashCount. */
    abstract val flashCount: Int

    /** The Multicolor / Alternate toggles. [on] already applies them; read them only to pick colours yourself. */
    abstract val multicolor: Boolean
    abstract val alternate: Boolean

    /** Round counter: [forever] adds 1 after each pass. Alternate colours by it (yellow on even rounds). */
    abstract val round: Int
    abstract fun nextRound()

    /** Milliseconds since the effect started. */
    abstract val now: Long

    /** Random numbers for this run: different on every start in the app, repeatable in tests ([EffectsEngine.randomSeed]). */
    val random: Random = Random(seed)

    /** The lamp's own colour (its colour-temperature setting), 0 yellow … 100 white. */
    abstract fun colorOf(lamp: Lamp): Float

    // ------------------------------------------------------------ light

    /**
     * Light [lamps] at [level] % in their own colour. Multicolor (white / yellow on each new flash),
     * Alternate (colour per round) and Invert are applied for you.
     */
    fun on(lamps: Collection<Lamp>, level: Float = 100f) = lamps.forEach { set(it, null, level) }
    fun on(lamp: Lamp, level: Float = 100f) = set(lamp, null, level)

    /** Lamps dark (with Invert on: fully lit). */
    fun off(lamps: Collection<Lamp>) = lamps.forEach { set(it, null, 0f) }
    fun off(lamp: Lamp) = set(lamp, null, 0f)

    /** Every lamp of this effect dark. */
    fun allOff() = off(lamps)

    /**
     * Light [lamp] in exactly [color] (0 yellow … 100 white) at [level] %. Multicolor / Alternate
     * are NOT applied (you chose the colour); Invert still is.
     */
    fun paint(lamp: Lamp, color: Float, level: Float = 100f) = set(lamp, color.coerceIn(0f, 100f), level)
    fun paint(lamps: Collection<Lamp>, color: Float, level: Float = 100f) = lamps.forEach { paint(it, color, level) }

    /** Hold what the lamps show for [ms] (at least [MIN_WAIT_MS]). The only way time passes. */
    suspend fun wait(ms: Long) = pause(ms.coerceAtLeast(MIN_WAIT_MS))

    /** Run [pass] again and again, adding 1 to [round] after each pass. */
    suspend fun forever(pass: suspend () -> Unit): Nothing {
        while (true) {
            pass()
            nextRound()
        }
    }

    internal abstract fun set(lamp: Lamp, color: Float?, level: Float)
    internal abstract suspend fun pause(ms: Long)

    companion object {
        /** Shortest wait: the lamps cannot take frames faster than this. */
        const val MIN_WAIT_MS = 30L

        /** Seed for simulated runs, which must play the same every time. */
        const val FIXED_SEED = 42
    }
}

/** [Lights] on the real engine. */
private class EngineLights(private val e: EffectsEngine, r: EffectRun, private val fx: LightEffect) :
    Lights(r.t, r.rows, r.cols, r.sync, e.randomSeed()) {
    private val start = e.clock()
    private val run = r
    override val half get() = run.half()
    override val flash get() = e.strobeFlashMs()
    override val flashCount get() = e.flashCount.value
    override val multicolor get() = e.multicolor.value
    override val alternate get() = e.alternate.value
    override val round get() = e.round
    override fun nextRound() = e.nextRound()
    override val now get() = e.clock() - start
    override fun colorOf(lamp: Lamp) = with(e) { lamp.color }
    override fun set(lamp: Lamp, color: Float?, level: Float) = with(e) {
        real(lamp).forEach {
            emit(it, color ?: it.color, level.coerceIn(0f, 100f), allowMulti = color == null, invertible = fx.invertible)
        }
    }
    override suspend fun pause(ms: Long) = delay(ms)
}

/**
 * The effect's on/off cycle on grid [g], for the look-alike check: the effect plays on a
 * simulated grid at a fixed speed (half = 100 ms, options off) and the lit-lamp set is read per
 * half-step. Only effects that switch lamps fully on / off exactly on half-step boundaries and
 * repeat within 24 steps get a pattern; anything else (fades, strobes, random) returns null and is
 * never greyed out.
 */
internal fun samplePattern(fx: LightEffect, g: GridCells): List<Set<Int>>? {
    val stepMs = 100L
    val steps = 64
    val warm = 16
    val sim = SimLights(g, stepMs)
    // Segments (from, to, lit set) in simulated time.
    val segs = ArrayList<Triple<Long, Long, Set<Int>>>()
    var next: Continuation<Unit>? = null
    var failed = false
    sim.onPause = { ms, c ->
        segs += Triple(sim.time, sim.time + ms, sim.lit())
        sim.time += ms
        next = c
    }
    val body: suspend () -> Unit = { with(fx) { sim.play() } }
    body.startCoroutine(Continuation(EmptyCoroutineContext) { res -> if (res.isFailure) failed = true })
    while (!failed && !sim.unclear && sim.time < steps * stepMs) {
        val c = next ?: break
        next = null
        c.resumeWith(Result.success(Unit))
    }
    if (failed || sim.unclear || sim.time < steps * stepMs) return null
    val seq = (0 until steps).map { k ->
        val from = k * stepMs
        val to = from + stepMs
        val sets = segs.filter { it.first < to && it.second > from }.map { it.third }.distinct()
        if (sets.size != 1) return null
        sets[0]
    }
    if (seq.drop(warm).all { it.isEmpty() }) return null
    val p = (1..24).firstOrNull { p -> (warm until steps - p).all { seq[it] == seq[it + p] } } ?: return null
    return seq.subList(warm, warm + p)
}

/** [Lights] on a simulated grid, for [samplePattern]. */
private class SimLights(g: GridCells, private val step: Long) : Lights(g.targets(), g.rows, g.cols, g.sync) {
    var time = 0L
    var onPause: (Long, Continuation<Unit>) -> Unit = { _, _ -> }
    /** A level other than 0 / 100: no clear on/off pattern. */
    var unclear = false
    private val level = HashMap<Int, Float>()
    private var setsSincePause = 0
    private var rnd = 0

    fun lit(): Set<Int> = level.filterValues { it > 0f }.keys.toSet()

    override val half get() = step
    override val flash get() = (step * 2 / 4).coerceIn(30, 400)
    override val flashCount get() = 3
    override val multicolor get() = false
    override val alternate get() = false
    override val round get() = rnd
    override fun nextRound() { rnd++ }
    override val now get() = time
    override fun colorOf(lamp: Lamp) = 50f
    override fun set(lamp: Lamp, color: Float?, level: Float) {
        check(++setsSincePause <= 10_000) { "busy loop: lights set without wait()" }
        val l = level.coerceIn(0f, 100f)
        if (l != 0f && l != 100f) unclear = true
        real(lamp).forEach { this.level[it.index] = l }
    }
    override suspend fun pause(ms: Long) {
        setsSincePause = 0
        if (unclear) return awaitForever()
        suspendCoroutine { c -> onPause(ms, c) }
    }

    private suspend fun awaitForever(): Nothing = suspendCoroutine { }
}
