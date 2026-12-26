package com.h4control.effects

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The gate for drop-in effects (docs/effects/EFFECT_AUTHORING.md): every effect tile is played on
 * every grid, mode, colour option and speed in virtual time, and must run without errors, light
 * something, stay within 0–100, not send faster than the lamps can take, and stop cleanly. A new
 * effect file that breaks a rule fails the build's tests with the effect's name in the message.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EffectConformanceTest {

    private val grids = listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2, 1 to 4, 2 to 3, 3 to 3)
    private val options = listOf(emptySet(), setOf("multi"), setOf("alt"), setOf("invert"))
    private val speeds = listOf(0f, DEFAULT_SPEED, 1f)

    /** Effect tiles that run in the app (DEMO plays the others; HW flash is the lamps' firmware). */
    private val tiles = Effect.entries.filter { it.builtIn && it != Effect.DEMO && !it.spec.firmware }
    private val dropIns = Effect.entries.filter { it.spec is LightEffect }

    private class Frame(val time: Long, val lamp: Int, val color: Float, val brightness: Float)

    private fun grid(rows: Int, cols: Int) = (0 until rows * cols).map { EffectTarget(it, it / cols, it % cols) }

    /** Plays [e] for [ms] of virtual time and returns the frames, or throws with what went wrong. */
    private fun play(
        e: Effect, rows: Int, cols: Int, mode: EffectMode, opts: Set<String>, speed: Float,
        targets: List<EffectTarget> = grid(rows, cols), ms: Long = 3_000, seed: Int = Lights.FIXED_SEED,
    ): List<Frame> {
        val sched = TestCoroutineScheduler()
        var crash: Throwable? = null
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched) + CoroutineExceptionHandler { _, t -> crash = t })
        val frames = ArrayList<Frame>()
        var sameTime = 0
        val out = object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) {
                sameTime = if (frames.isNotEmpty() && frames.last().time == sched.currentTime) sameTime + 1 else 0
                check(sameTime < 5_000) { "busy loop: thousands of frames without wait()" }
                frames += Frame(sched.currentTime, index, color, brightness)
            }
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) = Unit
            override fun colorOf(index: Int) = listOf(100f, 0f, 50f)[index % 3]
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = 100f
        }
        lastEffectFailure = null
        val engine = EffectsEngine(scope, out) { sched.currentTime }
        engine.randomSeed = { seed }
        engine.mode.value = mode
        engine.speed.value = speed
        engine.multicolor.value = "multi" in opts
        engine.alternate.value = "alt" in opts
        engine.invert.value = "invert" in opts
        engine.start(e, targets, rows, cols)
        sched.advanceTimeBy(ms)
        sched.runCurrent()
        val where = "${e.name} on ${rows}x$cols ${mode.name} ${opts.ifEmpty { setOf("plain") }} speed $speed"
        crash?.let { throw AssertionError("$where crashed: $it", it) }
        lastEffectFailure?.let { throw AssertionError("$where threw: ${it.second}", it.second) }
        assertEquals("$where: running", e, engine.running.value)
        scope.launch { engine.stop(fade = true) }
        sched.advanceTimeBy(2_000)
        sched.runCurrent()
        assertNull("$where: still running after stop", engine.running.value)
        scope.cancel()
        return frames.filter { it.time < ms } // the stop fade-out after it is not the effect
    }

    @Test fun everyEffectRunsOnEveryGridModeOptionAndSpeed() {
        for (e in tiles) for ((r, c) in grids) for (m in EffectMode.entries) for (o in options) for (s in speeds) {
            val where = "${e.name} on ${r}x$c ${m.name} $o speed $s"
            val frames = play(e, r, c, m, o, s)
            assertTrue("$where: never lit a lamp", frames.isNotEmpty())
            frames.forEach {
                assertTrue("$where: colour ${it.color} outside 0..100", it.color in 0f..100f)
                assertTrue("$where: brightness ${it.brightness} outside 0..100", it.brightness in 0f..100f)
            }
        }
    }

    @Test fun effectsRunOnAPartOfTheGrid() {
        val part = grid(3, 3).filter { it.index in setOf(0, 4, 5, 8) }
        for (e in tiles) for (m in EffectMode.entries) {
            val frames = play(e, 3, 3, m, emptySet(), DEFAULT_SPEED, targets = part)
            assertTrue("${e.name}: drove a lamp outside the selection", frames.all { it.lamp in setOf(0, 4, 5, 8) })
        }
    }

    @Test fun dropInsNeverSendFasterThanTheLampsTakeThem() {
        for (e in dropIns) for ((r, c) in grids) for (s in speeds) {
            val frames = play(e, r, c, EffectMode.INDEPENDENT, emptySet(), s)
            frames.groupBy { it.lamp }.forEach { (lamp, fs) ->
                val times = fs.map { it.time }.distinct()
                val gap = times.zipWithNext { a, b -> b - a }.minOrNull() ?: Long.MAX_VALUE
                assertTrue("${e.name} on ${r}x$c speed $s: lamp $lamp got frames $gap ms apart", gap >= Lights.MIN_WAIT_MS)
            }
        }
    }

    @Test fun dropInsDoTheSameOnEveryLampWhenSynced() {
        for (e in dropIns) for ((r, c) in grids.filter { it.first * it.second > 1 }) for (o in options) {
            val frames = play(e, r, c, EffectMode.SYNCHRONIZED, o, DEFAULT_SPEED)
            // Brightness per lamp over time (the colour may differ: each lamp keeps its own).
            val byLamp = frames.groupBy { it.lamp }.mapValues { (_, fs) -> fs.map { it.time to it.brightness } }
            assertEquals("${e.name} on ${r}x$c SYNCHRONIZED $o: not every lamp was lit", r * c, byLamp.size)
            val first = byLamp.values.first()
            byLamp.forEach { (lamp, seq) ->
                assertEquals("${e.name} on ${r}x$c SYNCHRONIZED $o: lamp $lamp does something else than the others", first, seq)
            }
        }
    }

    @Test fun multicolorIsVisibleOnEveryDropIn() {
        // One tile per effect: the Multicolor toggle has to give the other look, so it may never do nothing.
        for (e in dropIns) for ((r, c) in listOf(1 to 1, 1 to 2, 2 to 2)) {
            fun colors(opts: Set<String>) = play(e, r, c, EffectMode.INDEPENDENT, opts, DEFAULT_SPEED, ms = 6_000)
                .filter { it.brightness > 0f }.map { it.lamp to it.color }.toSet()
            assertTrue("${e.name} on ${r}x$c: Multicolor changes nothing", colors(setOf("multi")) != colors(emptySet()))
        }
    }

    @Test fun tilesHaveUsableNames() {
        val titles = tiles.map { it.title(8) }
        assertEquals("two effects with the same title: $titles", titles.size, titles.toSet().size)
        for (e in Effect.entries.filter { it.builtIn }) {
            val t = e.title(8)
            val caps = e.spec.title.replace("#x", "") // "#x STROBE" -> "3x STROBE" is the one allowed lower case
            assertTrue("${e.name}: title must be UPPER CASE", caps == caps.uppercase() && t.isNotBlank())
            assertTrue("${e.name}: title '$t' longer than 14 characters", t.length <= 14)
            assertTrue("${e.name}: subtitle '${e.subtitle(8)}' longer than 26 characters", e.subtitle(8).length in 1..26)
        }
        for (e in dropIns) {
            assertTrue("${e.name}: order ${e.spec.order} must be 1..899 (DEMO is 900)", e.spec.order in 1..899)
        }
    }

    @Test fun everyTileHasItsOwnIcon() {
        val icons = Effect.entries.map { it.name to it.spec.glyph } + MusicMode.entries.map { "music ${it.name}" to it.glyph }
        val shared = icons.groupBy({ it.second }, { it.first }).filterValues { it.size > 1 }
        assertTrue("same icon, pick a free one (EFFECT_AUTHORING.md, chapter 8): $shared", shared.isEmpty())
    }

    @Test fun theEffectListFollowsOrder() {
        val orders = Effect.entries.map { it.spec.order }
        assertEquals("generated Effect list is not sorted by order", orders.sorted(), orders)
    }

    @Test fun randomFlashIsNotLeftRightLeftRight() {
        // On two lamps: the same lamp can come twice, pauses differ, and there are double and triple strobes.
        val frames = play(Effect.RANDOM_FLASH, 1, 2, EffectMode.INDEPENDENT, emptySet(), DEFAULT_SPEED, ms = 20_000)
        val lit = HashSet<Int>()
        val flashes = ArrayList<Triple<Long, Long, Set<Int>>>() // on, off, lamps
        var since = 0L
        var shown = emptySet<Int>()
        for ((time, fs) in frames.groupBy { it.time }.toSortedMap()) {
            fs.forEach { if (it.brightness > 0f) lit += it.lamp else lit -= it.lamp }
            if (lit == shown) continue
            if (shown.isNotEmpty()) flashes += Triple(since, time, shown)
            since = time
            shown = lit.toSet()
        }
        val pauses = flashes.zipWithNext { a, b -> b.first - a.second }
        assertTrue("only a few different pauses: $pauses", pauses.toSet().size > 10)
        // Flashes at most 70 ms apart are one strobe.
        val groups = ArrayList<MutableList<Set<Int>>>()
        flashes.forEachIndexed { i, f -> if (i > 0 && pauses[i - 1] <= 70) groups.last() += f.third else groups += mutableListOf(f.third) }
        for (n in 1..3) assertTrue("no strobe of $n: $groups", groups.any { it.size == n && it.toSet().size == 1 })
        val turns = groups.map { it.first() }.zipWithNext()
        assertTrue("never the same lamp twice", turns.any { (a, b) -> a == b })
        assertTrue("never another lamp", turns.any { (a, b) -> a != b })
        assertTrue("left and right both flash", flashes.map { it.third }.containsAll(listOf(setOf(0), setOf(1))))
    }

    /** The winners (lamp lit at 100 %) and the number of hops of each spin of ROULETTE. */
    private fun spins(rows: Int, cols: Int, seed: Int): List<Pair<Int, Int>> {
        val spins = ArrayList<Pair<Int, Int>>()
        var hops = 0
        play(Effect.ROULETTE_GREEN_ZERO, rows, cols, EffectMode.INDEPENDENT, setOf("multi"), DEFAULT_SPEED, ms = 120_000, seed = seed)
            .filter { it.brightness > 0f }
            .forEach { f ->
                if (f.brightness < 100f) hops++ else { spins += f.lamp to hops; hops = 0 }
                assertEquals("white ball, yellow winner", if (f.brightness < 100f) 100f else 0f, f.color)
            }
        return spins
    }

    @Test fun rouletteLandsOnARandomLamp() {
        for ((r, c) in grids.filter { it.first * it.second > 1 }) {
            val spins = spins(r, c, seed = 1)
            val winners = spins.map { it.first }
            assertEquals("${r}x$c: a lamp never wins: $winners", r * c, winners.toSet().size)
            assertTrue("${r}x$c: spins are all as long: $spins", spins.map { it.second }.toSet().size > 4)
            assertTrue("${r}x$c: three times the same winner: $winners", winners.windowed(3).none { it.toSet().size == 1 })
            assertTrue("${r}x$c: the next start plays the same", spins != spins(r, c, seed = 2))
        }
    }

    @Test fun everyStartInTheAppGetsOtherRandomNumbers() {
        val engine = EffectsEngine(CoroutineScope(SupervisorJob()), object : EffectOutput {
            override fun frame(index: Int, color: Float, brightness: Float) = Unit
            override suspend fun hwFlash(indices: List<Int>, on: Boolean) = Unit
            override fun colorOf(index: Int) = 50f
            override fun brightnessOf(index: Int) = 100f
            override fun restBrightnessOf(index: Int) = 100f
        })
        assertTrue(List(5) { engine.randomSeed() }.toSet().size > 1)
    }

    @Test fun lookAlikesAreFoundByPlayingTheEffect() {
        // CHASE on 1x2 is "left, right, left …" just like WIG-WAG; on 2x2 it is its own thing.
        assertEquals(Effect.WIG_WAG, duplicateEffectOf(Effect.CHASE, 1, 2, EffectMode.INDEPENDENT))
        assertNull(duplicateEffectOf(Effect.CHASE, 2, 2, EffectMode.INDEPENDENT))
        // Random never repeats, so it is never greyed out.
        for ((r, c) in grids) for (m in EffectMode.entries) {
            assertNull(duplicateEffectOf(Effect.RANDOM_FLASH, r, c, m))
            dropIns.forEach { it.spec.pattern(GridCells(r, c, m == EffectMode.SYNCHRONIZED)) } // never throws
        }
    }
}
