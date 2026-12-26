@file:OptIn(ExperimentalJsExport::class, ExperimentalCoroutinesApi::class)

package com.h4control.tester

import com.h4control.effects.ColorFlags
import com.h4control.effects.ColorToggleBar
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import com.h4control.effects.EffectOutput
import com.h4control.effects.EffectTarget
import com.h4control.effects.EffectsEngine
import com.h4control.effects.Lights
import com.h4control.effects.duplicateEffectOf
import com.h4control.effects.effectTiles
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler

/**
 * Runs the app's real [EffectsEngine] in virtual time with fake lamps and records every frame
 * the lamps get. Exported to JavaScript for the web page (web/index.html) and the node CLI.
 */

/** One built-in effect tile as the Effects tab shows it. */
@JsExport
class EffectInfo(
    val name: String,
    val title: String,
    val subtitle: String,
    val glyph: String,
    val multicolor: Boolean,
    val alternate: Boolean,
    val invert: Boolean,
    val usesFlashCount: Boolean,
    val firmware: Boolean,
    /** From the tester's inbox folder, not (yet) in the app. */
    val inbox: Boolean,
)

/** Every built-in effect in tile order (DEMO last). */
@JsExport
fun effects(): Array<EffectInfo> = Effect.entries.filter { it.builtIn }.sortedBy { it == Effect.DEMO }.map {
    val s = it.spec
    EffectInfo(it.name, s.title, s.subtitle, s.glyph.name, s.flags.multicolor, s.flags.alternate, s.flags.invert, s.usesFlashCount, s.firmware, it.name in com.h4control.effects.INBOX_EFFECTS)
}.sortedBy { !it.inbox }.toTypedArray()

/**
 * The Effects tab for this grid: effect names in tile order (duplicates last), each followed by
 * the name of the earlier effect it looks exactly like on this grid, or "" when it is unique.
 * Returned flat: [name0, dup0, name1, dup1, …].
 */
@JsExport
fun tiles(rows: Int, cols: Int, sync: Boolean): Array<String> =
    effectTiles(rows, cols, mode(sync)).flatMap { (e, d) -> listOf(e.name, d?.name ?: "") }.toTypedArray()

/** The effect [name] looks exactly like on this grid (the app greys it out), or "". */
@JsExport
fun duplicateOf(name: String, rows: Int, cols: Int, sync: Boolean): String =
    duplicateEffectOf(Effect.valueOf(name), rows, cols, mode(sync))?.name ?: ""

/**
 * The colour toggles the app ends up with when [name] is picked: unlocked toggles follow the
 * effect's own flags, locked ones keep the given value (the app's [ColorToggleBar] decides).
 * Returns [multicolor, alternate, invert].
 */
@JsExport
fun followFlags(
    name: String,
    multicolor: Boolean, alternate: Boolean, invert: Boolean,
    lockMulticolor: Boolean, lockAlternate: Boolean, lockInvert: Boolean,
): Array<Boolean> {
    val bar = bar(multicolor, alternate, invert, lockMulticolor, lockAlternate, lockInvert)
    bar.follow(Effect.valueOf(name).spec.flags)
    return arrayOf(bar.multicolor.value, bar.alternate.value, bar.invert.value)
}

/**
 * The user taps toggle [which] ("MULTICOLOR", "ALTERNATE", "INVERT") to [on]: the app's own rule
 * (a locked toggle does not move; Multicolor and Alternate exclude each other). Returns the new
 * [multicolor, alternate, invert], or null when the app refuses the tap.
 */
@JsExport
fun setToggle(
    which: String, on: Boolean,
    multicolor: Boolean, alternate: Boolean, invert: Boolean,
    lockMulticolor: Boolean, lockAlternate: Boolean, lockInvert: Boolean,
): Array<Boolean>? {
    val bar = bar(multicolor, alternate, invert, lockMulticolor, lockAlternate, lockInvert)
    if (!bar.set(com.h4control.effects.ColorToggle.valueOf(which), on)) return null
    return arrayOf(bar.multicolor.value, bar.alternate.value, bar.invert.value)
}

private fun bar(m: Boolean, a: Boolean, i: Boolean, lm: Boolean, la: Boolean, li: Boolean): ColorToggleBar {
    val bar = ColorToggleBar(MutableStateFlow(m), MutableStateFlow(a), MutableStateFlow(i))
    bar.locked.value = buildSet {
        if (lm) add(com.h4control.effects.ColorToggle.MULTICOLOR)
        if (la) add(com.h4control.effects.ColorToggle.ALTERNATE)
        if (li) add(com.h4control.effects.ColorToggle.INVERT)
    }
    return bar
}

/** Settings for one simulated run. Colour 0 = yellow … 100 = white (the lamps' scale). */
@JsExport
class SimOptions(
    val rows: Int = 1,
    val cols: Int = 2,
    val sync: Boolean = false,
    val multicolor: Boolean = false,
    val alternate: Boolean = false,
    val invert: Boolean = false,
    /** 0 = slow … 1 = fast, as the app's speed slider (0.625 = app default). */
    val speed: Double = 0.625,
    val flashes: Int = 3,
    val color: Double = 100.0,
    val brightness: Double = 100.0,
    val durationMs: Int = 5_000,
)

/**
 * Plays effect [name] for [SimOptions.durationMs] of virtual time. Frames come back flat, four
 * numbers each: [timeMs, lamp, colour, brightness, …]; brightness 0 = off. A firmware flash
 * (HW FLASH) is reported as lamp = -1 - index, colour = 1 (on) / 0 (off).
 */
@JsExport
fun simulate(name: String, o: SimOptions): DoubleArray {
    val sched = TestCoroutineScheduler()
    lastError = ""
    com.h4control.effects.lastEffectFailure = null
    val crash = CoroutineExceptionHandler { _, e -> if (lastError.isEmpty()) lastError = e.toString() }
    val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(sched) + crash)
    val out = ArrayList<Double>()
    val output = object : EffectOutput {
        override fun frame(index: Int, color: Float, brightness: Float) {
            out += sched.currentTime.toDouble(); out += index.toDouble(); out += color.toDouble(); out += brightness.toDouble()
        }
        override suspend fun hwFlash(indices: List<Int>, on: Boolean) {
            indices.forEach {
                out += sched.currentTime.toDouble(); out += (-1 - it).toDouble(); out += if (on) 1.0 else 0.0; out += 0.0
            }
        }
        override fun colorOf(index: Int) = o.color.toFloat()
        override fun brightnessOf(index: Int) = o.brightness.toFloat()
    }
    val engine = EffectsEngine(scope, output) { sched.currentTime }
    engine.randomSeed = { Lights.FIXED_SEED } // the same timeline every time
    engine.mode.value = mode(o.sync)
    engine.speed.value = o.speed.toFloat()
    engine.flashCount.value = o.flashes
    engine.multicolor.value = o.multicolor
    engine.alternate.value = o.alternate && !o.multicolor
    engine.invert.value = o.invert
    val targets = (0 until o.rows * o.cols).map { EffectTarget(it, it / o.cols, it % o.cols) }
    try {
        engine.start(Effect.valueOf(name), targets, o.rows, o.cols)
        sched.advanceTimeBy(o.durationMs.toLong())
        sched.runCurrent()
    } catch (e: Throwable) {
        if (lastError.isEmpty()) lastError = e.toString()
    }
    scope.cancel()
    // A LightEffect that throws is caught by the app (lamps fall back to their own light).
    com.h4control.effects.lastEffectFailure?.let { (title, e) ->
        if (lastError.isEmpty()) lastError = if (title == Effect.valueOf(name).spec.title) e.toString() else "$title (played inside $name): $e"
    }
    return out.toDoubleArray()
}

/** What went wrong in the last [simulate] (the effect crashed), or "" when it ran fine. */
@JsExport
fun lastError(): String = lastError

private var lastError = ""

/** Full on/off cycle in ms at this speed (the app's formula). */
@JsExport
fun periodMs(speed: Double): Int {
    val sched = TestCoroutineScheduler()
    val scope = CoroutineScope(StandardTestDispatcher(sched))
    val p = EffectsEngine(scope, NoOutput).periodMs(speed.toFloat()).toInt()
    scope.cancel()
    return p
}

private object NoOutput : EffectOutput {
    override fun frame(index: Int, color: Float, brightness: Float) {}
    override suspend fun hwFlash(indices: List<Int>, on: Boolean) {}
    override fun colorOf(index: Int) = 100f
    override fun brightnessOf(index: Int) = 100f
}

internal fun mode(sync: Boolean) = if (sync) EffectMode.SYNCHRONIZED else EffectMode.INDEPENDENT

internal fun flagsOf(name: String): ColorFlags = Effect.valueOf(name).spec.flags
