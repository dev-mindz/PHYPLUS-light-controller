package com.h4control.effects

import com.h4control.audio.MusicFrame
import com.h4control.ble.KingtoProtocol
import com.h4control.ble.Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Safety net for refactoring: plays every effect, mode, grid and option in virtual time and
 * records every frame the lamps get (time, lamp, colour, brightness and the BLE bytes for
 * PHYPLUS normal, PHYPLUS MAX and Kingto). The fingerprint of each recording must stay exactly
 * the same as the last approved recording (src/test/resources/frames/golden.txt; first made on
 * main 0.21, re-recorded 2026-12-16 for the new effects and Bass + hats following Multicolor, and
 * 2026-12-22 for Sweep with Synced, Cruise strobe's flash count (both also in the DEMO) and Morse
 * ignoring Invert, 2026-12-23 for the DEMO without Double tap, and 2026-12-26 for the DEMO in the new
 * tile order).
 *
 * - Record new references: -Dframes.record=<dir> (writes golden.txt there).
 * - Full recordings for a diff: -Dframes.dump=<dir> (one text file per case).
 *
 * A changed fingerprint means the app sends something else to the lamps: find out why before
 * accepting it. Only record again for a deliberate, approved behaviour change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FrameRecordingTest {

    // ------------------------------------------------------------------ recorder

    /** Lamp colours / brightness used by every case (one of each kind, repeating). */
    private val colors = listOf(100f, 0f, 50f, 30f)
    private val brightness = listOf(100f, 80f, 60f, 40f)

    private class Rec(val name: String) {
        val sched = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched))
        val lines = mutableListOf<String>()
        val clock: () -> Long = { sched.currentTime }

        /** Run virtual time up to [ms] after the start of the case. */
        fun at(ms: Long) {
            if (ms > sched.currentTime) sched.advanceTimeBy(ms - sched.currentTime)
            sched.runCurrent()
        }

        fun log(s: String) { lines += "${sched.currentTime} $s" }
    }

    private fun output(r: Rec, rest: Map<Int, Float> = emptyMap()) = object : EffectOutput {
        override fun frame(index: Int, color: Float, brightness: Float) {
            r.log(
                "L$index c=${f(color)} b=${f(brightness)} " +
                    "phy=${Protocol.hex(Protocol.setColor(false, color, brightness))} " +
                    "max=${Protocol.hex(Protocol.setColor(true, color, brightness))} " +
                    "kt=${Protocol.hex(KingtoProtocol.dim(color, brightness))}",
            )
        }
        override suspend fun hwFlash(indices: List<Int>, on: Boolean) { r.log("HW $indices $on") }
        override fun colorOf(index: Int) = colors[index % colors.size]
        override fun brightnessOf(index: Int) = brightness[index % brightness.size]
        override fun restBrightnessOf(index: Int) = rest[index] ?: brightnessOf(index)
    }

    private fun f(v: Float) = String.format(Locale.ROOT, "%.3f", v)

    private fun grid(rows: Int, cols: Int) =
        (0 until rows * cols).map { EffectTarget(it, it / cols, it % cols) }

    /** Name → recording. */
    private val results = LinkedHashMap<String, List<String>>()

    private fun case(name: String, block: Rec.() -> Unit) {
        val r = Rec(name)
        r.block()
        r.scope.cancel()
        check(name !in results) { "duplicate case $name" }
        results[name] = r.lines.toList()
    }

    /** Start [effect] with the given settings, run [runMs], then stop with a fade. */
    private fun play(
        name: String,
        effect: Effect,
        rows: Int,
        cols: Int,
        mode: EffectMode = EffectMode.INDEPENDENT,
        opts: Set<String> = emptySet(),
        speed: Float = DEFAULT_SPEED,
        flashes: Int = 3,
        runMs: Long = 2_500,
        targets: List<EffectTarget> = grid(rows, cols),
        setup: EffectsEngine.(Rec) -> Unit = {},
        start: EffectsEngine.() -> Unit = { start(effect, targets, rows, cols) },
    ) = case(name) {
        val e = EffectsEngine(scope, output(this), clock)
        e.mode.value = mode
        e.speed.value = speed
        e.flashCount.value = flashes
        e.multicolor.value = "multi" in opts
        e.alternate.value = "alt" in opts
        e.invert.value = "invert" in opts
        e.musicMulticolor.value = "multi" in opts
        e.musicAlternate.value = "alt" in opts
        e.musicInvert.value = "invert" in opts
        e.randomSeed = { 1 } // Beat roulette and Auto mix
        e.setup(this)
        e.start()
        at(runMs)
        log("stop")
        scope.launch { e.stop(fade = true) }
        at(runMs + 1_500)
        log("end running=${e.running.value} title=${e.runningTitle.value}")
    }

    // ------------------------------------------------------------------ cases

    private val grids = listOf(1 to 2, 2 to 1, 2 to 2, 1 to 4, 3 to 3)
    private val optionSets = listOf(
        emptySet(), setOf("multi"), setOf("alt"), setOf("invert"), setOf("multi", "invert"), setOf("alt", "invert"),
    )
    private fun optName(o: Set<String>) = if (o.isEmpty()) "plain" else o.sorted().joinToString("+")

    private val golden: List<String>? by lazy {
        javaClass.classLoader!!.getResource("frames/golden.txt")?.readText()?.lines()?.filter { it.isNotBlank() }
    }

    /**
     * Effects the golden recording knows. A drop-in effect added later is not in it: it is left out
     * here (also from the DEMO) and checked by EffectConformanceTest instead, so adding an effect
     * never needs a new golden recording. Recording (-Dframes.record) takes every effect.
     */
    private val known: Set<Effect> by lazy {
        val names = golden?.takeIf { System.getProperty("frames.record") == null }
            ?.map { it.substringBefore('/') }?.toSet()
        Effect.entries.filter { names == null || it.name in names }.toSet()
    }

    /** Every effect tile except DEMO (recorded on its own below): a new effect is covered by itself. */
    private val builtIns by lazy { Effect.entries.filter { it.builtIn && it != Effect.DEMO && it in known } }

    private fun builtInCases() {
        for (e in builtIns) for ((r, c) in grids) for (m in EffectMode.entries) for (o in optionSets) {
            val ms = if (e == Effect.PULSE || e == Effect.COLOR_SHIFT) 3_000L else 2_500L
            play("${e.name}/${r}x$c/${m.name}/${optName(o)}", e, r, c, m, o, runMs = ms)
        }
        // Speed and flash count.
        for (e in builtIns) for (speed in listOf(0f, 0.9f, 1f)) {
            play("${e.name}/2x2/speed$speed", e, 2, 2, speed = speed, runMs = 4_000)
        }
        for (e in listOf(Effect.TRIPLE_STROBE, Effect.STACK, Effect.RAPID_STROBE)) for (n in listOf(1, 5, 8)) {
            play("${e.name}/1x2/flashes$n", e, 1, 2, flashes = n, runMs = 4_000)
        }
        // Part of the grid selected.
        for (e in builtIns) {
            play("${e.name}/3x3/partial", e, 3, 3, targets = grid(3, 3).filter { it.index in setOf(0, 4, 5, 8) })
        }
    }

    private fun demoCases() {
        com.h4control.effects.builtin.Demo.only = known
        try {
            for ((r, c) in grids) for (m in EffectMode.entries) {
                play("DEMO/${r}x$c/${m.name}", Effect.DEMO, r, c, m, runMs = 75_000)
            }
        } finally {
            com.h4control.effects.builtin.Demo.only = null
        }
    }

    private fun morseCases() {
        for ((r, c) in listOf(1 to 2, 2 to 2)) for (wpm in listOf(5, 12, 25)) for (repeat in listOf(true, false)) {
            play(
                "MORSE/${r}x$c/wpm$wpm/repeat$repeat", Effect.MORSE, r, c, runMs = 12_000,
                setup = { morseWpm.value = wpm; morseRepeat.value = repeat },
                start = { startMorse("SOS cq 73!", grid(r, c), r, c) },
            )
        }
        play("MORSE/1x2/empty", Effect.MORSE, 1, 2, start = { startMorse("", grid(1, 2), 1, 2) })
        play("MORSE/1x2/invert", Effect.MORSE, 1, 2, opts = setOf("invert", "multi"), runMs = 5_000,
            start = { startMorse("E T", grid(1, 2), 1, 2) })
    }

    /** A made-up song in virtual time: kicks every 500 ms, hi-hats in between, a slow level wave. */
    private fun feed(r: Rec): () -> MusicFrame = {
        val t = r.sched.currentTime
        val wave = ((t % 2_000) / 2_000f).let { if (it < 0.5f) it * 2 else 2 - it * 2 }
        MusicFrame(
            timeMs = t,
            bass = if (t % 500 < 120) 1f - (t % 500) / 120f else 0.1f * wave,
            hats = if ((t + 250) % 500 < 60) 0.9f else 0.05f,
            level = wave,
            bassHits = t / 500,
            hatHits = (t + 250) / 500,
        )
    }

    private fun musicCases() {
        for (mm in MusicMode.entries) for ((r, c) in listOf(1 to 2, 2 to 2, 1 to 4, 2 to 1)) for (o in optionSets) {
            play(
                "MUSIC/${mm.name}/${r}x$c/${optName(o)}", Effect.MUSIC, r, c, opts = o, runMs = 4_000,
                setup = { rec -> musicMode.value = mm; musicFeedFor = feed(rec) },
                start = { startMusic(musicFeedFor!!, grid(r, c), r, c) },
            )
        }
        for (hit in listOf(60f, 400f)) {
            play(
                "MUSIC/BASS_FLASH/1x2/hit$hit", Effect.MUSIC, 1, 2, runMs = 4_000,
                setup = { rec -> musicMode.value = MusicMode.BASS_FLASH; musicHitMs.value = hit; musicFeedFor = feed(rec) },
                start = { startMusic(musicFeedFor!!, grid(1, 2), 1, 2) },
            )
        }
        // Mode switch while running.
        case("MUSIC/switch") {
            val e = EffectsEngine(scope, output(this), clock)
            val fd = feed(this)
            e.startMusic(fd, grid(2, 2), 2, 2)
            at(1_500)
            e.musicMode.value = MusicMode.METER
            at(3_000)
            e.musicMode.value = MusicMode.SPLIT
            at(4_500)
            log("title=${e.runningTitle.value}")
        }
    }

    private var musicFeedFor: (() -> MusicFrame)? = null

    private val customs = listOf(
        CustomEffect("a", "lr", listOf(Step(StepType.FLASH, Target.Left, 2), Step(StepType.FLASH, Target.Right, 3), Step(StepType.WAIT, value = 250))),
        CustomEffect("b", "colors", listOf(
            Step(StepType.COLOR, Target.All, 100), Step(StepType.ON, Target.Left), Step(StepType.WAIT, value = 300),
            Step(StepType.COLOR, Target.Left, 0), Step(StepType.WAIT, value = 200), Step(StepType.OFF, Target.Left),
            Step(StepType.COLOR, Target.All, -1), Step(StepType.FLASH, Target.Slot(1), 2), Step(StepType.ON, Target.All),
            Step(StepType.WAIT, value = 100), Step(StepType.OFF, Target.All),
        )),
        CustomEffect("c", "empty", emptyList()),
        CustomEffect("d", "nowait", listOf(Step(StepType.ON, Target.All), Step(StepType.OFF, Target.Right))),
    )

    private fun customCases() {
        for (ce in customs) for ((r, c) in listOf(1 to 2, 2 to 2, 1 to 4)) for (m in EffectMode.entries) for (o in listOf(emptySet(), setOf("multi"), setOf("alt"), setOf("invert"))) {
            play(
                "CUSTOM/${ce.name}/${r}x$c/${m.name}/${optName(o)}", Effect.CUSTOM, r, c, m, o, runMs = 4_000,
                start = { startCustom(ce, grid(r, c), r, c) },
            )
        }
    }

    private fun padCases() {
        for (strobe in listOf(false, true)) for (inv in listOf(false, true)) for (multi in listOf(false, true)) {
            case("PADS/strobe$strobe/invert$inv/multi$multi") {
                val e = EffectsEngine(scope, output(this), clock)
                e.padsStrobe.value = strobe
                e.padsInvert.value = inv
                e.padsMulticolor.value = multi
                scope.launch { e.startPads(grid(2, 2)) }
                at(100)
                e.pad(0, true); at(400)
                e.pad(1, true); at(600)
                e.pad(0, false); at(900)
                e.pad(1, false); at(1_000)
                e.pad(2, true); e.pad(3, true); at(1_300)
                e.padsInvert.value = !inv; e.refreshPads(); at(1_500)
                e.pad(2, false); e.pad(3, false); at(1_800)
                scope.launch { e.stopPads(fade = true) }
                at(3_000)
                log("end pad=${e.padMode.value}")
            }
        }
    }

    private fun transitionCases() {
        // Effect to effect (blend into the smooth ones), stop without fade, retarget, restart.
        for ((from, to) in listOf(Effect.WIG_WAG to Effect.PULSE, Effect.PULSE to Effect.COLOR_SHIFT, Effect.RAPID_STROBE to Effect.STACK, Effect.HW_FLASH to Effect.CHECKERBOARD)) {
            case("SWITCH/${from.name}-${to.name}") {
                val e = EffectsEngine(scope, output(this), clock)
                e.start(from, grid(2, 2), 2, 2)
                at(1_300)
                e.start(to, grid(2, 2), 2, 2)
                at(3_000)
                scope.launch { e.stop(fade = false) }
                at(3_500)
            }
        }
        case("RETARGET/drop") {
            val e = EffectsEngine(scope, output(this), clock)
            e.start(Effect.WIG_WAG, grid(2, 2), 2, 2)
            at(1_000)
            e.retarget(grid(2, 2).take(2), handOver = false)
            at(2_000)
            e.retarget(grid(2, 2).take(1), handOver = true)
            at(3_000)
            e.retarget(emptyList(), handOver = false)
            at(4_000)
            log("plan=${e.plan}")
        }
        case("SPEED/live") {
            val e = EffectsEngine(scope, output(this), clock)
            e.start(Effect.RAPID_STROBE, grid(1, 2), 1, 2)
            at(1_000)
            e.speed.value = 1f
            at(2_000)
            e.speed.value = 0f
            at(4_000)
        }
        case("MORSE/stop") {
            val e = EffectsEngine(scope, output(this), clock)
            e.startMorse("PARIS", grid(1, 2), 1, 2)
            at(2_000)
            scope.launch { e.stop(fade = true) }
            at(3_000)
        }
        case("REST/dark") {
            val e = EffectsEngine(scope, output(this, rest = mapOf(0 to 0f)), clock)
            e.start(Effect.PULSE, grid(1, 2), 1, 2)
            at(2_000)
            scope.launch { e.stop(fade = true) }
            at(3_500)
        }
    }

    /** Per-lamp effects (LampEffects): deselect, morse on one lamp, sync, release, stop. */
    private fun lampEffectsCases() {
        case("LAMPS/scenario") {
            val fx = LampEffects(scope, output(this), clock) { log("log $it") }
            val lead = fx.lead
            val all = grid(2, 2)
            lead.start(Effect.RAPID_STROBE, all, 2, 2, handOver = fx.prepareLead(all))
            at(500)
            fx.deselect(setOf(2, 3))
            at(1_000)
            val right = all.filter { it.index in setOf(2, 3) }
            lead.startMorse("SOS", right, 2, 2, handOver = fx.prepareLead(right))
            at(2_000)
            log("effects ${(0..3).map { fx.effectOf(it) }}")
            fx.syncTo(0, listOf(all[2]))
            at(3_000)
            log("effects ${(0..3).map { fx.effectOf(it) }}")
            scope.launch { fx.release(setOf(1)) }
            at(3_500)
            fx.syncTo(1, listOf(all[0]))
            at(4_000)
            log("effects ${(0..3).map { fx.effectOf(it) }}")
            scope.launch { fx.stopDetached(fade = true); lead.stop(fade = true) }
            at(6_000)
            log("effects ${(0..3).map { fx.effectOf(it) }} running=${fx.runningAll.value}")
        }
    }

    // ------------------------------------------------------------------ check

    private fun sha(lines: List<String>): String {
        val md = MessageDigest.getInstance("SHA-256")
        lines.forEach { md.update((it + "\n").toByteArray()) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** The Inner / Outer / Top / Bottom targets of custom blocks. */
    private fun customTargetCases() {
        val ce = CustomEffect(
            "targets", "rings_and_rows",
            listOf(
                Step(StepType.ON, Target.Inner), Step(StepType.WAIT, value = 100),
                Step(StepType.ON, Target.Outer), Step(StepType.WAIT, value = 100),
                Step(StepType.OFF, Target.Top), Step(StepType.FLASH, Target.Bottom, 2),
            ),
        )
        for ((r, c) in grids) {
            play("CUSTOM_TARGETS/${r}x$c", Effect.CUSTOM, r, c, runMs = 2_000, start = { startCustom(ce, grid(r, c), r, c) })
        }
    }

    @Test fun framesMatchMainReference() {
        builtInCases()
        demoCases()
        morseCases()
        musicCases()
        customCases()
        customTargetCases()
        padCases()
        transitionCases()
        lampEffectsCases()

        val now = results.map { (name, lines) -> "$name ${lines.size} ${sha(lines)}" }
        System.getProperty("frames.dump")?.let { dir ->
            File(dir).mkdirs()
            results.forEach { (name, lines) -> File(dir, name.replace('/', '_') + ".txt").writeText(lines.joinToString("\n")) }
        }
        System.getProperty("frames.record")?.let { dir ->
            File(dir).mkdirs()
            File(dir, "golden.txt").writeText(now.joinToString("\n") + "\n")
            return
        }
        val golden = this.golden
            ?: error("frames/golden.txt missing: record it on main with -Dframes.record=<dir>")
        val want = golden.associate { it.substringBefore(' ') to it.substringAfter(' ') }
        val got = now.associate { it.substringBefore(' ') to it.substringAfter(' ') }
        val missing = want.keys - got.keys
        val extra = got.keys - want.keys
        val changed = want.keys.intersect(got.keys).filter { want[it] != got[it] }
        val report = buildString {
            if (missing.isNotEmpty()) appendLine("missing cases: ${missing.take(20)}")
            if (extra.isNotEmpty()) appendLine("new cases: ${extra.take(20)}")
            if (changed.isNotEmpty()) {
                appendLine("${changed.size} of ${want.size} recordings changed, e.g.:")
                changed.take(10).forEach { appendLine("  $it  want ${want[it]}  got ${got[it]}") }
                val first = changed.first()
                appendLine("first lines of $first now:")
                results.getValue(first).take(40).forEach { appendLine("    $it") }
            }
        }
        assertTrue(report, report.isEmpty())
    }
}
